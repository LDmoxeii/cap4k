# 目标

用一个 change 交付 Keel 路线图剩余的五份能力 spec，并以 C8 端到端干跑作为父级集成验收。Build 一次产出全部实现，只留下单个 candidate 与单次 Verify（D-059 / D-060）。

| spec | 覆盖 | 一句话 |
|---|---|---|
| `project-scaffolding` | C4.5 | `keel new` 从 archetype 生成可编译的新工程，`cap4k-template` 消解 |
| `addon-packaging` | C7 | validator 上收 keel，enum-translation 留在 only-engine |
| `code-model-verification` | C5 | 分析器 `verify` + `observe`，注解作为声明来源退役 |
| `evidence-pack` | C5.5 | L0 清单 / L1 域索引 / L2 元素查询 + `keel evidence` |
| `build-publishing` | C4 遗留 | functional 仓库元数据竞争、CLI 版本号来源 |

C8（POC 全链路迁移、`design.json` 退役）不单独成 spec，作为本 brief 的父级集成验收。

# 范围

## 目录结构

新建：

- `docs/comet/changes/keel-roadmap-closure/specs/project-scaffolding/spec.md`
- `docs/comet/changes/keel-roadmap-closure/specs/addon-packaging/spec.md`
- `docs/comet/changes/keel-roadmap-closure/specs/code-model-verification/spec.md`
- `docs/comet/changes/keel-roadmap-closure/specs/evidence-pack/spec.md`
- `docs/comet/changes/keel-roadmap-closure/specs/build-publishing/spec.md`

修改：

- `generator/keel-generator-cli`：新增 `new` 子命令；版本号解析统一走发行版清单。
- `buildSrc/src/main/kotlin/kotlin-jvm.gradle.kts`：仍在使用的 functional publication 对每个 Maven 元数据路径只有一个写入者；已退役模块不保留验证用 publication。
- `analyzer/**`：`verify` 与 `observe` 两个出口；注解作为设计元素来源的读取路径删除。
- `generator/**`：`codegen/templates` 覆盖机制与 `keel.lock` 的 `outputs` 成为核验输入；不再从注解拼装声明面。
- `model/**` 与模型生成投影：允许 Application 操作值字段通过 `id<AggregateName>` 显式引用该聚合的已有 Strong ID，不生成第二个类型。
- `docs/public/**`、`skill/keel-authoring/**`：与新命令、新证据面、退役注解对齐。
- `docs/comet/changes/keel-roadmap-closure/specs/{analyzer-evidence-model,generated-repository-adapter-boundary,endpoint-contract,endpoint-http-binding,generator-contract-surface,pipeline-causal-flow-contract}/spec.md`：同步不再依赖旧注解、旧 sidecar 和 Drawing Board 往返的现行契约，保留现有 Graph/Flow detector、Endpoint 与 repository 行为。
- `qifu-website-demand-cap4k-poc`：模型、`keel.yaml`、生成链、`design.json` 退役（C8）。

删除：

- `@DesignBlockMetadata`、`@AggregateElementMetadata` 及其读写路径。
- 退役 `analysis-metadata-contract`、`design-roundtrip-contract`、`analyzer-drawing-board-contract` 三份现行契约；历史归档和明确的退役说明不重写。
- `cap4k-template` 仓库（由 `keel new` 的 archetype 取代）。
- POC 的 `design/design.json` 与 `design-json` 相关配置。

# 非目标

- 不采用 Supervisor，不拆成多个 change，不建 child worktree。
- 不做 CST 结构化合并（D-025），保持 `git merge-file --diff3`。
- 不做 `import`（存量反向生成，D-053）。
- 不做 Maven Central 发布、fat jar、shadow；已发布版本不删除（D-058）。
- 不做查询链路图、不做 H2 之外的 DDL 方言。
- 除 Application 操作值字段显式引用既有聚合 Strong ID 外，不新增模型 DSL 映射（D-003）。
- 证据包 L3 状态证据不在本轮（Q7）。
- 交付形态是两个 PR：cap4k 与 only-engine 各一个（Q6），不合并成单 PR。

# 约束

- 模型是声明面唯一来源；`keel.lock` 只记录模型 commit、模型摘要、配置摘要、生成器版本、产物指纹（D-036）。
- 结构核验只扫模型管理的产物目录（D-054）；不给 `--allow-drift` 之类出口（D-055）。
- 生成器必须可由发行版独立运行；`gradle run` 不是受支持入口。
- 证据包 AI 优先，图只是表现层（D-056）；体积上限 8KB / 64KB / 8KB（D-057）。
- 不做兼容：注解、旧配置、旧坐标一律直接删除，不留别名（D-012）。
- only-engine 的 `engine-cap4k-addon` 目前同时承载 validator（`OnlyEngineValidatorAddonProvider` + `validator.kt.peb`）与 enum-translation（`OnlyEngineEnumTranslationAddonProvider` + `enum_translation.kt.peb`），本次只上收前者。
- 跨仓交付：两个仓库都使用 `feature/keel-roadmap-closure` 分支，各自开 PR，互相在描述里引用。

# 已确认决策（沿 PRD）

- D-043 一致性靠结构核验，不靠源码注解。
- D-050 依赖不进模型也不进 `keel.yaml`，由 archetype 固定基线。
- D-052 生成器拆骨架生成器与视图生成器，共用渲染内核。
- D-059 / D-060 决策前置、实现后置；单 change、单 candidate、单 PR。
- D-061 spec 按能力划分；未决问题不得写成已定条款。
- D-063 构建发布问题并入本 change，落地前 master 偶发失败按重跑处理。
- 本轮需求修订：保留 POC 的 Application Strong ID，不把普通 `uuid` 推断为聚合引用；A11 仅核验迁出的 validator addon，A30 核验仍在使用的 functional 发布路径，不恢复注解元数据模块。
- A20 边界：不再要求历史归档和明确的退役说明消除字面命中；现行规范不得声明已退役行为，Verify 只读，A25 及其余验收维持原要求。
- C8 最小迁移（仅 A37）：允许将 `WebsiteComplexTemplateReadAssembler.kt`、`WebsiteDemandNumberLimitExceededException.kt`、`WebsiteUserNotFoundException.kt`、`ComplexSiteConfigValidator.kt` 原样移出受管目录；仅对 IR 验证揭示的既有声明差异（单例请求、响应字段、分页默认值、生命周期钩子）调整受管声明和必要调用点。除这些迁移所需修改外，不改手写业务源码，不改变业务行为、Endpoint 契约与默认值或生命周期行为，不放宽结构核验规则。

# 开放问题

无。七项已关闭：

- Q1 选 A：`verify` 走编译器 IR，`observe` 走 tree-sitter，两者分开实现。
- Q2 选 A：archetype 只带最小可编译集——生成物直接引用的模块 + Spring Boot Web/JPA + 测试基线。
- Q3 选 A：L1 域索引按元素一行，含类型、落点路径、所属 context、行号。
- Q4 选 A：`verify` 发现漂移使用新退出码 `5`，不与 1/3 混用。
- Q5 选 A：证据包元素 id 复用模型的 canonical 标识，不另建标识体系。
- Q6 选 A：only-engine 纳入本 change，两仓各一个 PR，validator 模块直接删除。
- Q7 选 A：本轮证据包只做 L0–L2，L3 留到 `verify` 输出稳定后再定字段。

# 执行顺序

顺序由依赖决定，不按 spec 表的书写顺序：

1. `build-publishing`：先让 `./gradlew check` 稳定，否则后面每一步的验证都不可信。
2. `addon-packaging`：validator 上收 + POC 配置移除，产物应与现状一致，作为后续改动的基线。
3. `project-scaffolding`：`keel new` 与 archetype。
4. `code-model-verification`：`verify` / `observe`、注解删除、agent `analysis` 升 v3。
5. `evidence-pack`：L0–L2 与 `keel evidence`，复用 `verify` 的漂移清单。
6. `docs/public` 与 `skill/keel-authoring` 同步新命令与退出码。
7. C8：POC 删除 `design/design.json`，跑全链路并 `keel accept`。
8. 全量 `./gradlew check`，然后按 Q6 开两个 PR（cap4k 与 only-engine）。

# 已知坑

- `gradle :generator:keel-generator-cli:run` 走 classes 目录，拿不到 jar manifest 的版本号，会按"历史版本"路径失败。验证 CLI 一律用 `installDist` 的发行版；本 change 要把这个差异变成显式提示（A32）。
- 在 POC 上直接跑 CLI 必须带 `--plugin codegen/website-audit-policy/build/libs/website-audit-policy.jar`，否则 `enrichment.audit-actor.*` 这类扩展策略解析不到。
- `build/functional-repo` 的递归删除可能被本地执行策略拦下；可用重命名替代，最终以 CI 的干净环境为准（A29）。
- `OWNED` 产物每轮都会被无条件重写，`--dry-run` 里出现 `write` 不代表内容变了；判断漂移看 `keel.lock` 的 `merged` 哈希。
- 删除注解会波及 `docs/public`、`skill/keel-authoring` 与测试 fixture，需要与 A20 一起扫干净。
- only-engine 是独立仓库，需单独分支与工作区，不要把两个仓的改动混在同一个提交里。

# 验收示例

## project-scaffolding

- **A1** `keel new --project <空目录> --group com.acme --artifact demo --package com.acme.demo` 退出 0，并生成 `settings.gradle.kts`、`gradle/wrapper`、根 `build.gradle.kts`、`contract` / `domain` / `application` / `adapter` / `start` 五个模块目录、`keel.yaml`、`model/_shared.model.yaml`。
- **A2** 生成的 `keel.yaml` 不含 `sources` 键，`model.dir` 为 `model`，`regeneration.lockFile` 为 `keel.lock`。
- **A3** 生成目录内执行 `./gradlew build` 退出 0，过程中不需要人工补依赖。
- **A4** 对已含文件的目录执行 `keel new`：退出 2，消息含目标路径，且该目录内原有文件的 sha256 全部不变。
- **A5** 生成工程全仓 `rg -n "com\.only4\.cap4k"` 命中 0；构建脚本中 `cap4k-template` 命中 0。
- **A6** 生成工程的 `gradle/wrapper/gradle-wrapper.properties` 的 `distributionUrl` 与 cap4k 仓库一致。
- **A7** 在生成工程的 `keel.yaml` 追加 `sources: []` 后执行 `keel update`：退出 2，消息以 `[keel.yaml] sources` 开头。

## addon-packaging

- **A8** POC 的 `build.gradle.kts` 不再含 `onlyEngineAddonJar`；不传该属性时 `keel update` 退出 0。
- **A9** 去掉 addon jar 后，POC 生成产物的逐文件 sha256 与 `keel.lock.outputs[*].merged` 全部一致。
- **A10** keel 内存在 validator 扩展的 provider 与 `cap4k/addons/only-engine-validator/validator.kt.peb`；POC 不传 addon jar 时仍能生成 validator 产物。
- **A11** only-engine 在自身工作区执行 `./gradlew build` 退出 0；其 `engine-cap4k-addon` 不再声明或打包迁出的 validator provider、模板、注册项或专属测试；enum-translation 及其他模块的验证功能保留。
- **A12** cap4k 的构建脚本中 `rg -n "only-engine|onlyEngine"` 命中 0。

## code-model-verification

- **A13** 模型与生成物一致时 `keel verify` 退出 0，stdout 为 `{"drift":[]}`。
- **A14** 手改一个生成物字段类型且不回写模型：退出 5，drift 项含 `path`、`line`、`kind:"type-mismatch"`、`expected`、`actual`。
- **A15** 删除一个受管生成文件后执行 `keel verify`：退出 5，drift 项 `kind` 为 `missing-element`。
- **A16** 在受管目录新增一个手写 helper：退出 5，`kind` 为 `extra-element`；把同一文件移到受管目录之外后退出 0。
- **A17** 磁盘含未解决冲突标记时：退出 3，stdout 列出含标记的文件，`drift` 为空。
- **A18** `keel observe --out build/keel/observe/graph.json` 退出 0，文件含 `nodes[]` 与 `relationships[]`，每条 relationship 含 `sourceFile`、`sourceLine`。
- **A19** 对含冲突标记的输入执行 `keel observe`：仍产出文件，`complete` 为 `false`，退出 0。
- **A20** 现行代码、构建、测试夹具、模板、公开文档与 authoring Skill 无 `DesignBlockMetadata` 或 `AggregateElementMetadata` 的现行引用；现行规范不得将其或依赖它们的恢复路径保留为受支持行为。历史归档和明确的退役说明不计入命中；归档前以本变更完整目标 Specs 及已登记的删除操作检查现行规范的归档后结果。`keel verify` 执行前后 `git status --porcelain` 输出相同。
- **A21** agent 快照的 `analysis` section 的 `schemaVersion` 为 3，且只含 `graph` 与 `drift` 两个分区；`designProjection` 与 `aggregateStructure` 不再出现。

## evidence-pack

- **A22** `keel evidence --layer l0` 退出 0，JSON 含 `modelDigest`、`lockCommit`、`counts`，字节数不超过 8192。
- **A23** `--layer l1` 的条目数等于 POC 模型中聚合、操作、入口、事件四类之和；每条含 `id`、`type`、`name`、`path`、`context`、`line`，字节数不超过 65536。
- **A24** 从 L1 任取一个 `id`，`--layer l2 --element <id>` 退出 0 且返回同一 `id`。
- **A25** L2 输出含字段、引用、生成物路径、核验状态，单元素字节数不超过 8192。
- **A26** 同一输入连续执行两次 `--layer l1`，两次输出的 sha256 相同。
- **A27** 删除 `keel.lock` 后执行任意层：退出 2，消息含 `keel.lock`。
- **A28** 默认输出写入 `build/keel/evidence/`；带 `--stdout` 时打印且不写文件；`build/keel/evidence/**` 不出现在 `keel.lock.outputs`。

## build-publishing

- **A29** 删除 `build/functional-repo` 后连续两次 `./gradlew check` 均退出 0，日志中无 `EOFException`。
- **A30** 对当前在用的 `prepareFunctionalRepo` 检查发布任务与实际仓库：每个 `groupId:artifactId` 的 `maven-metadata.xml` 只有一个发布任务写入；仍在使用的 TestKit 坐标可解析，不恢复 `keel-analyzer-metadata` 或其 `development` 别名。
- **A31** 发行版 CLI 在 POC 上执行 `keel update --dry-run` 退出 0。
- **A32** 从 classes 目录运行 CLI（非发行版）：退出 4，消息同时含「发行版」与期望版本号。

## 文档与 skill

- **A33** `docs/public/**` 与 `skill/keel-authoring/**` 中 `rg -n "keel-generator-cli:run"` 命中 0。
- **A34** `docs/public` 下存在 `new`、`verify`、`observe`、`evidence` 四个命令页面，每页写明该命令的退出码。

## C8 父级集成验收

- **A35** POC 删除 `design/design.json` 后执行 `keel update`：退出 0。
- **A36** 删除后 `./gradlew build -x test` 退出 0。
- **A37** POC 迁移差异仅含批准的模型、配置及旧声明清理、生成物、`keel.lock`，以及上述四个手写文件的逐字节不变迁移和 IR 声明对齐所需的最小调用点修改。逐项检查 POC 差异：其他手写业务源码无变化，业务行为、Endpoint 契约与默认值、生命周期行为不变；仍按原规则通过 A38，不豁免任何漂移。
- **A38** POC 上 `keel verify` 退出 0。
- **A39** POC 上 `keel evidence --layer l1` 覆盖全部操作，每条含落点路径。
- **A40** 全链路脚本（改模型字段 → `keel update` → `build` → `keel verify` → `keel evidence`）一次执行退出 0。
- **A41** Application 操作字段使用 `type: "id<WebsiteDemand>"` 时，生成已有的 `WebsiteDemandId` 引用，保留 `required` 的可空性；未解析的聚合名或聚合无生成 Strong ID 时，以模型文件和字段键路径报错。普通 `uuid` 及同一 POC 的 Endpoint 请求仍为 `String`；IR 核验不同聚合的 ID 为类型漂移。
