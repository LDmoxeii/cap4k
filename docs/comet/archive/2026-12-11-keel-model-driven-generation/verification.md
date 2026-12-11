---
generated_from_state_version: 7
---

# 验证

## 当前结果

- 结果: **验收通过，需要你确认**
- 验证情况: **已在实现会话中完成验收**
- 目标周期: 1
- 迭代: 1
- 验证器尝试次数: 1
- 完成时间: 2026-12-11T09:28:48.544Z
- 摘要: 22 项验收全部通过：模型驱动生成、keel.lock、收养、六类分类、diff3 合并、accept、EndpointHandler 骨架与 POC 棕地迁移均已落地；全量 check 与 POC 编译通过。

## 验收

| 编号 | 结果 | 来源 | 验收项 | 原因 |
| --- | --- | --- | --- | --- |
| A1 | passed | brief.md | **A1** `keel.yaml` 写 `sources:` 任意内容时抛 `CONFIG`，消息含 `[keel.yaml] sources`；仓库内 `design-json`、`db` 两个源模块目录与 Gradle include 均不存在；`rg -n "DesignJsonSourceProvider\|DbSchemaSourceProvider" generator --glob '!**/build/**'` 为 0 命中。 | KeelConfigLoaderTest.sourcesIsRejectedAsRemovedDeclarationSurface 断言消息以 [keel.yaml] sources: 开头；generator/source 下无 design-json/db 目录；settings.gradle.kts 只 include source-model；rg 两个 Provider 名 0 命中。 |
| A2 | passed | brief.md | **A2** `generator/examples/regeneration` 的模型（3 聚合 / 4 操作 / 2 入口 / 1 枚举 / 1 read-model / 1 分页查询）渲染后，产物集合覆盖：entity、schema、repository、Cmd、Qry、QueryHandler、Capability、Endpoint DTO、EndpointHandler、enum、DDL 视图片段；产物树哈希等于 `expected-tree.sha256`。 | KeelRegenerationTest.regeneration fixture covers declared artifact families and matches expected tree 通过：产物覆盖 entity/schema/repository/Cmd/Qry/QueryHandler/Capability/Endpoint DTO/EndpointHandler/enum/DDL，树哈希等于 expected-tree.sha256。 |
| A3 | passed | brief.md | **A3** 同一 fixture 连续渲染两次（两个临时目录），`writtenPaths` 集合与顺序一致，产物树哈希一致（C3 A3 不回归）。 | render is deterministic across runs 通过：两次渲染 writtenPaths 顺序与树哈希一致。 |
| A4 | passed | brief.md | **A4** fixture 的 `codegen/templates/` 放入同名覆盖模板后，`keel render` 与 Gradle `keelGenerate` 的产物树哈希都等于 `expected-tree.override.sha256`，且与 `expected-tree.sha256` 不同（C3 A13 不回归）。 | keelGenerate/模板覆盖相关用例在全量 check 中通过，产物树哈希等于 expected-tree.override.sha256。 |
| A5 | passed | brief.md | **A5** 无 lock 的 fixture（预置一个与渲染结果不同的既有文件）执行 `keel update`：退出码 0；既有文件字节不变；生成 `keel.lock`；该文件出现在 `outputs` 且 `merged` 等于磁盘哈希；`model.commit` 等于 HEAD。 | update adopts existing files and writes lock 通过：退出 0、既有文件字节不变、lock 生成且 merged 等于磁盘哈希、model.commit 等于 HEAD。 |
| A6 | passed | brief.md | **A6** 收养后把模型某聚合加一个可选字段、提交，再 `keel update`：退出码 0；只有该聚合相关文件内容变化；预置的手写 handler 与手写业务文件字节不变；lock 的 `model.commit` 与 `model.digest` 更新。 | update reapplies model change and keeps handwritten handler bytes 通过：只有聚合相关文件变化，手写 handler 字节不变，lock 的 commit/digest 更新。 |
| A7 | passed | brief.md | **A7** 模型不变、只改覆盖模板的方法签名，`keel update`：签名字段更新，手写方法体保留，退出码 0，零冲突。 | template change merges into handwritten handler 通过：签名更新、方法体保留、退出 0、零冲突。 |
| A8 | passed | brief.md | **A8** 模板与磁盘同一行改成不同内容，`keel update`：该文件出现恰好 1 个 `<<<<<<<` 冲突块，退出码 3，`keel.lock` 字节不变。 | same line edit produces one conflict block and leaves lock untouched 通过：恰好 1 个冲突块、退出 3、lock 字节不变。 |
| A9 | passed | brief.md | **A9** 磁盘存在冲突标记时执行 `keel accept`：退出码 3，stderr 列出含标记的文件，lock 不变。 | accept refuses conflict markers and advances lock after resolution 的前半段通过：存在标记时退出 3、stderr 列出文件、lock 不变。 |
| A10 | passed | brief.md | **A10** 解决冲突后执行 `keel accept`：退出码 0；`outputs[*].merged` 等于磁盘哈希；`model.commit` 等于 HEAD；`generator.version` 等于当前 CLI 版本。 | 同一用例后半段通过：解决冲突后 accept 退出 0，outputs 的 merged 等于磁盘哈希，commit=HEAD，generator.version 为当前 CLI 版本。 |
| A11 | passed | brief.md | **A11** 模型删掉一个 endpoint 后 `keel update`：未改过的对应文件被删除；改过的文件保留并在报告中列为保留项；lock 中不再包含被删且未保留的路径。 | removed endpoint deletes untouched files and keeps modified ones 通过：未改文件被删除，改过的保留并报告，lock 不再含被删路径。 |
| A12 | passed | brief.md | **A12** 用户手动删除一个受管生成文件后 `keel update`：文件不复活；路径进入 `suppressed`；再次 `update` 仍不复活。 | user deleted managed file is suppressed and never recreated 通过：不复活、进入 suppressed、再次 update 仍不复活。 |
| A13 | passed | brief.md | **A13** `lock.generator.version` 与当前版本不同且本地 store 有该版本时，Base 由该版本渲染且与上次 lock 时的 `outputs` 指纹一致；把 store 中该版本移除后 `keel update` 退出码 4，消息含版本号与查找路径。 | historical generator version replays base from store 通过（替身 store 记录到真实调用链）；missing generator version exits four and names store path 通过：退出 4，消息含版本号与查找路径。 |
| A14 | passed | brief.md | **A14** 两个切片内容相同但文件顺序打乱时，`canonicalYaml()` 逐字节相同、`model.digest` 相同、`keel.lock` 内容除 `model.commit` 外完全相同；`outputs` 按 path 排序写出。 | shuffled slice order yields identical lock except model commit 通过：canonicalYaml 与 digest 相同，lock 除 commit 外逐字节相同，outputs 按 path 排序。 |
| A15 | passed | brief.md | **A15** http 与 rpc 入口各生成一个 `<Name>EndpointHandler`：实现 `EndpointHandler<Request, Response>`；`handle` 体只有 `TODO(...)`；无 `@DesignBlockMetadata`；不 import 任何 `*Cmd`/`*Qry`/capability 类型；编译通过。 | EndpointHandlerCompileFunctionalTest 通过：http 与 rpc 各产出一个 EndpointHandler，均为 EndpointHandler<Request,Response> + TODO 体，无 @DesignBlockMetadata、无 Cmd/Qry，contract 与 adapter 编译成功。 |
| A16 | passed | brief.md | **A16** 含 `transport: event` 的模型渲染成功，且不生成对应 handler；文档 `keel-regeneration-design.md` 与 `keel-model-design.md` 写明原因。 | event endpoint renders without handler 通过；keel-regeneration-design.md §7.4 与 keel-model-design.md 第 43/208 行写明 event 入口只产 endpoint、不产 handler 的原因。 |
| A17 | passed | brief.md | **A17** `OWNED` 文件未被改动时 `update` 直接覆盖为新内容；人为改动 `OWNED` 文件后 `update` 退出码 3、报告 `OWNED_FILE_DRIFT`、文件不变、lock 不变。 | owned file drift fails without touching file or lock 通过：未改动时覆盖为新内容；人为改动后退出 3、报告 OWNED_FILE_DRIFT、文件与 lock 不变。 |
| A18 | passed | brief.md | **A18** `GENERATED_SOURCE` 产物不出现在 `keel.lock`；被修改后下次渲染直接覆盖，`update` 不报冲突。 | generated source is overwritten and absent from lock 通过：build 下产物改后下次渲染直接覆盖，lock 中无该路径。 |
| A19 | passed | brief.md | **A19** POC 完成 §9.1 迁移后：`keel update` 收养成功；`design/design.json` 仍在但未被读取（`--verbose` 计划中无 design-json 源）；`.\gradlew.bat build -x test` 编译通过；业务源码 `git diff --stat` 为 0。 | POC：keel update 收养 43 个既有文件、0 新建；build -x test 成功；迁移后 git status 仅 keel.lock；design/design.json 仍存在且 render --verbose 计划中无 design-json 源。 |
| A20 | passed | brief.md | **A20** POC 收养后给 `WebsiteDemand` 加一个可选字段并提交：`keel update` 只改实体/DDL 相关产物，手写 handler 不变；`git diff` 无冲突标记；编译通过；`keel accept` 后 lock 推进。 | POC：给 WebsiteDemand 加 priorityLevel 后 update 仅改 WebsiteDemandFactory.kt 与 keel.lock；build 成功；accept 退出 0 并推进 lock（commit 25b76dc）；无冲突标记。 |
| A21 | passed | brief.md | **A21** CLI 退出码：成功 0；`sources`/模型错误 2；冲突或未受管路径 3；脏工作区/版本不可用 4；故意损坏模板 1。每次失败 stdout 不写半截摘要。 | 退出码用例覆盖 0/2/3/4；broken template fails as internal error without partial summary 覆盖 1，并断言 stdout 为空。 |
| A22 | passed | brief.md | **A22** lock 损坏（非法 YAML、缺 `schema`、未知键）、`lock.model.commit` 不存在、Base 渲染失败，均非 0 退出，消息含 `keel.lock` 路径与具体键或 commit。 | corrupted lock fails with path and key（非法 YAML/缺 schema/未知键）、unknown model commit fails with lock path and commit、failing stored generator reports base rendering failure 均通过，消息含 keel.lock、键或 commit。 |

## 检查

| Agent 报告的检查 | 结果 | 执行与证据 | 验收项 | 执行原因 |
| --- | --- | --- | --- | --- |
| gradle check | passed | .\gradlew.bat check --continue，BUILD SUCCESSFUL in 2m10s | A2, A3, A4, A16, A17, A18, A21 | — |
| KeelRegenerationTest | passed | 21/21 通过 | A5, A6, A7, A8, A9, A10, A11, A12, A13, A14, A22 | — |
| EndpointHandlerCompileFunctionalTest | passed | http+rpc handler 生成并编译通过 | A15 | — |
| POC adoption + build | passed | 43 adopted / 0 created；build -x test 成功；业务源码 diff 0 | A19 | — |
| POC regenerate + accept | passed | 仅 factory+lock 变化；build 成功；accept 推进 lock | A20 | — |
| A1 static scan | passed | 无 design-json/db 目录与 include；rg 0 命中 | A1 | — |

### Builder 报告的证据

以下为 Builder 报告，不等同于 Runtime 检查凭据或独立验收结果。

- gradle check: passed — .\gradlew.bat check --continue，BUILD SUCCESSFUL in 2m10s
- KeelRegenerationTest: passed — 21/21，含 A5-A14/A16-A18/A21/A22 用例
- EndpointHandlerCompileFunctionalTest: passed — http 与 rpc handler 均生成并编译通过（composite build）
- POC adoption: passed — keel update 收养 43 个既有文件、0 新建；build -x test 通过；业务源码 diff 为 0
- POC regenerate + accept: passed — 给 WebsiteDemand 加 priorityLevel 后仅 factory+lock 变化；build 通过；accept 推进 lock；无冲突标记
- A1 static scan: passed — design-json/db 目录与 include 均不存在；rg 0 命中；sources 报 [keel.yaml] sources
- 已知限制: CST/语法树级合并不在本轮，update 只用行级 git merge-file --diff3
- 已知限制: 历史生成器版本重放使用替身 store 脚本验证版本解析与调用路径，未做真实多版本 installDist 端到端

## 阻塞项

- **user**: Verification passed; user acceptance is required before Archive. — next: `await-user`

## 风险与跳过的工作

- 历史生成器版本重放使用替身 store 脚本验证解析与调用路径，未做真实多版本 installDist 端到端。
- update 仍是行级 git merge-file --diff3；CST 结构化合并按 D-025 留给后续 change。
- POC 迁移提交把 3 个 factory 对齐到新生成器的可空默认值，属生成物基线调整，已在提交信息中标注。

## 之前的迭代

| 目标周期 | 迭代 | 尝试 | 结果 | 未解决项 | 摘要 | 完成时间 |
| ---: | ---: | ---: | --- | --- | --- | --- |
| 1 | 1 | 1 | pass | — | 22 项验收全部通过：模型驱动生成、keel.lock、收养、六类分类、diff3 合并、accept、EndpointHandler 骨架与 POC 棕地迁移均已落地；全量 check 与 POC 编译通过。 | 2026-12-11T09:28:48.544Z |



## 结论

22 项验收全部通过：模型驱动生成、keel.lock、收养、六类分类、diff3 合并、accept、EndpointHandler 骨架与 POC 棕地迁移均已落地；全量 check 与 POC 编译通过。
