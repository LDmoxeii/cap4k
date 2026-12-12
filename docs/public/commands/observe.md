# `keel observe`

`keel observe` 用 tree-sitter 观察受管 Kotlin 源码的节点与有向关系。它不要求输入可以编译，因此可以在文件含冲突标记时继续产出结构快照。

## 用法

```text
keel observe --project <dir> --out <file> [--plugin <jar>]... [--verbose]
```

输出文件包含：

```json
{
  "complete": true,
  "nodes": [{ "id": "...", "kind": "...", "sourceFile": "...", "sourceLine": 1 }],
  "relationships": [{ "from": "...", "to": "...", "kind": "...", "sourceFile": "...", "sourceLine": 1 }]
}
```

冲突标记会将 `complete` 设为 `false`，但不会阻止输出。

## 退出码

| 码 | 含义 |
|---:|---|
| `0` | 观测文件写入成功；即使 `complete` 为 `false` 也返回此码 |
| `1` | 内部错误 |
| `2` | 配置、模型或锁文件错误 |
| `3` | 不适用；冲突标记由 `complete: false` 表达 |
| `4` | 前置条件不满足 |
| `5` | 不适用 |
