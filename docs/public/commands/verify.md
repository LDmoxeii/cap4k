# `keel verify`

`keel verify` 使用当前模型、`keel.yaml` 与 `keel.lock` 核对受管生成物。它通过目标工程的 Gradle Wrapper 在临时副本中提取 Kotlin 编译器 IR，不写回原工作区的源码、生成文件或锁文件。

## 用法

```text
keel verify --project <dir> [--plugin <jar>]... [--verbose]
```

输出是一个 JSON 对象：

```json
{"drift":[]}
```

存在漂移时，`drift` 中的每一项包含 `path`、`line`、`kind`、`expected` 和 `actual`。`kind` 固定为 `type-mismatch`、`extra-element`、`missing-element` 或 `signature-mismatch`。工作区含未解决冲突标记时，命令单独输出 `conflicts`，不把整仓误报成漂移。

如需在 Agent 快照中复用结果，将 stdout 保存为 JSON，再运行 `./gradlew keelAgentSnapshot --verification-report <file>`。快照读取这份报告，不自行重跑核验；报告是否仍匹配当前输入未获证明时，`freshness` 为 `unknown`。

## 退出码

| 码 | 含义 |
|---:|---|
| `0` | 模型与受管生成物一致 |
| `1` | 内部错误 |
| `2` | 配置、模型或锁文件错误 |
| `3` | 存在未解决的冲突标记 |
| `4` | 前置条件不满足，通常是缺少发行版版本或锁文件 |
| `5` | 存在漂移 |
