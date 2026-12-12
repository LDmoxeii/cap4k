# `keel evidence`

`keel evidence` 从模型与 `keel.lock` 生成可供审查和自动化读取的证据包。默认写入 `build/keel/evidence/`；使用 `--stdout` 时只打印 JSON，不会创建输出文件，也不会把证据加入 `keel.lock.outputs`。

## 用法

```text
keel evidence --project <dir> --layer l0|l1 [--stdout]
keel evidence --project <dir> --layer l2 --element <id> [--plugin <jar>] [--stdout]
```

- `l0`：模型摘要、`modelDigest`、`lockCommit` 与四类元素计数，最大 8 KiB。
- `l1`：聚合、操作、入口、事件的域索引，每条记录包含 `id`、`type`、`name`、`path`、`context`、`line`，最大 64 KiB。
- `l2`：指定元素的字段、引用、生成物路径与核验状态，最大 8 KiB。路径来自当前生成计划中归属于该元素、且出现在 `keel.lock.outputs` 的产物；如生成计划依赖扩展，请传入与 `keel update` 相同的 `--plugin <jar>`。

`id` 是模型里的键路径。例如 `operations.SubmitOrder` 与 `endpoints.SubmitOrder` 是两个不同元素，查询 `l2` 时直接使用 `l1` 返回的完整 ID。超过体积上限的列表按固定顺序裁剪，并标明 `truncated` 和 `omitted`。

证据条目来自当前模型源文件和锁定输出；证据包不是业务真相，也不会反向成为生成输入。

## 退出码

| 码 | 含义 |
|---:|---|
| `0` | 证据生成成功 |
| `1` | 内部错误 |
| `2` | 配置、模型或锁文件错误 |
| `3` | 不适用 |
| `4` | 当前启动位置不是发行版 |
| `5` | 不适用 |
