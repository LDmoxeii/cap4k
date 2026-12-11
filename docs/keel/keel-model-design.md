# Keel 模型层设计

> 状态：已实施（`model/keel-model-schema`、`model/keel-model-loader`、`model/keel-model-view`）。承载 D-009、D-013、D-016、D-017、D-019、D-020、D-040。
> 定位见 [PRD](./keel-product-family-positioning.md)；生成器机制见 [再生成设计](./keel-regeneration-design.md)。

## 1. 职责边界

模型层只做三件事：**读切片、装配成一份完整模型、导出视图**。

不管代码生成（生成器），不管代码读回（分析器）。它是这两者的公共输入。

## 2. 文件形状

物理上是多个文件，逻辑上只有一份模型。**文件名不带语义**：

```text
model/
  _shared.model.yaml               project / contexts / types
  website-customer.model.yaml      本上下文的聚合
  website-demand.model.yaml        本上下文的聚合、操作、endpoint
  website-demand.api.model.yaml    需要时把 endpoint 单独拆出
```

规则：

- 文件名任意，只要命中 `keel.yaml` 的 `model.include`。
- 不要求序号、不要求前缀、不要求目录层级统一。
- **一个迭代不产生一个文件。** 迭代是 git commit，不是模型文件；文件数随领域规模增长，不随改动次数增长。

顶层键固定为七个：

`project` / `contexts` / `aggregates` / `operations` / `events` / `endpoints` / `types`

模型不包含契约与依赖选型：契约是 endpoint 与集成事件的投影产物；依赖与技术选型只服务"能不能编译"，由 `keel new` 的 archetype 固定基线，模型与 `keel.yaml` 都不记录（见 PRD D-050）。两者写进模型都会造出第二份真相。

形状约定（细节见 brief §3.3–§3.4）：

- `operations.kind` 有 `command` / `query` / `capability` 三类。capability 是没有对外入口、被命令或查询复用的领域能力。三类都必须声明 `context`，它表示**生成落点**（`application/commands/<context>/`），不表示独占——能力被其他上下文调用是正常现象。操作不声明依赖哪些聚合：那是 handler 体里的事实。`query` 支持 `paging: true`，投影为分页查询变体（`PageXxxQry`），`command` / `capability` 写 `paging` 报 `MODEL_SHAPE`。
- `types.kind` 有 `enum` / `value-object` / `read-model`。read-model 是只读投影的形状，只产 DTO，不产表、仓储、聚合。
- `events` 是领域事实：`aggregate` 必填且唯一（事件由聚合抛出，这是全模型唯一一条"领域对象 → 聚合"的绑定），`kind: domain | integration` 区分进程内事件与**发布出去**的对外事件，字段按 ValueField 规则。`integration` 必须有 `eventName`；`domain` 不需要——身份即逻辑名。事件是否落库由运行时策略决定，模型不声明。外部发进来的集成事件不在这里——它是入口，写在 `endpoints`（`transport: event`）。
- 值字段（操作与 endpoint 的 `input` / `output`、类型字段）支持一层容器 `list<T>` / `map<K,V>`，元素与键值只能是标量或 `types` 逻辑名，禁止嵌套。
- endpoint 的 `operationId` 可省略，缺省按逻辑名派生 kebab 形态（发布后再显式写死）。它不声明自己调用哪个操作——一个入口可能先查若干次再发一个命令，调用关系由 handler 代码决定，模型不写这条边。`transport` 取 `http` / `rpc` / `event`：前两者带 `method` + `path`（路由属于对外契约，要能被导出与冲突检测），`event` 带订阅标识 `event` 且没有路由——它是入站集成事件的入口。`description` 可选，进入生成的 KDoc 与接口文档；不写为空。
- 所有 transport 的 endpoint 都必须声明 `context`（包括 `transport: event`）。落点是声明的一部分，不靠推断：用"当前恰好只有一个 context"来推，会让新增一个 context 就把原本合法的模型变成配置错误；而在再生成流程里，落包变化等于删文件加文件，review 成本远高于在 YAML 里多写一处。`context` 只决定落包，不影响 `transport: event` 只产 `endpoint`、不产 handler。

切片示例：

```yaml
# website-demand.model.yaml
aggregates:
  WebsiteDemand:
    context: website.demand
    table: website_demand
    fields:
      id:         { type: uuid, managed: identifier.uuid7 }
      customerId: { type: uuid, references: WebsiteCustomer, required: true }
      status:     { type: DemandStatus, required: true }
      content:    { type: text, required: true }

operations:
  SubmitWebsiteDemand:
    kind: command
    context: website.demand
    input:
      domain: { type: string, required: true }

endpoints:
  SubmitWebsiteDemand:
    transport: http
    context: website.demand
    method: POST
    path: /website/demand/submit
    operationId: website.demand.submit

events:
  WebsiteDemandAccepted:
    kind: domain
    aggregate: WebsiteDemand
    fields:
      demandId: { type: uuid, required: true }
```

## 3. 装配语义

文件是模型的**切片**，不是增量补丁。

两条硬规则：

1. **对象原子。** 一个对象（聚合、操作、endpoint、类型、上下文）必须整体定义在一个文件里；A 文件给 `fields`、B 文件给 `unique` 不合法。
2. **对象唯一。** 同名对象全模型只能定义一次，出现第二次即报错，不论第二个文件写的是完整定义还是局部属性。

由此推出三条操作约定：

- **修改** = 编辑定义它的那个文件；
- **删除** = 删掉定义块，残留引用会在解析阶段显式失败；
- **改名** = 改定义处，再改所有引用处。

装配 = 集合并集 + 冲突检测，**与文件顺序无关**：打乱文件顺序，规范化输出必须逐字节相同。这条是可测契约，用来防止"遍历顺序"悄悄变成语义。

**没有 `override` / `remove`。** 它们是时间语义——一旦格式承认先后，文件就退化为有序日志，必须处理堆积、squash 与重放；修改和删除在切片语义下都有直接写法。

**没有归属校验。** 命令、查询、endpoint 不是任何聚合的子对象；放在哪个文件是项目约定，loader 不关心。默认布局按上下文切片：一个上下文一个文件，跨上下文复用的操作放在它的落点上下文里。

跨文件引用在装配完成后统一解析：`WebsiteDemand.customerId.references` 可以指向另一个文件里的聚合，`status.type` 可以指向 `_shared` 里的枚举。解析失败报错并指出来源文件与已定义名字。endpoint 不引用任何操作，所以它不参与这层解析。

## 4. 身份

模型里的身份是**逻辑名**（`WebsiteCustomer`、`SubmitWebsiteDemand`），不是 JVM 全限定名。

JVM 包名由 `keel.yaml` 的 `basePackage` 加 `artifactLayout` 推导。这样：

- 改包名或模块布局，模型不动；
- 改逻辑名，是一次显式的重命名，而不是"看起来像另一个东西"。

与 Wow manifest 的 `$defs` + `x-wow-class` 是同一个思路：模型身份与物理类型解耦。

## 5. 规范化（D-040）

规范化后的模型是**唯一可比较形态**：

- 键按字典序排序；**例外**：`fields`、`input`、`output` 保留声明顺序（列序、构造参数序有语义）；
- 取默认值的字段省略（`required: false`、`storage: string`、`onDelete: restrict`、`operationId` 等于按逻辑名派生的值、空数组、空对象、空字符串）；
- 类型文本按解析结果重写：`list<T>` / `map<K,V>`，`<`、`>`、`,` 之间不留空格；
- 数组保留声明顺序，完全相同的元素去重；
- 固定换行符 `\n`，末尾单个换行；
- 与文件顺序无关：输出只取决于切片内容。

三个用途：

1. 规范化是库 API（`KeelModel.canonicalYaml()`）；C3 的 CLI 再把它暴露成 `keel model fmt`，diff 干净；
2. `keel.lock` 的 `model.digest` 基于规范形态，跨机器一致；
3. 分析器快照与模型比对的前提（D-018）——两侧不规范化，diff 永远不为空。

## 6. 视图（D-013）

| 视图 | 内容 | 消费者 |
|---|---|---|
| `ddl` | `schema.sql` | DBA、迁移脚本 |

规则：**单向**。模型 → 视图，视图不回流。视图落在 `build/keel/views/`，默认不提交；外部确实需要时才导出并标"生成物，勿手改"。

DDL 默认方言是 **H2**（`DdlOptions.dialect` 默认 `H2`，本版本只有这一个枚举值）：POC 全链路跑 H2，MySQL 8 没有消费者也没有验收环境，先不写不验证的映射。表名与列名默认 `lower_snake`。

原设计里的 `design-json` 与 `doc` 两个视图作废：

- `design-json` 唯一理由是兼容旧工具，与"不做兼容"直接冲突；
- `doc` 是模型 YAML 的第二份投影，必然漂移。

旧项目接入用一次性 `import`，导入即归一，不保留为持续入口——否则 `schemaOverrides` 那类双真相源会重新长出来。

## 7. 读取配置（D-019）

本文件只定义 `keel.yaml` 的 `model:` 段（其余段见 [keel-config-design.md](./keel-config-design.md)）：

```yaml
model:
  dir: model
  include: ["*.model.yaml"]
```

按匹配到的相对路径排序只为日志与报错顺序，**不影响装配结果**。

**不做 manifest 索引**：目录 + glob 已经确定，"读哪些文件"是配置项；再加一层 manifest，就多一个需要同步的真相源。

## 8. 三段链的接口约束（D-020）

```text
分析 → 装配 → 生成
```

约束只有一条：**生成器只接受"单个完整模型"，不接受多文件。**

否则生成器内部会再实现一遍装配逻辑，与 loader 分叉——两处对唯一性的理解迟早不一致。装配只实现一次，在模型层。

这也是生成器能是纯函数（D-037）的前提：输入是一份已经确定的模型，不是一堆待合并的文件。

## 9. 校验与错误

| 层 | 何时 | 校验什么 |
|---|---|---|
| JSON Schema | 单文件读入时 | 形状：键名、类型、必填、枚举 |
| loader 语义 | 装配时 | 对象原子、对象唯一、跨文件引用解析 |
| JSON Schema | 装配完成后 | 整体形状（单文件合法 ≠ 整体合法） |

四个错误码：`CONFIG`、`MODEL_SHAPE`、`DUPLICATE_DEFINITION`、`UNRESOLVED_REFERENCE`。

错误信息必须能直接定位：文件名 + 键路径 + 期望 + 实际。不允许"merge failed"这种。

## 10. 验证用例

1. 四个切片装配 → 得到预期的完整模型。
2. 打乱切片顺序 → 规范化输出逐字节相同。
3. 同一对象在两处定义 → 报错，指出两处来源文件与键路径。
4. 把一个对象的属性拆到两个文件 → 同样报错，不允许半个对象。
5. 规范化两次 → 输出逐字节相同。
6. 跨文件引用（endpoint 与 operation 分居两个文件）→ 正确解析；引用不存在 → 报错并指出来源。
7. 切片缺必需键 → Schema 校验报错，不是运行到一半才炸。
8. 装配结果导出 DDL → 含表名、列类型、主键、唯一约束、外键、索引；两次导出逐字节相同。
9. 三类操作（`command` / `query` / `capability`）缺 `context` → `MODEL_SHAPE`；endpoint 写 `operation` → 未知键 `MODEL_SHAPE`。
10. `list<DemandSummary>` / `map<string,int>` 能解析并出现在规范化输出；`list<list<string>>` 报形状错误；`list<Missing>` 报引用未解析。
11. `types.kind: read-model` 不产生表、不产生列；`managed` 使用插件贡献的键（如 `enrichment.audit-actor.updated-user-id`）能通过模型层校验，`Audit_Actor` 报形状错误。
12. `events` 缺 `aggregate`、`integration` 缺 `eventName`、`domain` 带 `eventName`、写 `persist` → `MODEL_SHAPE`；事件字段拒绝 `column` / `managed` / `references` / `onDelete` / `default`。
13. `operationId` 显式声明时原样保留；缺省按逻辑名派生 kebab 形态（`WebsiteDemandCallback` → `website-demand-callback`）且规范化输出省略该键；值含大写或下划线 → `MODEL_SHAPE`。
14. `transport: event` 的入口必须有 `event`，且不得出现 `method` / `path`；它只进 `endpoints`，不产生 `events` 条目。
14a. 任何 transport 的入口缺 `context` → `MODEL_SHAPE`（`endpoints.<name>.context`）；`context` 未在 `contexts` 声明 → `UNRESOLVED_REFERENCE`。不做"唯一上下文推断"。
15. operations 写 `aggregates: [...]` → 未知键 `MODEL_SHAPE`。
16. `query` 带 `paging: true` → 投影为分页查询变体；`command` / `capability` 带 `paging` → `MODEL_SHAPE`。
17. `endpoints.<name>.description` 进入生成物 KDoc；省略时不产生空注释。
18. `transport: event` 入口只产 `endpoint` 契约，不产 `EndpointHandler`（入站事件类型由运行时决定）。

## 11. 不做

- 不做可视化模型编辑器。
- 不做模型版本迁移器（首版只支持当前格式，格式变化按 D-012 直接改）。
- 不在模型里放业务逻辑、SQL 片段、类名映射。
- 不保留 manifest 索引。
- 不做 `override` / `remove` 增量语法。
- 不做"对象归属哪个文件"的校验。
