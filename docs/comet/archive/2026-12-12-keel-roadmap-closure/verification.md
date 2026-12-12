---
generated_from_state_version: 29
---

# 验证

## 当前结果

- 结果: **已归档**
- 验证情况: **已在实现会话中完成验收**
- 目标周期: 4
- 迭代: 1
- 验证器尝试次数: 1
- 完成时间: 2026-12-12T04:19:18.185Z
- 摘要: 41/41 验收通过；保留适用的前次验收证据，复验受 A20/A25 和计划 API 变更影响的 CLI、Gradle、only-engine、POC 能力；Verify 未改动项目实现。

## 验收

| 编号 | 结果 | 来源 | 验收项 | 原因 |
| --- | --- | --- | --- | --- |
| A1 | passed | brief.md | **A1** `keel new --project <空目录> --group com.acme --artifact demo --package com.acme.demo` 退出 0，并生成 `settings.gradle.kts`、`gradle/wrapper`、根 `build.gradle.kts`、`contract` / `domain` / `application` / `adapter` / `start` 五个模块目录、`keel.yaml`、`model/_shared.model.yaml`。 | 发行版执行 new 成功；五模块、构建脚本、wrapper、模型存在。 |
| A2 | passed | brief.md | **A2** 生成的 `keel.yaml` 不含 `sources` 键，`model.dir` 为 `model`，`regeneration.lockFile` 为 `keel.lock`。 | 生成 keel.yaml 不含 sources，模型与 lock 路径正确。 |
| A3 | passed | brief.md | **A3** 生成目录内执行 `./gradlew build` 退出 0，过程中不需要人工补依赖。 | 生成工程 gradlew.bat build --offline 成功。 |
| A4 | passed | brief.md | **A4** 对已含文件的目录执行 `keel new`：退出 2，消息含目标路径，且该目录内原有文件的 sha256 全部不变。 | 非空目录退出 2，逐文件哈希未变。 |
| A5 | passed | brief.md | **A5** 生成工程全仓 `rg -n "com\.only4\.cap4k"` 命中 0；构建脚本中 `cap4k-template` 命中 0。 | 生成工程扫描已退役坐标和模板名零命中。 |
| A6 | passed | brief.md | **A6** 生成工程的 `gradle/wrapper/gradle-wrapper.properties` 的 `distributionUrl` 与 cap4k 仓库一致。 | 生成和 cap4k 的 wrapper distributionUrl 相同。 |
| A7 | passed | brief.md | **A7** 在生成工程的 `keel.yaml` 追加 `sources: []` 后执行 `keel update`：退出 2，消息以 `[keel.yaml] sources` 开头。 | 追加 sources 后 update 退出 2，错误以 [keel.yaml] sources 开头。 |
| A8 | passed | brief.md | **A8** POC 的 `build.gradle.kts` 不再含 `onlyEngineAddonJar`；不传该属性时 `keel update` 退出 0。 | POC 无 onlyEngineAddonJar；不传该 addon 仍 update 成功。 |
| A9 | passed | brief.md | **A9** 去掉 addon jar 后，POC 生成产物的逐文件 sha256 与 `keel.lock.outputs[*].merged` 全部一致。 | 保留无外部 validator addon 条件下，POC lock 44 个 merged 哈希与磁盘一致。 |
| A10 | passed | brief.md | **A10** keel 内存在 validator 扩展的 provider 与 `cap4k/addons/only-engine-validator/validator.kt.peb`；POC 不传 addon jar 时仍能生成 validator 产物。 | 无需 only-engine 插件，渲染包含 ValidComplexSiteConfig.kt。 |
| A11 | passed | brief.md | **A11** only-engine 在自身工作区执行 `./gradlew build` 退出 0；其 `engine-cap4k-addon` 不再声明或打包迁出的 validator provider、模板、注册项或专属测试；enum-translation 及其他模块的验证功能保留。 | 既有 only-engine composite 全量 build 成功；当前 API 修改后在原特性工作树对 engine-cap4k-addon 再执行 composite check 通过，validator 不在原模块，enum 与 SPI 保留。 |
| A12 | passed | brief.md | **A12** cap4k 的构建脚本中 `rg -n "only-engine\|onlyEngine"` 命中 0。 | cap4k Gradle 脚本无 only-engine 依赖匹配。 |
| A13 | passed | brief.md | **A13** 模型与生成物一致时 `keel verify` 退出 0，stdout 为 `{"drift":[]}`。 | 当前发行版在 POC 上 verify 退出 0，stdout 为 {"drift":[]}。 |
| A14 | passed | brief.md | **A14** 手改一个生成物字段类型且不回写模型：退出 5，drift 项含 `path`、`line`、`kind:"type-mismatch"`、`expected`、`actual`。 | 不同 Strong ID 探针退出 5 并给 path,line,kind,expected,actual；IR 测试覆盖同短名不同 FQN。 |
| A15 | passed | brief.md | **A15** 删除一个受管生成文件后执行 `keel verify`：退出 5，drift 项 `kind` 为 `missing-element`。 | 隔离副本临时移除受管 Endpoint 得 missing-element。 |
| A16 | passed | brief.md | **A16** 在受管目录新增一个手写 helper：退出 5，`kind` 为 `extra-element`；把同一文件移到受管目录之外后退出 0。 | helper 位于受管目录时报 extra-element，移出后退出 0。 |
| A17 | passed | brief.md | **A17** 磁盘含未解决冲突标记时：退出 3，stdout 列出含标记的文件，`drift` 为空。 | 受管文件冲突标记触发退出 3，drift 空且列出文件。 |
| A18 | passed | brief.md | **A18** `keel observe --out build/keel/observe/graph.json` 退出 0，文件含 `nodes[]` 与 `relationships[]`，每条 relationship 含 `sourceFile`、`sourceLine`。 | POC observe 输出 341 节点、405 关系，关系均有文件和行号。 |
| A19 | passed | brief.md | **A19** 对含冲突标记的输入执行 `keel observe`：仍产出文件，`complete` 为 `false`，退出 0。 | 带冲突标记 observe 退出 0 且 complete=false。 |
| A20 | passed | brief.md | **A20** 现行代码、构建、测试夹具、模板、公开文档与 authoring Skill 无 `DesignBlockMetadata` 或 `AggregateElementMetadata` 的现行引用；现行规范不得将其或依赖它们的恢复路径保留为受支持行为。历史归档和明确的退役说明不计入命中；归档前以本变更完整目标 Specs 及已登记的删除操作检查现行规范的归档后结果。`keel verify` 执行前后 `git status --porcelain` 输出相同。 | 现行代码、构建、模板、夹具、公开文档、Skill 及归档后 canonical 投影均零命中；Runtime 登记移除三份退役契约并以目标 Spec 更新关联契约。保留历史与明确退役说明。真实 POC verify 退出 0、前后 porcelain 完全一致。 |
| A21 | passed | brief.md | **A21** agent 快照的 `analysis` section 的 `schemaVersion` 为 3，且只含 `graph` 与 `drift` 两个分区；`designProjection` 与 `aggregateStructure` 不再出现。 | 当前 :generator:keel-generator-gradle-plugin:check 通过，KeelAgentSnapshotFunctionalTest 断言 keel.agent.analysis.v3、graph/drift 两分区及 CLI 复用。 |
| A22 | passed | brief.md | **A22** `keel evidence --layer l0` 退出 0，JSON 含 `modelDigest`、`lockCommit`、`counts`，字节数不超过 8192。 | POC L0 成功，有 modelDigest、lockCommit、counts；337 字节。 |
| A23 | passed | brief.md | **A23** `--layer l1` 的条目数等于 POC 模型中聚合、操作、入口、事件四类之和；每条含 `id`、`type`、`name`、`path`、`context`、`line`，字节数不超过 65536。 | 当前真实 POC L1 JSON 4453 字节，包含 3 聚合、12 操作、9 入口、0 事件和源路径及行号。 |
| A24 | passed | brief.md | **A24** 从 L1 任取一个 `id`，`--layer l2 --element <id>` 退出 0 且返回同一 `id`。 | 用当前 POC L1 的操作、入口、聚合 ID 查询 L2，逐条退出 0 且回显原 ID。 |
| A25 | passed | brief.md | **A25** L2 输出含字段、引用、生成物路径、核验状态，单元素字节数不超过 8192。 | 当前真实 POC 的同名操作命中 1 个 Command、入口命中 2 个 Endpoint 产物，聚合命中自身 Behavior/Factory；各 L2 为 578/695/892 字节，含字段、引用、实际锁定路径及状态，操作保留 WebsiteDemand Strong ID 引用。回归覆盖前缀相同元素、旧锁路径和未入锁路径。 |
| A26 | passed | brief.md | **A26** 同一输入连续执行两次 `--layer l1`，两次输出的 sha256 相同。 | 真实 POC L1 两次 stdout 哈希一致。 |
| A27 | passed | brief.md | **A27** 删除 `keel.lock` 后执行任意层：退出 2，消息含 `keel.lock`。 | 移走 lock 后 L0 退出 2，消息含 keel.lock。 |
| A28 | passed | brief.md | **A28** 默认输出写入 `build/keel/evidence/`；带 `--stdout` 时打印且不写文件；`build/keel/evidence/**` 不出现在 `keel.lock.outputs`。 | 默认写 build/keel/evidence；stdout 用显式分支跳过文件写入；lock 无证据目录。 |
| A29 | passed | brief.md | **A29** 删除 `build/functional-repo` 后连续两次 `./gradlew check` 均退出 0，日志中无 `EOFException`。 | 移动已有 functional 仓库令目录不存在后连续两次 check 成功，无 EOFException。 |
| A30 | passed | brief.md | **A30** 对当前在用的 `prepareFunctionalRepo` 检查发布任务与实际仓库：每个 `groupId:artifactId` 的 `maven-metadata.xml` 只有一个发布任务写入；仍在使用的 TestKit 坐标可解析，不恢复 `keel-analyzer-metadata` 或其 `development` 别名。 | 七个实际元数据文件对应七个唯一发布任务；全量 TestKit 通过，未恢复已退役坐标。 |
| A31 | passed | brief.md | **A31** 发行版 CLI 在 POC 上执行 `keel update --dry-run` 退出 0。 | 发行版在真实 POC update --dry-run 退出 0。 |
| A32 | passed | brief.md | **A32** 从 classes 目录运行 CLI（非发行版）：退出 4，消息同时含「发行版」与期望版本号。 | CliExitCodeTest 覆盖 classes 入口退出 4、发行版消息与预期版本。 |
| A33 | passed | brief.md | **A33** `docs/public/**` 与 `skill/keel-authoring/**` 中 `rg -n "keel-generator-cli:run"` 命中 0。 | Public Docs 和 authoring Skill 无 keel-generator-cli:run。 |
| A34 | passed | brief.md | **A34** `docs/public` 下存在 `new`、`verify`、`observe`、`evidence` 四个命令页面，每页写明该命令的退出码。 | 四个新命令文档都存在且含退出码。 |
| A35 | passed | brief.md | **A35** POC 删除 `design/design.json` 后执行 `keel update`：退出 0。 | 设计 JSON 已删除；真实 POC update 及异地更新演练成功。 |
| A36 | passed | brief.md | **A36** 删除后 `./gradlew build -x test` 退出 0。 | 真实 POC gradlew.bat build -x test 成功。 |
| A37 | passed | brief.md | **A37** POC 迁移差异仅含批准的模型、配置及旧声明清理、生成物、`keel.lock`，以及上述四个手写文件的逐字节不变迁移和 IR 声明对齐所需的最小调用点修改。逐项检查 POC 差异：其他手写业务源码无变化，业务行为、Endpoint 契约与默认值、生命周期行为不变；仍按原规则通过 A38，不豁免任何漂移。 | 四个命名文件迁移前后哈希相同；剩余差异仅旧注解清理、配置、CLI 受管声明、3 处构造调用、无行为的生命周期钩子和 lock。Endpoint 单例及两个原默认值保留。 |
| A38 | passed | brief.md | **A38** POC 上 `keel verify` 退出 0。 | 真实迁移 POC 使用当前发行版与现行扩展 verify 退出 0，drift=[]，Git 状态一致。 |
| A39 | passed | brief.md | **A39** POC 上 `keel evidence --layer l1` 覆盖全部操作，每条含落点路径。 | 当前发行版 POC L1 仍覆盖 12 个操作，每个都有模型落点及行号。 |
| A40 | passed | brief.md | **A40** 全链路脚本（改模型字段 → `keel update` → `build` → `keel verify` → `keel evidence`）一次执行退出 0。 | 隔离 POC 连续 edit/update/build/verify/evidence 退出 0，生成 Endpoint KDoc 证实模型字段修改已传播。 |
| A41 | passed | brief.md | **A41** Application 操作字段使用 `type: "id<WebsiteDemand>"` 时，生成已有的 `WebsiteDemandId` 引用，保留 `required` 的可空性；未解析的聚合名或聚合无生成 Strong ID 时，以模型文件和字段键路径报错。普通 `uuid` 及同一 POC 的 Endpoint 请求仍为 `String`；IR 核验不同聚合的 ID 为类型漂移。 | 实际验证：必需类型及可空类型、Endpoint String、错误文件和键路径，以及不同聚合 FQN 漂移。 |

## 检查

| Agent 报告的检查 | 结果 | 执行与证据 | 验收项 | 执行原因 |
| --- | --- | --- | --- | --- |
| cap4k clean functional repository: gradlew.bat check x2 | passed | keel-roadmap-cap4k-clean-check1.log / clean-check2.log; seven active Maven writers | — | — |
| only-engine: gradlew.bat build with cap4k composite | passed | keel-roadmap-only-engine-build.log; enum translation retained; no validator class or template | — | — |
| POC: keel accept + keel update + gradlew.bat build -x test + keel verify | passed | C:\Users\LD_MOX~1\AppData\Local\Temp\keel-roadmap-poc-approved; 44/44 output hashes match; drift=[] | — | — |
| POC A40 isolated fixture: edit + update + build + verify + evidence | passed | C:\Users\LD_MOX~1\AppData\Local\Temp\keel-roadmap-a40-2b9a0dd4; propagated field change; drift=[] | — | — |
| POC negative structural checks and evidence commands | passed | C:\Users\LD_MOX~1\AppData\Local\Temp\keel-roadmap-a40-2b9a0dd4/a15*, a16*, a17*, a19*, a27*, a28*; C:\Users\LD_MOX~1\AppData\Local\Temp\keel-roadmap-poc-approved/l0.json, l1.json, l2.json, observe.json | — | — |
| Capability facts, authoring Skill, runtime facts and PR guards | passed | keel-roadmap-capability-checks.log | — | — |
| Scaffold CLI and standalone generated project build | passed | keel-roadmap-poc-e8df87ec/new.log, scaffold-build.log, a4-nonempty.log, a7-retired-sources.log | — | — |
| cap4k live and projected canonical retirement scan + git diff --check | passed | keel-roadmap-a20-surface.log; active surfaces and projected canonical zero matches; 3 Comet removals, history excluded per approved A20. | A20 | — |
| cap4k targeted Gradle check for CLI/API/core/aggregate/design plus installDist | passed | keel-roadmap-a25-exact-gradle.log: API/core/planners passed; its CLI name assertion corrected, rerun keel-roadmap-a25-exact-gradle-final.log BUILD SUCCESSFUL, new exact attribution regression and existing CLI parity passed. | A25, A32 | — |
| cap4k Gradle plugin and model provider checks, including TestKit | passed | keel-roadmap-a25-consumers.log, BUILD SUCCESSFUL after origin API changes. | A21, A25, A30 | — |
| only-engine worktree :engine-cap4k-addon:check with current cap4k composite | passed | keel-roadmap-a25-only-engine-addon.log, BUILD SUCCESSFUL, enum addon and SPI checks passed. | A11 | — |
| POC distribution evidence L1/L2 + verify with same configured audit-policy jar | passed | keel-roadmap-poc-approved/a25-exact-*.json: same-name operation/endpoint separated; aggregate Behavior/Factory; WebsiteDemand reference retained; L2 578/695/892 bytes. a20-exact-verify.json drift=[]; a20-exact-before/after.txt identical. | A13, A20, A23, A24, A25, A38, A39 | — |

### Builder 报告的证据

以下为 Builder 报告，不等同于 Runtime 检查凭据或独立验收结果。

- cap4k clean functional repository: gradlew.bat check x2: passed — keel-roadmap-cap4k-clean-check1.log / clean-check2.log; seven active Maven writers
- only-engine: gradlew.bat build with cap4k composite: passed — keel-roadmap-only-engine-build.log; enum translation retained; no validator class or template
- POC: keel accept + keel update + gradlew.bat build -x test + keel verify: passed — C:\Users\LD_MOX~1\AppData\Local\Temp\keel-roadmap-poc-approved; 44/44 output hashes match; drift=[]
- POC A40 isolated fixture: edit + update + build + verify + evidence: passed — C:\Users\LD_MOX~1\AppData\Local\Temp\keel-roadmap-a40-2b9a0dd4; propagated field change; drift=[]
- POC negative structural checks and evidence commands: passed — C:\Users\LD_MOX~1\AppData\Local\Temp\keel-roadmap-a40-2b9a0dd4/a15*, a16*, a17*, a19*, a27*, a28*; C:\Users\LD_MOX~1\AppData\Local\Temp\keel-roadmap-poc-approved/l0.json, l1.json, l2.json, observe.json
- Capability facts, authoring Skill, runtime facts and PR guards: passed — keel-roadmap-capability-checks.log
- Scaffold CLI and standalone generated project build: passed — keel-roadmap-poc-e8df87ec/new.log, scaffold-build.log, a4-nonempty.log, a7-retired-sources.log
- cap4k live and projected canonical retirement scan + git diff --check: passed — keel-roadmap-a20-surface.log; active surfaces and projected canonical zero matches; 3 Comet removals, history excluded per approved A20.
- cap4k targeted Gradle check for CLI/API/core/aggregate/design plus installDist: passed — keel-roadmap-a25-exact-gradle.log: API/core/planners passed; its CLI name assertion corrected, rerun keel-roadmap-a25-exact-gradle-final.log BUILD SUCCESSFUL, new exact attribution regression and existing CLI parity passed.
- cap4k Gradle plugin and model provider checks, including TestKit: passed — keel-roadmap-a25-consumers.log, BUILD SUCCESSFUL after origin API changes.
- only-engine worktree :engine-cap4k-addon:check with current cap4k composite: passed — keel-roadmap-a25-only-engine-addon.log, BUILD SUCCESSFUL, enum addon and SPI checks passed.
- POC distribution evidence L1/L2 + verify with same configured audit-policy jar: passed — keel-roadmap-poc-approved/a25-exact-*.json: same-name operation/endpoint separated; aggregate Behavior/Factory; WebsiteDemand reference retained; L2 578/695/892 bytes. a20-exact-verify.json drift=[]; a20-exact-before/after.txt identical.

## 阻塞项

_无。_

## 风险与跳过的工作

_未报告风险。_

## 之前的迭代

| 目标周期 | 迭代 | 尝试 | 结果 | 未解决项 | 摘要 | 完成时间 |
| ---: | ---: | ---: | --- | --- | --- | --- |
| 4 | 1 | 1 | pass | — | 41/41 验收通过；保留适用的前次验收证据，复验受 A20/A25 和计划 API 变更影响的 CLI、Gradle、only-engine、POC 能力；Verify 未改动项目实现。 | 2026-12-12T04:19:18.185Z |



## 结论

41/41 验收通过；保留适用的前次验收证据，复验受 A20/A25 和计划 API 变更影响的 CLI、Gradle、only-engine、POC 能力；Verify 未改动项目实现。
