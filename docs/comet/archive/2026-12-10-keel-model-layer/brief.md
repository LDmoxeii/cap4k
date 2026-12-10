# Outcome

Keel 模型层可以独立工作：把多个 `.model.yaml` 切片装配成一份完整模型 → 规范化为唯一可比较形态 → 导出一份 H2 DDL。

本 change 只交付模型层三个库，**不接生成器、不接分析器、不改 Gradle 插件、不建 CLI**。它是 C3（生成器 CLI）、C4（再生成）、C5（结构核验）、C6（图视图）的公共前置。

本 brief 是可直接施工的规格：模型格式、装配语义、规范化、DDL 规则、模块 API、依赖版本、fixture、测试、验证命令全部已定，Build 阶段不再做设计决策。

# Scope

## Directory structure

### Created

| 模块 | 职责 |
|---|---|
| `model/keel-model-schema` | 模型 JSON Schema 资源 + 加载时的形状校验入口 |
| `model/keel-model-loader` | 按 `include` 读切片、装配（对象原子/唯一）、引用解析、规范化、读取 `keel.yaml` 的 `model` 配置段 |
| `model/keel-model-view` | 完整模型 → `schema.sql`（主键、唯一约束、外键、索引全部从模型推导，默认方言 H2）；内部只有 `ddl` 一个实现 |
| `model/examples/` | 可执行 fixture：四个切片 + 期望完整模型 + 期望 DDL |

`keel-model-view` 内部只有 `ddl` 一个实现；模块名保留，表达的是“视图层”，不是“这里有很多视图”。

### Modified

- `settings.gradle.kts`：新增 `model:*` 三条 include
- `gradle/libs.versions.toml`：新增两条 library、一条 version（见 §6）
- `docs/keel/keel-model-design.md`：§2、§5、§6、§10 按本 brief 重写（见 §9）

### Deleted

无。

### Not created

- `generator/keel-generator-cli`（C3）
- `keel model` / `keel model fmt` 命令行入口（C3）
- 旧项目一次性 `import` 工具（后续 change）
- 任何 Gradle 插件或 DSL 改动
- `contracts` / `infrastructure` 两个模型块（本版本不建模，见 D5）
- 任何方言实现（MySQL 8 等）与 `keel.yaml` 的 `sql:` 配置段（D11）
- `operations.*.calls` 之类"模型内记录调用边"的字段（D20）
- `endpoints.*.operation` 之类"入口调用哪个操作"的绑定字段（D21）

## settings.gradle.kts 改动

放在 `include("contract:keel-contract-api")` 之后、`analyzer` 块之前：

```kotlin
include(
    "model:keel-model-schema",
    "model:keel-model-loader",
    "model:keel-model-view",
)
```

现有 41 个模块，新增后 44 个。

## Source coverage

覆盖边界：`docs/keel/keel-model-design.md` 全文（§1–§11），加上 `keel-repo-reorg-plan.md` §3 对三个模型模块的命名。

| 来源条目与位置 | 读取状态 | 需要保留的内容 | Spec 位置 | 验收 ID | 覆盖状态 | 理由 |
|---|---|---|---|---|---|---|
| 模型 §1 职责边界 | complete | 只读切片、装配、导出视图；不管生成与读回 | Outcome | A1 | covered | 当前有效 |
| 模型 §2 文件形状与顶层键 | complete | 文件名不带语义；顶层键收敛为七键，新增 `events`（见 D5、D23） | §3 | A7 | covered | 有修改，已记入 D5、D13、D23 |
| 模型 §3 装配语义（原三规则四错误） | complete | 原三规则改为“对象原子 + 对象唯一 + 顺序无关”的装配语义 | §3.5–§3.8 | A1–A4 | covered | 语义替换，见 D6/D7 |
| 模型 §3 跨文件引用解析 | complete | 装配后统一解析，失败指出来源文件 | §3.7 | A6 | covered | 当前有效 |
| 模型 §4 身份为逻辑名 | complete | 身份是逻辑名；JVM 包名由 `keel.yaml` 推导 | §3.2、§3.6 | A5 | covered | 当前有效 |
| 模型 §5 规范化 | complete | 键排序、省略默认值、去重、`\n` 结尾 | §3.9 | A5 | covered | 当前有效 |
| 模型 §6 视图：`ddl` | complete | 完整模型 → `schema.sql`，单向不回流 | §4 | A8 | covered | 当前有效 |
| 模型 §6 视图：`design-json` | complete | 原要求导出旧格式 JSON 给旧工具 | — | — | superseded | D2 作废：无消费者，且与不做兼容冲突 |
| 模型 §6 视图：`doc` | complete | 原要求导出人读清单 | — | — | superseded | D2 作废：模型 YAML 本身即人读清单，再生成即第二投影 |
| 模型 §7 读取配置 | complete | `keel.yaml` 只有 `model.dir` 与 `model.include`；不做 manifest | §3.1 | A6 | covered | D4 明确由模型层读取 |
| 模型 §8 只接受单个完整模型 | complete | 生成器只吃完整模型，装配只实现一次 | Non-goals | — | covered | 约束后续 change |
| 模型 §9 校验与错误 | complete | Schema 管形状、loader 管语义；错误必须含文件 + 键路径 + 期望 + 实际 | §3.8 | A2–A4, A7 | covered | 当前有效 |
| 模型 §10 八个验证用例 | complete | 装配/顺序无关/唯一性/规范化幂等/跨文件引用/Schema 缺键/DDL | §8 | A1–A8 | covered | 验收来源 |
| 模型 §11 不做 | complete | 不做可视化编辑器、版本迁移器、业务逻辑、manifest | Non-goals | — | covered | 当前有效 |
| 重组 §3 模型模块命名 | complete | `keel-model-schema` / `keel-model-loader` / `keel-model-view` | Directory structure | — | covered | 命名依据 |

# 3 Model format v1

本节是模型格式的规范文本。Build 完成时把本节内容迁入 `docs/keel/keel-model-design.md` §2–§5，brief 只保留摘要与指针，避免同一份长文本长期并存两份。

## 3.1 文件与发现

- 文件名任意，只要命中 `include`。命名表达“装了什么”，不表达“第几次改动”：例如 `_shared.model.yaml`、`website-customer.model.yaml`、`website-demand.api.model.yaml`。
- 发现规则来自 `<projectDir>/keel.yaml`：

```yaml
model:
  dir: model
  include: ["*.model.yaml"]
```

- `model.dir` 默认 `model`；`model.include` 默认 `["*.model.yaml"]`。
- `include` 的每个 pattern 在 `model.dir` 下按 glob 匹配，**非递归**。
- 匹配结果按相对路径升序排序（Unicode 码点序），**只用于日志与报错顺序**；装配结果与文件顺序无关（§3.6）。
- 同一文件被多个 pattern 命中只读一次。
- 匹配到 0 个文件 → `CONFIG` 错误；`model.dir` 不存在 → `CONFIG` 错误。
- `keel.yaml` 里除 `model` 外的任何键一律忽略，不报错、不校验（该文件由多层共用）。
- `keel.yaml` 不存在或无法解析 → `CONFIG` 错误。

## 3.2 顶层键

片段与完整模型共用同一组顶层键：

| 键 | 本 change | 内容 |
|---|---|---|
| `project` | 已定义 | 项目逻辑名与描述 |
| `contexts` | 已定义 | 限界上下文清单 |
| `aggregates` | 已定义 | 聚合、表、字段、约束 |
| `operations` | 已定义 | 命令 / 查询 / 能力 |
| `events` | 已定义 | 领域事件 / 集成事件 |
| `endpoints` | 已定义 | 传输入口 |
| `types` | 已定义 | 共享枚举、值对象、读模型 |

只有这七个键。其余键——包括 `contracts`、`infrastructure`——一律视为未知键，按 `MODEL_SHAPE` 报错。

为什么事件进模型，而契约与基础设施不进（D5）：**事件是领域事实**——它由某个聚合抛出、有确定的载荷，生成器要据此产事件类，和聚合、字段同级。**契约是投影**——endpoint 与集成事件导出的对外形状，写进模型就是第三份真相；**基础设施是配置**——部署与技术选型属于 `keel.yaml`。

所有含名字的映射（`contexts`、`aggregates`、`operations`、`events`、`endpoints`、`types`）都以逻辑名作为键，逻辑名是稳定身份。允许的字符集：`[A-Za-z_][A-Za-z0-9_.-]*`。

## 3.3 字段定义

两种字段定义，属性集合不同。

### ModelField（`aggregates.*.fields.*`）

| 属性 | 类型 | 必填 | 默认 | 说明 |
|---|---|---|---|---|
| `type` | string | 是 | — | 内置标量，或 `types` 中 `kind` 为 `enum` / `value-object` 的逻辑名；不允许容器、不允许 `read-model` |
| `required` | boolean | 否 | `false` | `true` → 列 `NOT NULL` |
| `max` | integer ≥ 1 | 否 | `255` | 仅 `string`；转 `varchar(max)` |
| `precision` | integer 1–65 | 否 | — | 仅 `decimal`，必填 |
| `scale` | integer 0–30 | 否 | — | 仅 `decimal`，必填 |
| `column` | string | 否 | `snake_case(name)` | 物理列名 |
| `description` | string | 否 | — | 模型说明，不进 DDL |
| `managed` | string（格式约束） | 否 | — | 托管字段策略键，只校验格式（见下） |
| `references` | string | 否 | — | 目标聚合逻辑名，生成外键 |
| `onDelete` | enum | 否 | `restrict` | `cascade` / `set-null` / `restrict`；仅当有 `references` |
| `default` | string | 否 | — | SQL 默认表达式，原样输出 |

`managed` **只校验键格式，不枚举策略键**：

```text
[a-z][a-z0-9-]*(\.[a-z][a-z0-9-]*)*
```

与 cap4k 现有 `requireManagedFieldPolicyKey` 同一正则。策略集合本身是可扩展的：内置 13 个键之外，插件可通过 `ManagedFieldCatalogContribution` 贡献自己的键（POC 的 `enrichment.audit-actor.updated-user-id` 就是这类）。schema 写死枚举，等于把可扩展机制锁死在模型层。

- 键**是否存在**，由生成阶段结合"内置 + 插件贡献"的策略目录校验；模型层不维护策略清单，也不知道有哪些键。
- 模型只声明"用哪个策略"，不声明填充时机。`ENTITY_ADMISSION` / `PERSISTENCE_ENRICHMENT` / `PERSISTENCE_PROVIDER` / `DATABASE` 属于策略定义本身，写进模型就是第二份真相。

### ValueField（`operations.*.input|output`、`endpoints.*.input|output`、`types.*.fields`）

只允许 `type`、`required`、`description`、`max`、`precision`、`scale` 六个属性。`column` / `managed` / `references` / `onDelete` / `default` 在这里出现即形状错误。

`type` 除内置标量与 `types` 逻辑名外，还接受**一层容器**：

```text
type   := scalar | named | "list<" inner ">" | "map<" inner "," inner ">"
inner  := scalar | named
scalar := uuid | string | text | int | long | boolean | decimal | date | datetime | json
named  := types 中的逻辑名
```

- 只允许一层：`list<list<string>>`、`map<string,list<int>>` 一律 `MODEL_SHAPE`。
- 容器元素与 `map` 的键值都必须是标量或 `types` 逻辑名；未知名字仍是 `UNRESOLVED_REFERENCE`。
- 规范化时按解析结果重写类型文本：`<`、`>`、`,` 之间不留空格（`map<string,string>`）。
- 容器只出现在值字段（DTO 形状），不出现在 `aggregates.*.fields`：物理列只能是标量或 `types` 里的 `enum` / `value-object`，出现容器或 `read-model` 即 `MODEL_SHAPE`。

### 内置类型词表

```text
uuid  string  text  int  long  boolean  decimal  date  datetime  json
```

不在词表里的 `type` 必须能在 `types` 中找到同名条目，否则 `UNRESOLVED_REFERENCE`。

## 3.4 各块形状

### project

```yaml
project:
  name: qifu-website-demand     # 必填，[a-z0-9-]+
  description: 官网需求管理      # 可选
```

装配完成后必须存在 `project.name`，否则 `MODEL_SHAPE`。这一条不在单文件 schema 里要求，因为 `project` 只出现一次。

### contexts

```yaml
contexts:
  website.demand:
    description: 官网需求提交与跟进   # 可选
```

只有 `description` 一个属性。聚合的 `context` 若声明，必须能在装配后的 `contexts` 中找到。

### aggregates

```yaml
aggregates:
  WebsiteCustomer:
    context: website.demand          # 可选，须可解析
    table: website_customer          # 可选，默认 snake_case(逻辑名)
    description: 官网客户            # 可选
    fields: {...}                    # 必填，且必须含 id
    unique:                          # 可选
      - { columns: [tenantId, companyName] }
    indexes:                         # 可选
      - { columns: [domain], name: idx_website_customer_domain }
```

- `fields` 必填且必须包含名为 `id` 的字段；`id.type` 只能是 `uuid` 或 `long`。
- `unique[]` 元素：`columns` 必填（字段逻辑名列表，≥1），`name` 可选；约束名默认 `uk_<table>_<列名用 _ 连接>`。
- `indexes[]` 元素：`columns` 必填，`name` 可选；索引名默认 `idx_<table>_<列名用 _ 连接>`。
- `unique[].columns` 与 `indexes[].columns` 都写**字段逻辑名**，不写物理列名；物理列名在 DDL 阶段解析。

### operations

```yaml
operations:
  SubmitWebsiteDemand:
    kind: command                  # command | query | capability，必填
    context: website.demand        # 必填，须可解析：这段骨架落在哪个上下文的包里
    description: ...
    input:  { domain: { type: string, required: true } }
    output: { success: { type: boolean, required: true } }
```

`kind: capability` 表示"没有对外入口、被命令或查询复用的领域能力"（POC 的 `ResolveWebsiteUser`、`ResolveWebsiteMediaUrls`、`ResolveWebsiteTemplateResource`）：

```yaml
  ResolveWebsiteMediaUrls:
    kind: capability
    context: website.template       # 必填：落点
    input:  { objectNames: { type: "list<string>", required: true } }
    output: { urlsByObjectName: { type: "map<string,string>", required: true } }
```

**`context` 是落点，不是归属。** 它只回答"这段骨架生成到哪个上下文的包里"——POC 就是 `application/commands/<context>/`、`application/capabilities/<context>/`。它不表达"只有这个上下文能用"：能力被别的上下文调用是正常现象，Java 里就是一次 import。`ResolveWebsiteUser` 落在 `website.actor`，服务的却是 `website.demand` 的提交流程，模型不需要为此额外声明什么。

- 三类操作都必须声明 `context`：命令、查询、能力都要有确定落点，没有它生成器只能瞎猜。
- `context` 必须能在 `contexts` 中解析。

**operations 不声明它操作哪些聚合（D22）。** 命令与聚合的绑定不是结构事实：一个命令可能碰两个聚合，也可能只经由能力间接碰，甚至一个都不碰。哪些仓储、哪些聚合在 handler 体里写得明明白白，模型再存一份只是需要手工维护的第二份事实。只有事件与聚合是真的绑定关系（事件由聚合抛出），那条绑定写在 `events` 里，不在 `operations` 里。

### events

```yaml
events:
  WebsiteDemandAccepted:
    kind: domain                    # domain | integration，必填
    aggregate: WebsiteDemand        # 必填，须解析到 aggregates：抛出它的聚合
    description: 需求被接单
    fields:                         # 可选，ValueField 规则
      demandId: { type: uuid, required: true }
      acceptedBy: { type: long }

  WebsiteDemandSubmitted:
    kind: integration               # 对外集成事件，进入契约投影
    aggregate: WebsiteDemand
    eventName: website.demand.submitted # 必填
    fields:
      demandId: { type: uuid, required: true }
      code: { type: string, required: true }
```

- `aggregate` **必填且唯一**：事件是聚合的行为结果，一个事件只属于一个聚合。这是全模型唯一一条"领域对象 → 聚合"的绑定。
- `kind: domain` 只在进程内流转；`kind: integration` 是**我们发布出去**的对外事实，会和 endpoint 一起进入契约投影。
- `eventName` 是对外稳定标识，仅 `kind: integration` 必填；领域事件是进程内对象，身份就是它的逻辑名。
- 没有 `persist`：事件要不要落库是运行时策略（事件存储 / outbox 配置），不是领域事实。旧模型的 `persist` 是让生成器知道"要不要产持久化映射"，属于把生成策略塞进模型——正是这次要拆掉的那类妥协。
- `fields` 按 ValueField 规则：允许容器与 `read-model` 引用；`column` / `managed` / `references` / `onDelete` / `default` 出现即形状错误。
- 事件不可变，模型不声明 id / 版本 / 时间戳这类基础设施字段——载荷里有什么就写什么，元数据由运行时决定。
- 谁发出、谁订阅不写进模型（与 D20 / D22 同一条判据）：那是代码里的调用与绑定。

**外部发进来的集成事件是入口，写在 `endpoints` 里**（`transport: event`），不写在这里。理由很直接：它不由我们的聚合抛出，`aggregate` 必填这条规矩会逼你给它编一个聚合。它在流程里的位置和 HTTP 入口一样——是起点，不是事实。

### endpoints

```yaml
endpoints:
  SubmitWebsiteDemand:
    transport: http                    # http | rpc | event，必填
    method: POST                       # transport=http|rpc 时必填
    path: /website/demand/submit       # transport=http|rpc 时必填，须以 / 开头
    operationId: website.demand.submit # 可选，对外契约标识；缺省按逻辑名派生
    description: ...
    input:  {...}                      # 可选，缺省为空（不产入参 DTO）
    output: {...}                      # 可选，缺省为空（不产出参 DTO）

  WebsiteDemandCallback:               # 入站集成事件：同样是入口
    transport: event
    event: crm.demand.updated          # 订阅的对外事件标识，必填
    operationId: website.demand.callback.receive
    input:  {...}                      # 外部事件载荷
```

**endpoint 不声明它调用哪个操作。** 这是 D21，和 D-026 一致：生成器只产骨架，一个入口可能先查若干次、再发一个命令，调谁是 handler 体里的事，不是模型能说清的事。真要看"这个入口经手了哪些命令"，那是分析器从代码读出来的，不是模型声明的。

- `operationId` 是**消费方依赖的稳定标识**，可选：写出来就与逻辑名解耦（改 handler 类名时契约标识不动）；不写则按逻辑名派生——大写字母前断词、`_` 与 `.` 转 `-`、全小写、连续 `-` 合并，`SubmitWebsiteDemand` → `submit-website-demand`。格式 `[a-z][a-z0-9-]*(\.[a-z][a-z0-9-]*)*`（点分可选，故 `website.demand.submit` 与 `submit-website-demand` 都合法）。
- 派生值在规范化时省略（等于默认值即不写）；一旦对外发布，就把它显式写进模型——派生只在"还没定契约"时省事。
- `input` / `output` 是**线格式**（DTO 形状），与任何操作无关；缺省表示这个方向没有结构，生成器不产对应 DTO。
- 因此 endpoint 与 operation 之间没有引用关系，也没有"缺省沿用 operation.input"这种隐式拷贝。
- `transport` 决定生成哪一类入口骨架：`http` → controller + handler，`rpc` → provider，`event` → subscriber（订阅外部事件，把它导向内部 command）。
- `transport: event` 时 `event` 必填，`method` / `path` 禁止——外部事件没有 HTTP 路由。

### types

```yaml
types:
  DemandStatus:
    kind: enum                     # enum | value-object | read-model，必填
    storage: string                # enum 专用，string | int，默认 string
    values:                        # enum 必填，≥1
      - { name: NEW, value: 1, description: 新提交 }
  Contact:
    kind: value-object
    fields:                        # value-object 必填
      name:  { type: string, required: true }
      mobile: { type: string }
  DemandSummary:
    kind: read-model
    description: 需求单分页项，只产 DTO
    fields:                        # read-model 必填
      demandId: { type: uuid, required: true }
      status:   { type: DemandStatus, required: true }
```

`enum.values[].value` 必填且为整数；`enum.values[].name` 必须是合法标识符且在同一枚举内唯一。

`read-model` 是只读投影的形状（分页项、详情快照），规则：

- 只生成 DTO；不生成表、不生成仓储、不生成聚合。
- DDL 忽略它：DDL 只遍历 `aggregates`，`types` 仅作为列类型被引用。
- 可以出现在 `operations.*.output` 的容器或字段里，也可以被其他 `types` 引用；不能被 `aggregates.*.fields` 引用。

## 3.5 对象原子与对象唯一

两条规则代替原来的 override / remove：

1. **对象原子。** 一个对象（聚合、操作、事件、endpoint、类型、context、project）必须整体定义在一个文件里。A 文件给 `fields`、B 文件给 `unique` 这种拆分不合法。
2. **对象唯一。** 同名对象在全模型中只能出现一次；出现第二次即 `DUPLICATE_DEFINITION`，不论第二个文件写的是完整定义还是局部属性。

由此推出三条操作约定（格式不强制，由 skill 与人约定）：

- **修改**：直接编辑定义它的那个文件。
- **删除**：删掉定义块；仍有引用时在解析阶段报 `UNRESOLVED_REFERENCE`，这正是想要的显式失败。
- **改名**：改定义处，再改所有引用处。

命令 / 查询 / endpoint 不构成问题：它们不是任何聚合的子对象，操作只用 `context` 声明落点。放在哪个文件由作者决定，loader 不校验归属。

### 为什么不保留 override / remove

它们是**时间语义**：override 意味着“我比先前那份新”。格式一旦承认时间顺序，文件就变成增量日志，必须处理堆积、squash 与重放——这些正是“迭代文件不是一等公民”要避免的。修改与删除在分区语义下都有直接写法，不需要专门语法。
## 3.6 装配

装配是**集合并集 + 冲突检测**，与文件顺序无关：

1. 按 `include` 发现文件，逐个解析并按 schema 校验形状。
2. 对每个文件里的每个顶层对象（`aggregates.<Name>`、`operations.<Name>`、`events.<Name>`、`endpoints.<Name>`、`types.<Name>`、`contexts.<Name>`、`project`）：
   - 该对象此前未出现 → 并入，记录来源文件；
   - 该对象已出现 → `DUPLICATE_DEFINITION`，报出两处来源文件。
3. 装配完成后解析引用（§3.7）。
4. 对装配结果再跑一次 schema 校验：文件级合法不等于整体合法。

**顺序无关性是可测契约**：同一组文件以任意顺序交给 loader，`canonicalYaml()` 必须逐字节相同；冲突时按对象路径字典序取第一个错误，不随文件顺序变化。

要点：

- 没有“新增 / 覆盖 / 删除”三态，只有“定义一次”与“定义了两次”。
- 文件之间不存在父子、先后、层级关系。
- `include` 决定“读哪些文件”，是配置；文件怎么切是项目约定，不是格式约束。
## 3.7 引用解析

装配完成后统一解析，全部在内存中完成，不回写文件：

| 引用位置 | 目标 |
|---|---|
| `aggregates.*.fields.*.references` | `aggregates` 的逻辑名 |
| `aggregates.*.context` | `contexts` 的逻辑名 |
| `operations.*.context` | `contexts` 的逻辑名 |
| `events.*.aggregate` | `aggregates` 的逻辑名 |
| 任意 `type`（ModelField / ValueField，含容器内的名字） | 内置词表，或 `types` 的逻辑名 |

任一失败 → `UNRESOLVED_REFERENCE`，错误里给出来源文件、键路径、找不到的名字，以及该作用域下已定义的名字（排序后，最多列 10 个）。

endpoint 不在表里：它不引用任何操作（D21）。

操作与聚合之间没有引用（D22）；操作与 endpoint 之间也没有（D21）。文件怎么切仍是约定，loader 不校验。

## 3.8 错误

统一异常 `ModelException(code, file, path, message)`：`file` 为文件名（不含目录），`path` 为点分键路径（数组下标写 `[n]`）。文案模板：

```text
[<file>] <path>: <期望>；实际 <实际>
```

错误码只有四个：

| code | 触发条件 | 文案示例 |
|---|---|---|
| `CONFIG` | `keel.yaml` 缺失/非法、`model.dir` 不存在、0 个文件匹配 | `[keel.yaml] model.include: 期望 至少匹配到一个模型文件；实际 匹配到 0 个` |
| `MODEL_SHAPE` | 文件或装配结果违反 schema；跨键约束不成立（`decimal` 缺 `precision/scale`、`http`/`rpc` 缺 `method/path`、`event` 缺 `event` 或带了 `method/path`、`fields` 缺 `id`、`id.type` 非 uuid/long、操作缺 `context`、事件缺 `aggregate`、`integration` 缺 `eventName`、容器嵌套、`aggregates.*.fields` 用容器或 `read-model`、`managed` 键格式非法、`operationId` 格式非法） | `[website-customer.model.yaml] aggregates.WebsiteCustomer.fields.mobile.max: 期望 integer；实际 "20"` |
| `DUPLICATE_DEFINITION` | 同一对象在多个文件中定义（含“对象被拆到两个文件”） | `[website-demand.model.yaml] aggregates.WebsiteCustomer: 对象重复定义；期望 全模型只定义一次；实际 已在 website-customer.model.yaml 定义` |
| `UNRESOLVED_REFERENCE` | 引用解析失败 | `[website-demand.model.yaml] aggregates.WebsiteDemand.fields.status.type: 引用未解析；期望 types 中存在 DemandState；实际 已定义 DemandStatus, DemandSummary` |

硬约束：不允许“merge failed”式文案，不允许吞掉首错只报最后一错。**首错即失败**，异常带完整定位信息。
## 3.9 规范化

`canonicalYaml()` 输出规范形态：

- YAML 1.2 core schema；只有必要时加引号；不输出 `---` 文档头。
- 映射键按 Unicode 码点升序，**例外**：名为 `fields`、`input`、`output` 的映射保留声明顺序（列序、构造参数序有语义）。
- 数组保持声明顺序；完全相同的元素去重（保留首次出现）。适用于 `unique`、`indexes`、`values`。
- 省略默认值：`required: false`、`storage: string`、`onDelete: restrict`、等于派生值的 `operationId`；省略空映射、空数组、空字符串。
- `type` 按解析结果重写为规范文本：容器统一 `list<T>` / `map<K,V>`，`<`、`>`、`,` 之间不留空格；`max` 等数值属性写成整数。
- 缩进 2 空格；换行固定 `\n`；文件末尾恰好一个换行。
- 纯函数：输出只取决于切片内容（与文件顺序无关），不依赖绝对路径、时间戳、遍历顺序。
- 幂等：规范形态再读入再规范化，输出逐字节相同。

# 4 DDL 视图

入口是纯函数 `DdlRenderer.render(model, options)`。模型 → SQL，单向不回流，产物由调用方落盘（默认路径策略属 C3）。

**默认方言是 H2。** POC 的全链路本来就是 H2：`jdbc:h2:mem:website-demand` + `jpa.hibernate.ddl-auto: validate`，`design/schema.sql` 在建表前灌进去校验实体。MySQL 8 没有消费者也没有验收环境，现在就写一套不验证的映射，只会变成需要维护的猜测。

## 4.1 类型映射

| 模型类型 | H2 类型 |
|---|---|
| `uuid` | `varchar(36)` |
| `string` | `varchar(<max>)`，默认 `varchar(255)` |
| `text` | `varchar(4000)` |
| `int` | `int` |
| `long` | `bigint` |
| `boolean` | `boolean` |
| `decimal` | `numeric(<precision>,<scale>)` |
| `date` | `date` |
| `datetime` | `timestamp` |
| `json` | `varchar(1000000)` |
| `types` 引用 + `kind: enum` + `storage: string` | `varchar(32)` |
| `types` 引用 + `kind: enum` + `storage: int` | `int` |
| `types` 引用 + `kind: value-object` | `varchar(1000000)` |

- `json` 与 `value-object` 都落成字符串列：POC 的 `config_json` 就是 `VARCHAR(1000000)`。H2 2.x 虽有 `json` 类型，但 Hibernate `validate` 对它的类型码映射不稳定，字符串列是唯一被 POC 验证过的形态。
- `read-model` 不参与 DDL：DDL 只遍历 `aggregates`，`types` 只作为列类型出现。
- 方言只有 `H2` 一个枚举值。加 MySQL 8 时新增枚举值与映射分支，不动模型格式，也不动调用方签名。

## 4.2 命名

- 表名：`table` 属性，缺省 `snake_case(聚合逻辑名)`。
- 列名：`column` 属性，缺省 `snake_case(字段逻辑名)`。
- `snake_case`：大写字母前插入 `_` 并转小写，连续大写视为缩写（`ID` → `id`，`tenantId` → `tenant_id`）。
- 主键：`PRIMARY KEY (<id 列>)`，不命名。
- 唯一约束：`uk_<table>_<列名用 _ 连接>`，可被 `name` 覆盖。
- 外键：`fk_<table>_<列名>`。
- 索引：`idx_<table>_<列名用 _ 连接>`，可被 `name` 覆盖。

## 4.3 语句形状

```sql
CREATE TABLE IF NOT EXISTS website_customer (
  id varchar(36) NOT NULL,
  tenant_id bigint NOT NULL,
  company_name varchar(255) NOT NULL,
  created_at timestamp NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_website_customer_tenant_id_company_name UNIQUE (tenant_id, company_name)
);
```

规则：

- 每张表一条 `CREATE TABLE IF NOT EXISTS`；列按 `fields` 声明顺序；最后是 `PRIMARY KEY` 行与命名约束行。
- 列后缀：`required: true` → `NOT NULL`，否则 `NULL`；有 `default` 时追加 `DEFAULT <表达式>`（原样输出，不加引号）。
- 外键不写进建表语句（与表序无关），统一放到末尾 `ALTER TABLE`。
- 索引统一 `CREATE INDEX`，放在建表之后。
- 不输出 `DROP`、字符集、存储引擎、表注释、`AUTO_INCREMENT`、`COMMENT ON`。
- 每个聚合落一张表，没有"无表聚合"的特例；`types` 里的 `read-model` 不是聚合，因此没有表。

## 4.4 语句顺序与分隔

1. 所有 `CREATE TABLE`，按表名字典序；
2. 所有 `CREATE INDEX`，按索引名字典序；
3. 所有 `ALTER TABLE ... ADD CONSTRAINT ... FOREIGN KEY`，按约束名字典序。

语句之间一个空行；文件末尾恰好一个换行。同一模型两次导出逐字节相同。

# 5 模块 API

包名统一 `com.only4.keel.model.*`；依赖方向 **view → loader → schema**，schema 不依赖任何 keel 模块。

## 5.1 keel-model-schema

```kotlin
package com.only4.keel.model.schema

object ModelSchema {
    const val RESOURCE_PATH: String = "keel/model/model.schema.json"
    fun validate(model: com.fasterxml.jackson.databind.JsonNode, fileName: String)
}
```

- 资源位置：`src/main/resources/keel/model/model.schema.json`。
- JSON Schema draft-07；`additionalProperties: false`；映射用 `patternProperties` 约束逻辑名字符集。
- 失败抛 `ModelShapeException(file: String, path: String, detail: String)`；`path` 由校验消息的 `instanceLocation` 转换（`/aggregates/WebsiteCustomer/fields/x` → `aggregates.WebsiteCustomer.fields.x`）。
- 只做**局部形状**校验；跨键约束由 loader 负责（§3.8）。

## 5.2 keel-model-loader

```kotlin
package com.only4.keel.model.loader

object KeelModelLoader {
    fun load(projectDir: java.nio.file.Path): KeelModel
    fun load(paths: ModelPaths): KeelModel
}

data class ModelPaths(val dir: java.nio.file.Path, val include: List<String>)

class KeelModel(
    val project: ProjectSpec,
    val contexts: Map<String, ContextSpec>,
    val aggregates: Map<String, AggregateSpec>,
    val operations: Map<String, OperationSpec>,
    val events: Map<String, EventSpec>,
    val endpoints: Map<String, EndpointSpec>,
    val types: Map<String, TypeSpec>,
    val sources: List<java.nio.file.Path>,
) {
    fun canonicalYaml(): String
}

class ModelException(
    val code: ErrorCode,
    val file: String,
    val path: String,
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)

enum class ErrorCode {
    CONFIG, MODEL_SHAPE, DUPLICATE_DEFINITION, UNRESOLVED_REFERENCE,
}
```

`ProjectSpec` / `AggregateSpec` / `FieldSpec` / `OperationSpec` / `EventSpec` / `EndpointSpec` / `TypeSpec` 放在同包，字段与 §3.3、§3.4 一一对应；默认值在 `Spec` 里落地（`required=false`、`max=255`、`storage=string`、`onDelete=restrict`），下游不用重复判空。

`load(projectDir)` 读 `keel.yaml` 的 `model` 段；`load(paths)` 直接给定目录与 pattern，供测试与 C3 CLI 使用。

## 5.3 keel-model-view

```kotlin
package com.only4.keel.model.view.ddl

enum class SqlDialect { H2 }

data class DdlOptions(
    val dialect: SqlDialect = SqlDialect.H2,
)

object DdlRenderer {
    fun render(model: KeelModel, options: DdlOptions = DdlOptions()): String
}
```

- `DdlOptions` 目前只有一个字段，但它把"方言"先钉在签名上：加 MySQL 8 时只加枚举值与分支，不改调用方。
- 不加 `keel.yaml` 的 `sql:` 配置段：C2 只有 H2，配置一个永远不会切换的开关没有收益。C3 的 CLI 真需要时再加字段。
- 传入的 `dialect` 不是 `H2` 时直接抛 `IllegalArgumentException`（本版本只有这一个实现），不要静默回落成 H2。该分支本版本不可达，保留作方言扩展的入口，不写测试、不加假枚举值。

# 6 依赖与版本

`gradle/libs.versions.toml` 追加：

```toml
[versions]
json-schema-validator = "1.3.1"

[libraries]
jackson-dataformat-yaml = { module = "com.fasterxml.jackson.dataformat:jackson-dataformat-yaml", version.ref = "jackson" }
json-schema-validator = { module = "com.networknt:json-schema-validator", version.ref = "json-schema-validator" }
```

选型理由与已验证事实：

- YAML 用 Jackson（`jackson-dataformat-yaml`），版本跟随已有 `jackson = 2.17.2`，不引入第二套解析器；SnakeYAML 由 Jackson 传递带入，不直接声明。
- JSON Schema 用 `com.networknt:json-schema-validator` **1.3.1**：它依赖 Jackson 2.15.3，Gradle 解析到仓库已有的 2.17.2，不触发全仓升级。1.5.x / 2.x 依赖 Jackson 2.18.3，3.x 已迁到 `tools.jackson`（Jackson 3），两档都会牵动 44 个模块，排除。
- 两个坐标已确认在 Maven Central 可解析（`1.3.1/` 与 `2.17.2/` 目录均返回 200）。

各模块 `build.gradle.kts`：

```kotlin
// model/keel-model-schema
plugins { id("buildsrc.convention.kotlin-jvm") }

dependencies {
    api(libs.jackson.module.kotlin)
    implementation(libs.json.schema.validator)

    testImplementation(platform(libs.junit.bom))
    testImplementation("org.junit.jupiter:junit-jupiter-api")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
```

```kotlin
// model/keel-model-loader
plugins { id("buildsrc.convention.kotlin-jvm") }

dependencies {
    api(project(":model:keel-model-schema"))
    api(libs.jackson.module.kotlin)
    implementation(libs.jackson.dataformat.yaml)

    testImplementation(platform(libs.junit.bom))
    testImplementation("org.junit.jupiter:junit-jupiter-api")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
```

```kotlin
// model/keel-model-view
plugins { id("buildsrc.convention.kotlin-jvm") }

dependencies {
    api(project(":model:keel-model-loader"))

    testImplementation(platform(libs.junit.bom))
    testImplementation("org.junit.jupiter:junit-jupiter-api")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
```

三个模块都追加 fixture 定位（测试直接读仓库里的 `model/examples/`，不复制文件）：

```kotlin
tasks.test {
    systemProperty("keel.examples.dir", rootProject.file("model/examples").absolutePath)
}
```

发布坐标由 `buildsrc.convention.kotlin-jvm` 自动生成，groupId 已统一为 `io.github.ldmoxeii`，新模块自动得到 `io.github.ldmoxeii:keel-model-*`，不需要手改。

# 7 Fixtures

位于 `model/examples/`，六个文件：四个切片 + 期望完整模型 + 期望 DDL。切片按上下文划分，操作与 endpoint 拆到不同文件，用来验证“归属不校验、引用全局解析”。

## 7.1 _shared.model.yaml

```yaml
project:
  name: qifu-website-demand
  description: 官网需求管理

contexts:
  website.demand:
    description: 官网需求提交与跟进

types:
  DemandStatus:
    kind: enum
    storage: string
    values:
      - { name: NEW, value: 1, description: 新提交 }
      - { name: ACCEPTED, value: 2, description: 已接单 }

  DemandSummary:
    kind: read-model
    description: 需求单分页项，只产 DTO
    fields:
      demandId: { type: uuid, required: true }
      code: { type: string, required: true }
      status: { type: DemandStatus, required: true }
```

## 7.2 website-customer.model.yaml

```yaml
aggregates:
  WebsiteCustomer:
    context: website.demand
    table: website_customer
    description: 官网客户
    fields:
      id: { type: uuid, managed: identifier.uuid7 }
      tenantId: { type: long, managed: scope.tenant, required: true }
      rootOrgId: { type: long, managed: initialization.request-context, required: true }
      companyName: { type: string, max: 255, required: true }
      domain: { type: string, max: 255, required: true }
      updatedUserId: { type: long, managed: enrichment.audit-actor.updated-user-id }
      createdAt: { type: datetime, managed: enrichment.audit-time.created-at, required: true }
      updatedAt: { type: datetime, managed: enrichment.audit-time.updated-at, required: true }
    unique:
      - { columns: [tenantId, companyName] }
    indexes:
      - { columns: [domain] }
```

`updatedUserId` 的 `managed` 值不是 cap4k 内置的 13 个键之一，而是 POC 通过 `ManagedFieldCatalogContribution` 贡献的键。它必须通过模型层校验——这条 fixture 就是 A12 的证据。

## 7.3 website-demand.model.yaml

```yaml
aggregates:
  WebsiteDemand:
    context: website.demand
    table: website_demand
    description: 官网需求单
    fields:
      id: { type: uuid, managed: identifier.uuid7 }
      customerId: { type: uuid, references: WebsiteCustomer, required: true }
      status: { type: DemandStatus, required: true }
      content: { type: text, required: true }
      createdAt: { type: datetime, managed: enrichment.audit-time.created-at, required: true }

operations:
  SubmitWebsiteDemand:
    kind: command
    context: website.demand
    input:
      domain: { type: string, required: true }
      companyName: { type: string, required: true }
    output:
      success: { type: boolean, required: true }

  AcceptWebsiteDemand:
    kind: command
    context: website.demand
    input:
      demandId: { type: uuid, required: true }

  PageWebsiteDemandFollowUps:
    kind: query
    context: website.demand
    description: 分页查询租户内需求单
    input:
      pageNum:  { type: int, required: true }
      pageSize: { type: int, required: true }
    output:
      totalCount: { type: long, required: true }
      items: { type: "list<DemandSummary>", required: true }
      statusCounts: { type: "map<string,int>", required: true }

  ResolveWebsiteUser:
    kind: capability
    context: website.demand
    input:
      mobile: { type: string, required: true }
    output:
      userId: { type: long }

events:
  WebsiteDemandAccepted:
    kind: domain
    aggregate: WebsiteDemand
    description: 需求被接单
    fields:
      demandId: { type: uuid, required: true }
      acceptedBy: { type: long }

  WebsiteDemandSubmitted:
    kind: integration
    aggregate: WebsiteDemand
    eventName: website.demand.submitted
    fields:
      demandId: { type: uuid, required: true }
      code: { type: string, max: 64, required: true }

endpoints:
  AcceptWebsiteDemand:
    transport: http
    method: POST
    path: /website/demand/{id}/accept
    operationId: website.demand.accept
```

三个操作的 `context` 都是 `website.demand`，只表示骨架落在 `application/commands/website/demand` 这一类路径下，不表示它们只碰一个聚合——`SubmitWebsiteDemand` 实际会同时动客户与需求单，那属于 handler 体。

两个事件的 `aggregate` 都指向 `WebsiteDemand`：这是模型里唯一一条"领域对象 → 聚合"的绑定。`kind` 区分进程内（`domain`）与对外（`integration`），覆盖 A16；一个有 `max` 的字符串字段用来确认事件字段走 ValueField 规则（A17）。

`items` 是 `list<DemandSummary>`（元素是另一份切片里的 `read-model`），`statusCounts` 是 `map<string,int>`（键值都是标量），两者合起来覆盖 A10；`ResolveWebsiteUser` 是 `capability`，没有 endpoint，覆盖 A9。

这个 endpoint 只声明路径、方法、契约标识和缺省的 IO，不声明它调用 `AcceptWebsiteDemand`——两者的关系由 handler 代码决定（D21）。

## 7.4 website-demand.api.model.yaml

```yaml
endpoints:
  SubmitWebsiteDemand:
    transport: http
    method: POST
    path: /website/demand/submit
    operationId: website.demand.submit

  PageWebsiteDemandFollowUps:
    transport: http
    method: POST
    path: /website/demand/page
    operationId: website.demand.followup.page

  WebsiteDemandCallback:
    transport: event
    event: crm.demand.updated
    input:
      demandId: { type: uuid, required: true }
      changedAt: { type: datetime, required: true }
```

两个 endpoint 的 `operationId` 与同名操作没有关系，是独立的对外契约标识：`SubmitWebsiteDemand` 这个类名改了，`website.demand.submit` 不动。这是 A13 的证据。

`WebsiteDemandCallback` 是**入站集成事件**：没有 `method` / `path`，只有 `event`，生成的是订阅外部事件的入口（subscriber），不是我们发布的事实。这是 A18 的证据。它没写 `operationId`，派生值是 `website-demand-callback`，规范化输出里不出现该键——这是 A13 的另一半。

## 7.5 expected-full.model.yaml

等于四个切片装配 + §3.9 规范化：键排序、默认值省略（含 `required: false`、`storage: string`）、`fields/input/output` 保留声明顺序。注意两处默认值省略的证据：`types.DemandStatus.storage`、`aggregates.WebsiteCustomer.fields.updatedUserId.required`。

```yaml
aggregates:
  WebsiteCustomer:
    context: website.demand
    description: 官网客户
    fields:
      id: { managed: identifier.uuid7, type: uuid }
      tenantId: { managed: scope.tenant, required: true, type: long }
      rootOrgId: { managed: initialization.request-context, required: true, type: long }
      companyName: { max: 255, required: true, type: string }
      domain: { max: 255, required: true, type: string }
      updatedUserId: { managed: enrichment.audit-actor.updated-user-id, type: long }
      createdAt: { managed: enrichment.audit-time.created-at, required: true, type: datetime }
      updatedAt: { managed: enrichment.audit-time.updated-at, required: true, type: datetime }
    indexes:
      - { columns: [domain] }
    table: website_customer
    unique:
      - { columns: [tenantId, companyName] }
  WebsiteDemand:
    context: website.demand
    description: 官网需求单
    fields:
      id: { managed: identifier.uuid7, type: uuid }
      customerId: { references: WebsiteCustomer, required: true, type: uuid }
      status: { required: true, type: DemandStatus }
      content: { required: true, type: text }
      createdAt: { managed: enrichment.audit-time.created-at, required: true, type: datetime }
    table: website_demand
contexts:
  website.demand:
    description: 官网需求提交与跟进
endpoints:
  AcceptWebsiteDemand:
    method: POST
    operationId: website.demand.accept
    path: /website/demand/{id}/accept
    transport: http
  PageWebsiteDemandFollowUps:
    method: POST
    operationId: website.demand.followup.page
    path: /website/demand/page
    transport: http
  SubmitWebsiteDemand:
    method: POST
    operationId: website.demand.submit
    path: /website/demand/submit
    transport: http
  WebsiteDemandCallback:
    event: crm.demand.updated
    input:
      demandId: { required: true, type: uuid }
      changedAt: { required: true, type: datetime }
    transport: event
events:
  WebsiteDemandAccepted:
    aggregate: WebsiteDemand
    description: 需求被接单
    fields:
      demandId: { required: true, type: uuid }
      acceptedBy: { type: long }
    kind: domain
  WebsiteDemandSubmitted:
    aggregate: WebsiteDemand
    eventName: website.demand.submitted
    fields:
      demandId: { required: true, type: uuid }
      code: { max: 64, required: true, type: string }
    kind: integration
operations:
  AcceptWebsiteDemand:
    context: website.demand
    input:
      demandId: { required: true, type: uuid }
    kind: command
  PageWebsiteDemandFollowUps:
    context: website.demand
    description: 分页查询租户内需求单
    input:
      pageNum: { required: true, type: int }
      pageSize: { required: true, type: int }
    kind: query
    output:
      totalCount: { required: true, type: long }
      items: { required: true, type: "list<DemandSummary>" }
      statusCounts: { required: true, type: "map<string,int>" }
  ResolveWebsiteUser:
    context: website.demand
    input:
      mobile: { required: true, type: string }
    kind: capability
    output:
      userId: { type: long }
  SubmitWebsiteDemand:
    context: website.demand
    input:
      domain: { required: true, type: string }
      companyName: { required: true, type: string }
    kind: command
    output:
      success: { required: true, type: boolean }
project:
  description: 官网需求管理
  name: qifu-website-demand
types:
  DemandStatus:
    kind: enum
    values:
      - { description: 新提交, name: NEW, value: 1 }
      - { description: 已接单, name: ACCEPTED, value: 2 }
  DemandSummary:
    description: 需求单分页项，只产 DTO
    fields:
      demandId: { required: true, type: uuid }
      code: { required: true, type: string }
      status: { required: true, type: DemandStatus }
    kind: read-model
```

该文件用于**结构比较**，不比较字节（D12）：测试把期望文件与 `canonicalYaml()` 输出都解析成 `JsonNode` 再 `equals`。因此容器类型外面的引号只是本文件的写法偏好，不构成契约；解析后两边都是字符串 `list<DemandSummary>`。

## 7.6 expected-schema.sql

```sql
CREATE TABLE IF NOT EXISTS website_customer (
  id varchar(36) NOT NULL,
  tenant_id bigint NOT NULL,
  root_org_id bigint NOT NULL,
  company_name varchar(255) NOT NULL,
  domain varchar(255) NOT NULL,
  updated_user_id bigint NULL,
  created_at timestamp NOT NULL,
  updated_at timestamp NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_website_customer_tenant_id_company_name UNIQUE (tenant_id, company_name)
);

CREATE TABLE IF NOT EXISTS website_demand (
  id varchar(36) NOT NULL,
  customer_id varchar(36) NOT NULL,
  status varchar(32) NOT NULL,
  content varchar(4000) NOT NULL,
  created_at timestamp NOT NULL,
  PRIMARY KEY (id)
);

CREATE INDEX idx_website_customer_domain ON website_customer (domain);

ALTER TABLE website_demand ADD CONSTRAINT fk_website_demand_customer_id FOREIGN KEY (customer_id) REFERENCES website_customer (id);
```

该文件按**字节**比较，末尾一个换行。
# 8 测试

| 验收 | 模块 | 类 | 方法 |
|---|---|---|---|
| A1 | loader | `KeelModelLoaderTest` | `assemblesFragmentsIntoExpectedModel`（结构相等） |
| A2 | loader | `KeelModelLoaderTest` | `assemblyIsOrderIndependent` |
| A3 | loader | `KeelModelLoaderTest` | `duplicateDefinitionAcrossFilesFails` |
| A4 | loader | `KeelModelLoaderTest` | `objectSplitAcrossFilesFails` |
| A5 | loader | `KeelModelLoaderTest` | `canonicalYamlIsIdempotentAndByteStable` |
| A6 | loader | `KeelModelLoaderTest` | `resolvesCrossFileFieldAndTypeReferences` / `unresolvedReferenceReportsSourceFile` |
| A7 | schema + loader | `ModelShapeValidatorTest` | `missingRequiredKeyFailsWithPath` |
| A8 | view | `DdlRendererTest` | `rendersExpectedSchema` / `rendersByteIdenticalOnSecondRun` |
| A9 | schema + loader | `OperationKindTest` | `operationRequiresContext` / `endpointHasNoOperationBinding` |
| A10 | loader | `ValueTypeTest` | `parsesListAndMap` / `nestedContainerFails` / `unknownElementTypeFails` |
| A11 | view | `DdlRendererTest` | `readModelHasNoTable` |
| A12 | schema | `ModelShapeValidatorTest` | `acceptsPluginManagedPolicyKey` / `rejectsMalformedManagedKey` |
| A13 | schema + loader | `OperationIdTest` | `explicitOperationIdIsKept` / `operationIdDerivesFromLogicalName` / `derivedOperationIdIsOmitted` |
| A14 | view | `DdlOptionsTest` | `defaultDialectIsH2`（本版本 `SqlDialect` 只有 `H2`，方言守卫分支不可达，不写断言） |
| A15 | schema | `OperationShapeTest` | `operationRejectsAggregatesKey` |
| A16 | schema + loader | `EventShapeTest` | `eventRequiresAggregate` / `eventAggregateMustResolve` / `eventKindIsEnumerated` |
| A17 | schema | `EventShapeTest` | `eventFieldsAllowContainersAndReadModel` / `eventFieldsRejectModelFieldAttributes` |
| A18 | schema + loader | `EndpointTransportTest` | `eventTransportRequiresEvent` / `eventTransportForbidsRoute` |
| A19 | schema | `EventNameTest` | `integrationRequiresEventName` / `domainEventHasNoEventName` |

断言约定：

- 错误用例断言 `ModelException.code`、`.file`、`.path` 三个结构化字段，文案只断言关键子串。
- 顺序无关用例：四个切片按正序、逆序、以及一次固定洗牌分别装配，三次 `canonicalYaml()` 必须逐字节相同。
- 规范化用例断言两次 `canonicalYaml()` 字面相等，且把输出再喂回 loader 后输出仍相同（幂等）。
- DDL 用例与 `expected-schema.sql` 做字面比较，同时断言第二次 `render` 结果与第一次逐字节相同。
- A10 的容器用例直接对 `type` 字符串取样：`list<DemandSummary>` 解析成容器节点，`list<list<string>>` 抛 `MODEL_SHAPE`，`list<Missing>` 抛 `UNRESOLVED_REFERENCE`。
- A12 断言插件贡献的键（`enrichment.audit-actor.updated-user-id`）通过校验，非法格式（如 `Audit_Actor`）报 `MODEL_SHAPE`。
- A13 断言显式 `operationId` 原样保留；未声明时派生为 kebab 形态（`WebsiteDemandCallback` → `website-demand-callback`）且规范化输出不写该键；值含大写或下划线报 `MODEL_SHAPE`。
- A14 断言 `DdlOptions()` 的默认值是 `H2`，且 `render(model)` 与 `render(model, DdlOptions(SqlDialect.H2))` 输出逐字节相同。方言守卫 `require(dialect == SqlDialect.H2)` 保留在实现里，作为将来加方言时的入口；本版本枚举只有一个值，该分支不可达，因此不写成验收断言，也不得为了覆盖它而添加假枚举值。
- 所有测试从 `System.getProperty("keel.examples.dir")` 取 fixture 根目录，不写死绝对路径。
# 9 文档同步

本 change 内完成，属于交付范围而不是非目标：

| 文件 | 改动 |
|---|---|
| `docs/keel/keel-model-design.md` | §2 文件形状改为“任意文件名 + 对象原子/唯一”，顶层键收敛为七键（含 `events`）；§3 合并语义改写为装配语义；§5 补 `fields/input/output` 保序与类型规范化；§6 只保留 `ddl` 并删除 `design-json`、`doc`，注明默认 H2；§10 增加 DDL 与 capability / 容器 / read-model / operationId / 事件用例 |
| `docs/keel/keel-product-family-positioning.md` | §5.1 “合并规则三条”改为“分区装配：对象原子、全局唯一、顺序无关”；§5.3 样例去掉 `lifecycle`、补 `capability` 与 `read-model`；§5.4 视图清单去掉 `design.json`，注明 DDL 默认 H2；§5.7 目录树 `build/keel/views/` 行去掉 `design.json`；§9 已知缺口同步 |
| `docs/keel/keel-diagram-design.md` | 图只覆盖命令流程、查询不出独立图；第一跳 `endpoint → command` 来自模型，后续边来自分析器调用图；模型不保存 `calls` |
| `docs/keel/keel-regeneration-design.md` | §3.1 流水线步骤 `merge(sources)` 改为 `assemble(sources)`，删除 override/remove 描述；§9 验证用例同步 |
| `docs/keel/keel-repo-reorg-plan.md` | 仅在模块清单处补 `model/` 分组；若已包含则不动 |

不新增独立格式文档：§3 内容迁入 `keel-model-design.md`，避免同一份规格两处维护。
# Non-goals

- 不接生成器与分析器；本 change 只产出库 API。
- 不生产 `design.json` 视图，也不生产 `doc` 清单视图（D2）。
- 不改 `cap4k { }` Gradle DSL，也不做配置外置改造（属 C3/C4）。
- 不提供 `keel model fmt` 命令行入口；规范化以库 API 交付，命令留给 C3 的 CLI。
- 不做旧项目一次性 `import`；`keel-generator-source-design-json` 作为输入适配器本次不动。
- 不做可视化模型编辑器、不做模型格式版本迁移器。
- 不在模型里放业务逻辑、SQL 片段、类名映射。
- 不引入 manifest 索引。
- 不定义 `contracts` / `infrastructure`（D5）。

# Constraints

- 只依赖第三方 YAML 与 JSON Schema 库，不依赖 keel 其它模块的生成逻辑。
- 规范化必须幂等：等价输入规范化后逐字节相同。
- 错误必须可直接定位：文件名 + 键路径 + 期望 + 实际，不允许“merge failed”这类信息。
- 视图产物由调用方落盘，本 change 只保证内容。
- 不引入 Java 反射式映射把 YAML 直接灌进 data class 而不校验：必须先 schema 校验，再转换。

# Acceptance examples

- **A1** `model/examples/` 下四个切片装配后得到期望的完整模型。
- **A2** 同一组切片以任意顺序交给 loader，规范化输出逐字节相同。
- **A3** 同一对象在两个文件中定义时报错，错误文本包含两处来源文件与键路径。
- **A4** 把一个对象的属性拆到两个文件（A 给 `fields`、B 给 `unique`）同样报错，不允许"半个对象"。
- **A5** 同一输入规范化两次，输出逐字节相同。
- **A6** 跨文件引用正确解析：`WebsiteDemand.customerId` 的 `references` 指向另一文件的聚合、`status` 的类型指向 `_shared` 里的枚举；引用不存在时报 `UNRESOLVED_REFERENCE` 并指出来源文件与已定义名字。
- **A7** 片段缺必需键时由 Schema 校验报错，而不是运行到一半才失败。
- **A8** 由示例模型导出的 DDL 含表名、列类型、主键、唯一约束、外键与索引；同一模型导出两次逐字节相同。
- **A9** 三类操作都必须声明 `context`（落点），缺 `context` 报 `MODEL_SHAPE`；endpoint 里没有"调用哪个操作"的字段，写了 `operation` 这类未知键 → `MODEL_SHAPE`。
- **A10** `list<DemandSummary>` 与 `map<string,int>` 能解析并原样出现在规范化输出；`list<list<string>>` 报 `MODEL_SHAPE`；`list<Missing>` 报 `UNRESOLVED_REFERENCE`。
- **A11** `types.DemandSummary` 声明为 `read-model` 时，DDL 里不出现 `demand_summary` 表，也不产生任何列。
- **A12** `managed: enrichment.audit-actor.updated-user-id`（不在内置 13 键内）通过模型层校验；非法格式（如 `Audit_Actor`）报 `MODEL_SHAPE`。
- **A13** `operationId` 可省略：缺省按逻辑名派生 kebab 形态，规范化输出中省略；显式给出时原样保留并与逻辑名解耦；值必须匹配 `[a-z][a-z0-9-]*(\.[a-z][a-z0-9-]*)*`，否则 `MODEL_SHAPE`。
- **A14** 默认方言是 H2，不传 `options` 与显式传 `DdlOptions(SqlDialect.H2)` 输出逐字节相同。
- **A15** operations 不声明依赖聚合：写 `aggregates: [...]` 视为未知键，报 `MODEL_SHAPE`。
- **A16** `events` 必须声明 `aggregate` 且能解析到聚合；`kind` 只能是 `domain` / `integration`，其它值报 `MODEL_SHAPE`。
- **A17** 事件字段按 ValueField 规则：允许 `list<T>` / `map<K,V>` 与 `read-model` 引用；写 `column` / `managed` / `references` / `onDelete` / `default` 报 `MODEL_SHAPE`。
- **A18** `transport: event` 的入口必须有 `event`，且不得出现 `method` / `path`（出现任一即 `MODEL_SHAPE`）；它只进 `endpoints`，不产生 `events` 条目。
- **A19** `kind: integration` 必须声明 `eventName`；`kind: domain` 不接受 `eventName` / `persist`（出现即未知键，`MODEL_SHAPE`）。
# Decisions

- **D1 视图层只保留 DDL。** `keel-model-view` 模块名保留，内部只有 `ddl` 一个实现。
- **D2 不生产 `design-json` 与 `doc` 视图。** 前者唯一理由是兼容旧工具，与“不做兼容”冲突；后者是模型 YAML 的第二份投影，必然漂移。
- **D3 仓库内提供 `model/examples/` fixture。** A1、A6、A8 需要可执行输入，C3 的 CLI 也会直接复用。
- **D4 `keel.yaml` 的 `model` 配置段由模型层自己读取。** 片段发现只实现一次。
- **D5 模型只认七个键，contracts / infrastructure 不建模。** 契约是 endpoint 与集成事件的投影产物，写进模型就是第三份真相；基础设施需求是部署与技术选型，属于 `keel.yaml` 的运行时配置。两者都不设键，出现即按未知键报 `MODEL_SHAPE`。事件不是投影也不是配置，它是领域事实，因此单独成键（D23）。
- **D6 装配语义取代合并语义：对象原子 + 对象唯一 + 顺序无关。** 文件是模型的切片，不是增量补丁；没有先后、没有父子。
- **D7 单一 `DUPLICATE_DEFINITION` 取代三态冲突。** 设计文档里的“重复新增 / 该改未标 / override 目标缺失 / remove 目标缺失”全部消失，只剩“定义了两次”。
- **D8 规范化保序白名单：`fields` / `input` / `output`。** 列序与构造参数序有语义；其余映射按键排序。
- **D9 依赖选型：Jackson YAML 2.17.2 + networknt 1.3.1。** 不牵动全仓 Jackson 版本，已验证坐标可解析。
- **D10 错误模型：四个错误码 + fail-fast + 结构化字段。** 异常暴露 `code/file/path`，文案只作人读。
- **D11 DDL 默认方言是 H2，MySQL 8 推后。** `DdlOptions.dialect` 默认 `H2`，枚举本版本只有 `H2`；POC 全链路是 H2，没有消费者也没有验证环境的方言不写映射。外键与索引用独立语句、排在建表之后：表序与依赖顺序解耦，输出稳定。
- **D12 A1 用结构相等，A8 用字面相等。** 渲染细节（缩进、流式/块式）不应成为验收的隐性契约；DDL 格式已完全规定，可以字节比较。
- **D13 分区是约定，不是格式约束。** loader 不校验对象"归属哪个文件"，只保证每个对象恰好定义一次。操作与 endpoint 因此不需要按文件推导归属，也不会因为换布局而改格式。
- **D14 默认食谱为按上下文分区。** `keel new` 生成的布局为 `model/_shared.model.yaml`（project/contexts/types）+ `model/<context>.model.yaml`（该上下文的聚合、操作、endpoint）。单文件与“结构 + 竖切”都合法，切换布局不需要改 schema。
- **D15 `managed` 只校验键格式，不枚举策略键。** 策略集合是可扩展的（内置 13 个 + 插件通过 `ManagedFieldCatalogContribution` 贡献的键），schema 写死枚举会把扩展机制锁死在模型层。存在性由生成阶段的策略目录校验；模型层不维护清单。
- **D16 `operations.kind` 增加 `capability`。** capability 是没有对外入口、被命令/查询复用的领域能力，和命令、查询一样必须声明 `context`。POC 的 `ResolveWebsiteUser` / `ResolveWebsiteMediaUrls` / `ResolveWebsiteTemplateResource` 就是这类。
- **D17 值字段支持一层容器类型。** `list<T>` 与 `map<K,V>`，元素与键值只能是标量或 `types` 逻辑名，禁止嵌套。物理列（`aggregates.*.fields`）不允许容器，也不允许引用 `read-model`。
- **D18 `types.kind` 增加 `read-model`。** 读模型用 `types.<Name>` + `kind: read-model` 表达，不新增顶层键；只产 DTO，不产表、仓储、聚合，DDL 忽略。
- **D19 `operationId` 可选，缺省按逻辑名派生。** 它是消费方依赖的稳定契约标识，与 handler 类名解耦；写出来就固定，不写就按"大写断词 + kebab"派生（`SubmitWebsiteDemand` → `submit-website-demand`），规范化时省略派生值。派生不是契约承诺：一旦对外发布，把它显式写进模型。默认值只依赖 endpoint 自己的逻辑名，不依赖它与操作的绑定（D21）。
- **D20 模型不保存调用边。** 不设 `operations.*.calls`，也不设 endpoint → operation 绑定（见 D21）。模型只描述"有哪些操作、哪些入口"；"谁调谁"全部由分析器的代码调用图提供。
- **D21 endpoint 不绑定 operation，与 D-026 一致。** 生成器只产骨架，具体调谁写在 handler 体里；一个入口可能先查若干次、再发一个命令，模型无法用单值字段表达，用列表表达又等于在模型里重建调用边（违反 D20）。要看"这个入口经手了哪些命令"，由分析器从代码读，不写进模型。
- **D22 operations 不声明 `aggregates[]`；`context` 是落点不是归属。** 操作与聚合之间没有结构绑定：一个命令可能碰多个聚合、可能只经由能力间接碰、也可能一个都不碰，写进模型就是需要手工维护的第二份事实。真正与聚合绑定的只有事件，而那条绑定写在 `events.*.aggregate` 里（D23）。`context` 表达的是生成落点（`application/commands/<context>/`），不表达独占——能力被其他上下文调用是正常现象。
- **D23 `events` 成为第七个顶层键。** 事件是领域事实（由哪个聚合抛出、载荷是什么），生成器要据此产事件类，和聚合、字段同级；`kind: domain | integration` 区分进程内事件与对外集成事件，后者与 endpoint 一起构成契约投影的输入。`aggregate` 必填且唯一，是全模型唯一一条"领域对象 → 聚合"的绑定。契约与基础设施依旧不进模型（D5 不变）：前者是投影，后者是配置。
- **D24 入站集成事件是入口，写在 `endpoints` 而不是 `events`。** 外部发进来的事件不由我们的聚合抛出，放进 `events` 会被迫编一个 `aggregate`；它在流程里与 HTTP 入口同性质——是起点。因此 `transport` 增加 `event`，用 `event` 声明订阅的事件标识、`input` 声明载荷，禁止 `method` / `path`。这也延续旧设计里 `integration_event` 的 inbound/outbound 之分：outbound 是 `events.kind: integration`，inbound 是入口。
- **D25 `eventName` 只属于对外事件，`persist` 不进模型。** `kind: integration` 必须有 `eventName`（对外语言标识）；`kind: domain` 是进程内对象，身份即逻辑名，不需要也不允许 `eventName`。事件是否落库由运行时的事件存储 / outbox 策略决定——旧模型的 `persist` 是把生成策略混进领域模型，属于这次要拆掉的妥协。
# Verification

```powershell
./gradlew :model:keel-model-schema:test :model:keel-model-loader:test :model:keel-model-view:test
./gradlew check
```

补充检查：

- `rg -n "design-json|design\.json" docs/keel/` 应只剩“已作废”说明，不应有视图实现或消费者描述。
- `rg -n "keel-model" settings.gradle.kts` 应恰好三条。
- `rg -n "tinyint\(1\)|datetime\(3\)|MYSQL_8|MySQL 8" docs/keel/ docs/comet/changes/keel-model-layer/` 应只命中“推后/不做”的说明，不应有映射表。
- 模型文档中不得出现以 `calls` 为键的字段（例如 `operations.*.calls`）；应为 0 命中。
- `git status` 中 `model/` 下不应出现 `build/` 产物（`.gitignore` 已覆盖 `build/`）。

# Known pitfalls

- `gradle/libs.versions.toml` 目前没有 YAML 与 JSON Schema 条目，不新增则编译直接失败。
- networknt 1.3.1 传递声明 Jackson 2.15.3，Gradle 会解析到已有的 2.17.2；不要为此显式升级 Jackson，也不要加 `resolutionStrategy.force`。
- Jackson YAML 默认对重复键不报错（后者覆盖前者）。必须开启 `STRICT_DUPLICATE_DETECTION`，否则同一文件里写两遍会静默生效。
- `fields` 是映射但顺序有语义，全程用 `ObjectNode` / `LinkedHashMap`，任何一次转 `HashMap` 都会打乱列序。
- **不要在任何地方假设文件名格式、编号、前缀或目录层级**——那是把迭代语义偷偷放回来。发现文件只按 `include` 匹配，语义只看对象名。
- 装配完成后必须**再跑一次 schema 校验**：单个文件合法不等于整体合法。
- 文件排序用相对路径字符串，不按 `Path` 比较（Windows 下盘符与大小写会让顺序不稳定）。
- 顺序无关性必须用测试钉住：洗牌输入后 `canonicalYaml()` 仍逐字节相同。这是 D6 的唯一可执行证据。
- Jackson YAML 输出遇到 `on` / `off` / `yes` / `no` / 数字样字符串会自动加引号，属于正常行为，不要为了“好看”关掉 MINIMIZE_QUOTES 之外的保护。
- `scripts/validate-current-runtime-facts.ps1` 只校验 runtime 事实，本 change 不纳入，不改脚本。
- `scripts/export-capability-contract-facts.ps1` 导出的是 pipeline capability，新模块没有 descriptor，不需要注册。
- `.github/workflows/ci.yml` 直接跑 `./gradlew check`，新模块自动纳入；`classify-ci-change.ps1` 只区分 docs / governance-skill，`model/` 路径会自动走完整 Gradle 检查，两者都不需要改。
- 三个新模块会被 `buildsrc.convention.kotlin-jvm` 自动发布，`keel-model-view` 的 POM 会带 `keel-model-loader` 依赖（`api`），这是预期。
- **不要为 `managed` 写枚举。** 内置键会变、插件会加键；写死的结果是模型层拒绝合法模型。只校验正则。
- **`read-model` 不得被当成实体。** DDL 只遍历 `aggregates`；如果有人把 `read-model` 塞进 `aggregates`，那是另一个聚合，会无中生有一张表。
- **endpoint 没有 operation 字段。** 想加回"这个入口调哪个命令"时先想清楚：一个入口可能调多个操作，单值字段必然说谎；写成列表就等于在模型里重建调用边，与 D20 冲突。要走代码事实那条路。
- **operations 没有 aggregates 字段。** 同理：命令碰哪些聚合由 handler 体决定，且常常是间接的（经能力、经仓储）。真要分析影响面，让分析器从代码读，别让模型维护一份会过期的依赖清单。
- **`context` 别当成独占声明。** 它只决定包路径。如果你发现自己在写"这个能力不能给别的上下文用"的规则，那条规则不在本模型里——跨上下文调用是允许的。
- **入站集成事件不要写进 `events`。** 它没有 `aggregate`，写了就得编一个；它是入口，写在 `endpoints` 且 `transport: event`。
- **`eventName` 不是类名。** 它是发布到消息中间件的路由键/契约标识，与事件逻辑名解耦；改名时契约不能跟着断。
- **H2 与 MySQL 的类型映射不能混用。** `tinyint(1)`、`datetime(3)`、`json` 都是 MySQL 写法，在 H2 里要么不认，要么让 Hibernate `validate` 报类型不匹配。
- **容器解析不能静默放过未知元素。** `list<DemandSummary>` 里的 `DemandSummary` 必须查 `types`；拼错时若退化成字符串类型，会在生成阶段产生一个不存在的 DTO。
- **图不能从模型补调用边。** 模型里没有 `calls`，调用关系只有分析器知道；想在模型里补一张"我期望的调用图"，等于给代码和第二真相开了口子。
# Execution order

1. `settings.gradle.kts` 加三条 include；`libs.versions.toml` 加依赖。
2. 建三个模块骨架与 `build.gradle.kts`（含 fixture system property）。
3. 写 `keel/model/model.schema.json` 与 `ModelSchema`。
4. 写 loader：配置读取 → 文件读取（严格重复键）→ 单文件 schema 校验 → 装配（对象原子/唯一，顺序无关）→ 引用解析 → 装配结果复核 → 规范化。
5. 写 `DdlRenderer`。
6. 写 `model/examples/` 六个 fixture（`expected-*` 先人工定稿，再由测试比对）。
7. 写测试并按 §8 命名。
8. 跑 §Verification，修正到全绿。
9. 按 §9 同步三份文档。

# Open questions

无。
