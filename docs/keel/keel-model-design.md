# Keel 模型层设计

> 状态：方案已定，未实施。承载 D-009、D-013、D-016、D-017、D-019、D-020、D-040。
> 定位见 [PRD](./keel-product-family-positioning.md)；生成器机制见 [再生成设计](./keel-regeneration-design.md)。

## 1. 职责边界

模型层只做三件事：**读片段、合并成一份完整模型、导出视图**。

不管代码生成（生成器），不管代码读回（分析器）。它是这两者的公共输入。

## 2. 文件形状

一个迭代一个文件，命名 `<四位序号>-<slug>.model.yaml`：

```text
model/
  0001-baseline.model.yaml
  0002-customer-submit.model.yaml
  0003-complex-template.model.yaml
```

每个文件可以只写这次改动涉及的子集，顶层键固定为：

`project` / `contexts` / `aggregates` / `operations` / `endpoints` / `contracts` / `infrastructure` / `types`

片段示例：

```yaml
# 0002-customer-submit.model.yaml
aggregates:
  WebsiteCustomer:
    table: website_customer
    fields:
      companyName: { type: string, max: 255, required: true }

operations:
  SubmitWebsiteDemand:
    kind: command
    aggregates: [WebsiteCustomer, WebsiteDemand]

endpoints:
  SubmitWebsiteDemand: { transport: http, method: POST, path: /website/demand/submit }
```

## 3. 合并语义

按文件名排序依次合并。三条规则、四类错误：

| 场景 | 判据 | 结果 |
|---|---|---|
| 新增 | 该键此前未出现 | 直接并入 |
| 修改 | 该键已存在且标了 `override: true` | 覆盖指定字段 |
| 删除 | 显式写了 `remove: [...]` | 移除指定子项 |
| 重复新增 | 同一键在两个文件里都以"新增"出现 | **报错** |
| 该改未标 | 该键已存在，却当新增写入 | **报错** |
| override 目标不存在 | 标了 `override` 但从没定义过 | **报错** |
| remove 目标不存在 | 标了 `remove` 但目标不在 | **报错** |

核心原则：**"没写"永远不等于"删除"，"又写了一遍"永远不等于"覆盖"。**

跨文件引用在合并完成后统一解析：`0002` 的 endpoint 可以引用 `0001` 定义的 operation，解析失败报引用错误并指出来源文件。

## 4. 身份

模型里的身份是**逻辑名**（`WebsiteCustomer`、`SubmitWebsiteDemand`），不是 JVM 全限定名。

JVM 包名由 `keel.yaml` 的 `basePackage` 加 `artifactLayout` 推导。这样：

- 改包名或模块布局，模型不动；
- 改逻辑名，是一次显式的重命名，而不是"看起来像另一个东西"。

与 Wow manifest 的 `$defs` + `x-wow-class` 是同一个思路：模型身份与物理类型解耦。

## 5. 规范化（D-040）

规范化后的模型是**唯一可比较形态**：

- 键按字典序排序；
- 取默认值的字段省略（`required: false`、空数组、空对象）；
- 集合去重并排序；有语义顺序的（如 `fields` 声明顺序、`targets`）保留原序；
- 固定换行符 `\n`，末尾单个换行。

三个用途：

1. `keel model fmt` 把片段整理成规范形态，diff 干净；
2. `keel.lock` 的 `model.digest` 基于规范形态，跨机器一致；
3. 分析器快照与模型比对的前提（D-018）——两侧不规范化，diff 永远不为空。

## 6. 视图（D-013）

| 视图 | 内容 | 消费者 |
|---|---|---|
| `ddl` | `schema.sql` | DBA、迁移脚本 |
| `design-json` | 旧格式 JSON | 旧工具、文档站 |
| `doc` | 聚合 / 操作 / endpoint 清单 | 人验收（可选） |

规则：**单向**。模型 → 视图，视图不回流。视图落在 `build/keel/views/`，默认不提交；外部确实需要时才导出并标"生成物，勿手改"。

旧项目接入用一次性 `import`，导入即归一，不保留为持续入口——否则 `schemaOverrides` 那类双真相源会重新长出来。

## 7. 读取配置（D-019）

`keel.yaml` 里只有两项：

```yaml
model:
  dir: model
  include: ["*.model.yaml"]
```

按匹配到的文件名排序读，顺序确定。

**不做 manifest 索引**：目录 + glob + 文件名排序已经确定，"读哪些文件"是配置项；再加一层 manifest，就多一个需要同步的真相源。

## 8. 三段链的接口约束（D-020）

```text
分析 → 合并 → 生成
```

约束只有一条：**生成器只接受"单个完整模型文件"，不接受多文件。**

否则生成器内部会再实现一遍合并逻辑，与 loader 分叉——两处对 `override` 的理解迟早不一致。合并只实现一次，在模型层。

这也是生成器能是纯函数（D-037）的前提：输入是一份已经确定的模型，不是一堆待合并的片段。

## 9. 校验与错误

| 层 | 何时 | 校验什么 |
|---|---|---|
| JSON Schema | 片段读入时 | 形状：键名、类型、必填 |
| loader 语义 | 合并时 | 冲突：重复新增、override/remove 目标、引用解析 |

错误信息必须能直接定位：文件名 + 键路径 + 期望 + 实际。不允许"merge failed"这种。

## 10. 验证用例

1. 两个片段合并 → 得到预期的完整模型。
2. `override` 目标不存在 → 报错并指出文件与键路径。
3. `remove` 目标不存在 → 报错。
4. 同一键在两个文件里都是新增 → 报错。
5. 规范化两次 → 输出逐字节相同。
6. 跨文件引用（0002 的 endpoint 引用 0001 的 operation）→ 正确解析。
7. 片段缺必需键 → Schema 校验报错，不是运行到一半才炸。

## 11. 不做

- 不做可视化模型编辑器。
- 不做模型版本迁移器（首版只支持当前格式，格式变化按 D-012 直接改）。
- 不在模型里放业务逻辑、SQL 片段、类名映射。
- 不保留 manifest 索引。

