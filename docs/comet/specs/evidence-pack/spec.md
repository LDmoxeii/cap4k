# 证据包合同

## 目标

给 AI 一个只读少量文件就能掌握系统结构与状态的证据面，替代读全仓。事实优先，图只是表现层（D-056）。

## 分层

| 层 | 内容 | 形态 | 上限 |
|---|---|---|---|
| L0 清单 | 项目、context、聚合 / 操作 / 入口数量、模型摘要、lock commit | 快照 | 8KB |
| L1 域索引 | 每个元素一行：类型、名称、落点路径、所属 context、行号 | 快照 | 64KB |
| L2 元素详情 | 单元素的字段、引用、生成物路径、核验状态 | 查询 | 8KB / 元素 |

L3 状态证据（漂移条目、冲突标记、最近核验结论）不在本轮范围；等 `verify` 的输出在真实项目上稳定后再定其字段。

## 元素标识

- L2 的 `--element <id>` 与 L1 的 `id` 使用模型里的 canonical 元素标识，不另建标识体系。
- 同一 id 在模型、`keel.lock`、证据包与图视图之间必须一致；出现映射表即视为违约。

## 命令

```text
keel evidence --project <dir> --layer l0|l1 [--stdout]
keel evidence --project <dir> --layer l2 --element <id> [--stdout]
```

默认写入 `build/keel/evidence/`，文件名为 `<layer>.json`；带 `--stdout` 时打印到标准输出且不写文件。

## 行为要求

- **R1** L1 按元素一行，覆盖全部聚合、操作、入口、事件。
- **R2** 输出为 JSON，字段顺序稳定；同一输入重复执行逐字节相同。
- **R3** 每条输出带 `modelDigest` 与 `lockCommit` 锚点。
- **R4** 超过上限时按固定优先级截断，写出 `truncated: true` 与省略数量，不静默丢弃。
- **R5** 不内联源码正文。
- **R6** 图视图从同一份事实派生，不另行采集。
- **R7** 证据产物是派生物：不写入 `keel.lock.outputs`，`build/keel/evidence/**` 不进 git。

## 失败语义

- 缺少 `keel.lock`：退出 2，提示先执行 `keel update`。
- 指定元素不存在：退出 2，消息含元素 ID。
