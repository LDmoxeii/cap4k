# 结构核验合同

## 目标

把「代码是否仍与模型一致」变成可执行的核验，而不是靠源码注解声明。`verify` 比对声明面，`observe` 观测结构；两者共用同一批输入目录，但使用不同解析器。

## 解析器分工

- `verify` 使用编译器 IR：判断字段类型、引用目标、可空性是否与模型一致，需要类型信息。
- `observe` 使用 tree-sitter：必须在可能无法编译的输入上工作，例如带冲突标记的文件。
- 两者不共享解析实现，只共享输入目录配置与输出锚点。

## 核验范围

- 只扫描模型管理的产物目录（D-054）：`keel.lock.outputs` 所在目录与模型声明的模块路径。
- 同目录下的纯手写 helper 会被判为「代码有、模型无」，这是预期行为。
- 不提供 `--allow-drift` 或等价开关（D-055）。

## 命令

```text
keel verify --project <dir> [--verbose]
keel observe --project <dir> --out <file> [--verbose]
```

## 行为要求

- **R1** 模型与代码一致时 `verify` 退出 0，输出空漂移清单。
- **R2** 漂移项包含路径、行号、类别（类型不符 / 多出元素 / 缺失元素 / 签名不符）、期望值与实际值。
- **R3** 检测到未解决冲突标记时，`verify` 报告冲突标记并正常结束，不把整仓判为漂移。
- **R4** `observe` 输出节点与有向关系，每条关系带源文件与行号；输入含冲突标记时仍输出，并以 `complete: false` 标记不完整。
- **R5** `@DesignBlockMetadata`、`@AggregateElementMetadata` 的注解类型与读写路径删除，生成器不再写注解。
- **R6** 核验过程不得修改工作区文件。
- **R7** agent 快照的 `analysis` section 升到 `schemaVersion: 3`，只保留 `graph` 与 `drift` 两个分区；`designProjection` 与 `aggregateStructure` 删除。`drift` 分区直接复用 `verify` 的漂移清单，不另行采集。
- **R8** Application 操作的输入、输出值字段可以用 `type: "id<AggregateName>"` 引用模型中指定聚合已生成的 Strong ID。生成器复用聚合现有的类型身份和包名规则，按 `required` 生成可空性，不另生成 ID 类型，不按字段名猜测。找不到目标或目标不生成 Strong ID 时，模型错误包含文件及字段键路径。本轮只支持直接字段，不扩展容器元素、Endpoint、Event 或物理列类型；普通 `uuid` 继续生成 `String`。IR 必须按解析后的类型身份识别不同目标的 ID 漂移。

## 输出格式

`verify` 向 stdout 输出单个 JSON 对象：

```json
{
  "drift": [
    {
      "path": "domain/src/main/kotlin/.../WebsiteDemand.kt",
      "line": 41,
      "kind": "type-mismatch",
      "expected": "Int?",
      "actual": "Long?"
    }
  ]
}
```

`kind` 取值固定为 `type-mismatch`、`extra-element`、`missing-element`、`signature-mismatch`。

`observe` 把快照写到 `--out` 指定的文件：

```json
{
  "complete": true,
  "nodes": [{ "id": "...", "kind": "...", "sourceFile": "...", "sourceLine": 1 }],
  "relationships": [{ "from": "...", "to": "...", "kind": "...", "sourceFile": "...", "sourceLine": 1 }]
}
```

## 退出码

| 码 | 含义 |
|---|---|
| 0 | 一致，或观测成功 |
| 2 | 配置或模型错误 |
| 3 | 存在未解决的冲突标记 |
| 4 | 前置条件不满足（缺 `keel.lock`、生成器版本不可用） |
| 5 | 存在漂移 |
| 1 | 内部错误 |
