# keel.lock 设计

> 状态：C4 已实现，2026-12-11。
> 本文只定义 `keel.lock` 的契约；再生成流程见 [keel-regeneration-design.md](./keel-regeneration-design.md)，产品定位见 [keel-product-family-positioning.md](./keel-product-family-positioning.md)。

`keel.lock` 回答一个问题：**这份代码对齐的是哪一份模型、哪一个生成器和哪一批产物字节。**

它只存输入与指纹，不存内容，因此可以提交入库、可以跨机器比较、可以在任意一台机器上重放 Base。

## 1. 位置与格式

- 路径：`<projectDir>/<keel.yaml: regeneration.lockFile>`，默认 `keel.lock`；提交入库。
- 格式：YAML 1.2，`schema: keel.lock/v1`。
- 未知键、缺 `schema`、非法 YAML 一律 `CONFIG` 失败（退出码 2），消息包含 lock 路径与具体键。
- `outputs` 与 `suppressed` 都按 path 排序写出，避免无意义 diff。

```yaml
schema: keel.lock/v1
generator:
  coordinate: io.github.ldmoxeii:keel-generator
  version: 0.6.0-dev
config:
  file: keel.yaml
  digest: "sha256:..."
model:
  commit: "<40 位 commit>"
  digest: "sha256:..."
outputs:
  - path: adapter/src/main/kotlin/.../SubmitWebsiteDemandEndpointHandler.kt
    merged: "sha256:..."
suppressed:
  - adapter/src/main/kotlin/.../RemovedEndpointHandler.kt
```

## 2. 字段

| 字段 | 含义 | 写入时机 |
|---|---|---|
| `generator.coordinate` / `generator.version` | 产生上次对齐的生成器身份；Base 必须由该版本重渲染 | 收养、update 成功、accept |
| `config.file` / `config.digest` | `keel.yaml` 路径与**原始字节** sha256。规范化配置含绝对路径，跨机器必漂移 | 同上 |
| `model.commit` | 上次对齐时的模型 commit；Base 从 `git archive` 该 commit 重建 | 同上 |
| `model.digest` | 装配后 `canonicalYaml()` 的 sha256；与切片如何拆分无关 | 同上 |
| `outputs[].path` / `outputs[].merged` | 受管产物路径与**上次落盘的最终内容** sha256，是"用户动过没有"的判据 | 收养、update 成功、accept |
| `suppressed[]` | 用户主动删除、且不再重建的路径 | update 检测到缺失时 |

## 3. 什么进 lock，什么不进

- 只记 `CHECKED_IN_SOURCE` 产物（`src/main` 下的契约、命令、查询、能力、handler、实体行为等）。
- `GENERATED_SOURCE` / `GENERATED_RESOURCE` / `OUTPUT_ARTIFACT` 落在 `build/` 下，永远整文件覆盖，**不进 lock、不参与合并**。
- 不记模型切片清单：切片怎么拆、叫什么名字，都不影响 digest 与 lock。

## 4. 生命周期

```text
无 lock ──update──► 收养：保留已存在文件，按磁盘现状写 outputs，commit=HEAD
                        │
                        ▼
                  正常 update：Base(旧 commit+旧生成器) / Theirs(当前) / Ours(磁盘)
                        │
              ┌─────────┴──────────┐
              ▼                    ▼
        零冲突：推进 lock      有冲突：保留 git 标记，lock 不动，退出码 3
                                   │
                                   ▼
                         人解决冲突后 keel accept 推进 lock
```

- **收养**：磁盘上已存在的文件原样保留；只写缺失文件；`outputs[*].merged` 取磁盘当前字节。收养按定义零冲突，因此直接写 lock。
- **update 成功**：`generator` / `config.digest` / `model.*` 全部更新为本次值，`outputs` 取写出后磁盘哈希，`suppressed` 累积。
- **accept**：扫描 lock 覆盖路径 + 本次 plan 路径，存在 `<<<<<<<` / `=======` / `>>>>>>>` 任一标记即退出 3；零冲突时以磁盘现状推进 lock。它表达"我确认这份代码就是新的对齐点"。

## 5. 退出码

| 码 | 含义 |
|---|---|
| `0` | 成功（含 `no model change`） |
| `1` | 内部错误（模板损坏等），stdout 不写半截摘要 |
| `2` | `keel.yaml` / 模型 / lock 错误 |
| `3` | 冲突、`OWNED_FILE_DRIFT`、`UNMANAGED_PATH_OCCUPIED` |
| `4` | 前置条件不满足：脏工作区、模型 commit 缺失、生成器版本不可用或 Base 渲染失败 |

## 6. 不变量

- lock 只在"零冲突且已落盘"时推进；冲突时字节不变。
- `lock.model.commit` 必须存在于当前仓库；不存在即退出 4，不做降级。
- 同一模型、同一生成器版本、同样切片内容（顺序无关）应写出除 `model.commit` 外逐字节相同的 lock。
