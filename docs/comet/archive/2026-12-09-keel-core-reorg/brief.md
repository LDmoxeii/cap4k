# Outcome

`cap4k` 仓在**坐标与代码归属层面**变成 Keel 核心仓：41 个模块按成员分组落位、Java 包名统一为 `com.only4.keel`、artifactId 与模块名统一为 `keel-*`、根项目名改为 `keel`、skill 目录改为 `skill/keel-authoring`、六份 Keel 决策文档迁入 `docs/keel/`。

本 change 是机械重组：**不改变任何模块的行为**。同一输入生成的产物，除包名与坐标外保持一致。

依据：`keel-repo-reorg-plan.md` §8 步骤 1（目录分组）与步骤 2（改名）。两步合并执行，因为"已分组但还没改名"的中间态没有价值，反而多一轮全量构建和一次全仓 `project(":...")` 引用改写。

# Scope

功能改造（模型层、生成器 CLI、再生成合并、结构核验、图视图、addon 拆分）全部在后续 change。

## Directory structure

### Created

不新增 Gradle 模块。只建立分组目录：

- `runtime/`、`runtime/starters/`
- `generator/`、`generator/source/`、`generator/plan/`、`generator/diagram/`
- `contract/`、`analyzer/`
- `skill/`：由现 `skills/` 改名
- `docs/keel/`：迁入六份 Keel 文档

### Modified

| 位置 | 改动 | 责任 |
|---|---|---|
| `settings.gradle.kts` | 40 条平铺 `include` → 按路径 include；`rootProject.name = "keel"` | 模块落位 |
| 40 个模块目录 | `git mv` 到分组目录并按映射表改名 | 模块落位 |
| 全部 Kotlin 源与目录 | `com/only4/cap4k` → `com/only4/keel`；`package` 与 `import` 同步 | 包名 |
| 各模块 `build.gradle.kts` | `project(":旧模块名")` → `project(":新路径")` | 模块依赖 |
| `buildSrc/src/main/kotlin/kotlin-jvm.gradle.kts` | POM `description`（`cap4k module ...`）、`url`、`scm` 改 keel；`project.name == "cap4k-analysis-metadata"` 特判改 `keel-analyzer-metadata` | 发布 |
| `skills/` → `skill/` | `cap4k-authoring` → `keel-authoring`；`SKILL.md`、`routing.yaml`、`references/` 内引用同步 | 随仓产物 |
| `skills/scripts/validate-cap4k-skills.ps1` | → `skill/scripts/validate-keel-skills.ps1` | CI |
| `.github/workflows/ci.yml` | `CAP4K_TEST_POSTGRES_*` → `KEEL_TEST_POSTGRES_*`；库名 `cap4k_test`；`build/cap4k/` 产物路径；skill 校验脚本路径 | CI |
| `scripts/export-capability-contract-facts.ps1` | Gradle 任务路径 `:cap4k-plugin-pipeline-gradle:...` → `:generator:keel-generator-gradle-plugin:...`；默认输出 `build/cap4k/...` | CI |
| `scripts/validate-capability-contract.ps1` | 第 118 行硬编码源路径改新模块路径 | CI |
| `scripts/test-capability-contract.ps1` | 第 49 行 managed surface 列表中的 `skills/cap4k-authoring` 改 `skill/keel-authoring` | CI |
| `scripts/test-pr-workflow.ps1` | 见 Known pitfalls P1、P2 | CI |
| `scripts/create-pr.ps1`、`scripts/classify-ci-change.ps1`、`scripts/validate-pr-body.ps1`、`scripts/validate-current-runtime-facts.ps1` | 消除其中对旧模块路径、旧 skill 路径的引用 | CI |
| `README.md` | 模块名与目录引用同步 | 文档面 |

### Deleted

无。`cap4k-plugin-pipeline-generator-drawing-board` 保持原样改名为 `keel-generator-drawing-board`，删除放到紧随其后的独立 change（D2）。

### Not created

`model/keel-model-schema`、`model/keel-model-loader`、`model/keel-model-view`、`generator/keel-generator-cli`、`generator/addons/keel-addon-validator-annotation`、`samples/` —— 后续 change。

## 模块映射总表（41 项，逐条执行）

| # | 现目录 | 新 Gradle 路径 |
|---|---|---|
| 1 | `ddd-core` | `runtime:keel-runtime-core` |
| 2 | `ddd-endpoint-http` | `runtime:keel-runtime-endpoint-http` |
| 3 | `ddd-endpoint-rpc` | `runtime:keel-runtime-endpoint-rpc` |
| 4 | `ddd-endpoint-rpc-http` | `runtime:keel-runtime-endpoint-rpc-http` |
| 5 | `ddd-application-command-jpa` | `runtime:keel-runtime-application-command-jpa` |
| 6 | `ddd-domain-event-jpa` | `runtime:keel-runtime-domain-event-jpa` |
| 7 | `ddd-domain-repo-jpa` | `runtime:keel-runtime-domain-repo-jpa` |
| 8 | `ddd-integration-event-http` | `runtime:keel-runtime-integration-event-http` |
| 9 | `ddd-integration-event-rabbitmq` | `runtime:keel-runtime-integration-event-rabbitmq` |
| 10 | `ddd-integration-event-rocketmq` | `runtime:keel-runtime-integration-event-rocketmq` |
| 11 | `cap4k-ddd-core-starter` | `runtime:starters:keel-runtime-core-starter` |
| 12 | `cap4k-ddd-endpoint-http-starter` | `runtime:starters:keel-runtime-endpoint-http-starter` |
| 13 | `cap4k-ddd-endpoint-rpc-http-starter` | `runtime:starters:keel-runtime-endpoint-rpc-http-starter` |
| 14 | `cap4k-ddd-jpa-starter` | `runtime:starters:keel-runtime-jpa-starter` |
| 15 | `cap4k-ddd-command-jpa-starter` | `runtime:starters:keel-runtime-command-jpa-starter` |
| 16 | `cap4k-ddd-domain-event-jpa-starter` | `runtime:starters:keel-runtime-domain-event-jpa-starter` |
| 17 | `cap4k-ddd-integration-event-http-starter` | `runtime:starters:keel-runtime-integration-event-http-starter` |
| 18 | `cap4k-ddd-integration-event-rabbitmq-starter` | `runtime:starters:keel-runtime-integration-event-rabbitmq-starter` |
| 19 | `cap4k-ddd-integration-event-rocketmq-starter` | `runtime:starters:keel-runtime-integration-event-rocketmq-starter` |
| 20 | `cap4k-contract-api` | `contract:keel-contract-api` |
| 21 | `cap4k-analysis-metadata` | `analyzer:keel-analyzer-metadata` |
| 22 | `cap4k-plugin-code-analysis-core` | `analyzer:keel-analyzer-core` |
| 23 | `cap4k-plugin-code-analysis-compiler` | `analyzer:keel-analyzer-compiler` |
| 24 | `cap4k-plugin-pipeline-api` | `generator:keel-generator-api` |
| 25 | `cap4k-plugin-pipeline-core` | `generator:keel-generator-core` |
| 26 | `cap4k-plugin-pipeline-json` | `generator:keel-generator-json` |
| 27 | `cap4k-plugin-pipeline-agent` | `generator:keel-generator-agent` |
| 28 | `cap4k-plugin-pipeline-renderer-api` | `generator:keel-generator-renderer-api` |
| 29 | `cap4k-plugin-pipeline-renderer-pebble` | `generator:keel-generator-renderer-pebble` |
| 30 | `cap4k-plugin-pipeline-source-design-json` | `generator:source:keel-generator-source-design-json` |
| 31 | `cap4k-plugin-pipeline-source-db` | `generator:source:keel-generator-source-db` |
| 32 | `cap4k-plugin-pipeline-source-enum-manifest` | `generator:source:keel-generator-source-enum-manifest` |
| 33 | `cap4k-plugin-pipeline-source-value-object-manifest` | `generator:source:keel-generator-source-value-object-manifest` |
| 34 | `cap4k-plugin-pipeline-source-ir-analysis` | `generator:source:keel-generator-source-ir-analysis` |
| 35 | `cap4k-plugin-pipeline-generator-common` | `generator:plan:keel-generator-plan-common` |
| 36 | `cap4k-plugin-pipeline-generator-design` | `generator:plan:keel-generator-plan-design` |
| 37 | `cap4k-plugin-pipeline-generator-types` | `generator:plan:keel-generator-plan-types` |
| 38 | `cap4k-plugin-pipeline-generator-aggregate` | `generator:plan:keel-generator-plan-aggregate` |
| 39 | `cap4k-plugin-pipeline-generator-flow` | `generator:diagram:keel-generator-diagram` |
| 40 | `cap4k-plugin-pipeline-generator-drawing-board` | `generator:diagram:keel-generator-drawing-board` |
| 41 | `cap4k-plugin-pipeline-gradle` | `generator:keel-generator-gradle-plugin` |

## 包名之外的改名载体（逐个检查，漏一个就编译或 CI 失败）

1. `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` —— 7 个 starter 各一份，内容是包名类名。
2. `cap4k-plugin-code-analysis-compiler/src/main/resources/META-INF/services/org.jetbrains.kotlin.compiler.plugin.CompilerPluginRegistrar` —— 内容是 registrar 全名。
3. `cap4k-plugin-pipeline-generator-design/src/main/resources/META-INF/services/com.only4.cap4k.plugin.pipeline.api.GeneratorProvider` —— **文件名本身含包名**，必须改名为 `.../com.only4.keel.plugin.pipeline.api.GeneratorProvider` 并同步内容。
4. 28 个 `.kt.peb` 模板（`generator:keel-generator-renderer-pebble` 的 `presets/ddd-default/**`）—— 模板会生成用户代码的 `package`/`import`。
5. `cap4k-plugin-pipeline-gradle/src/test/resources/functional/**` 的 `design.json` 与模板 fixture。
6. `ddd-core/src/test/java/com/only4/cap4k/ddd/core/impl/MediatorJavaInteropTest.java` —— 仓内唯一 Java 文件，包名与目录都要改。

## 本轮不改的公开 API 名（重要，避免波及 CI 与文档）

这些字符串代表**对外能力名**，不是坐标。本轮保持原样，与文档清理同批处理：

- 公开任务 id：`cap4kPlan`、`cap4kGenerate`、`cap4kGenerateSources`、`cap4kAnalysisPlan`、`cap4kAnalysisGenerate`、`cap4kAgentSnapshot`（定义在 `PipelinePublicTasks`）。
- Gradle 插件 id：`io.github.ldmoxeii.cap4k.pipeline`；插件注册名 `cap4kPipeline`；DSL 根块 `cap4k { }`；任务组名 `cap4k`。
- 输出目录 `build/cap4k/...` 与 `build/generated/cap4k/...`。
- 能力边界标识 `PipelineBoundaryAuthorities.CAP4K_RUNTIME = "cap4k-runtime"`。
- `scripts/create-pr.ps1` 的 schema 字符串 `cap4k.pull-request-result.v1`。
- 类名前缀 `Cap4k*`（如 `Cap4kExtension`、`Cap4kAgentSnapshotTask`）保持原名，只随包路径迁移。

## Source coverage

覆盖边界：`keel-repo-reorg-plan.md` 的模块布局（§3）与迁移顺序的步骤 1、步骤 2（§8），加上 `keel-product-family-positioning.md` 中与之直接相关的命名决策。两份来源已迁入 `docs/keel/keel-repo-reorg-plan.md` 与 `docs/keel/keel-product-family-positioning.md`（D4）。

| 来源条目与位置 | 读取状态 | 需要保留的内容 | Spec 位置 | 验收 ID | 覆盖状态 | 理由或替代关系 |
|---|---|---|---|---|---|---|
| 重组 §1 结论：两仓 + template 消解 | complete | 最终两个仓，template 不再是成员 | — | — | background | 目标态，本 change 只动 keel 侧 |
| 重组 §2 依赖单向 `only-engine → keel` | complete | 依赖方向不可反转 | — | — | non-goal | 由 only-engine 侧 change 兑现 |
| 重组 §3 模块布局表 | complete | 每个旧模块的新目录与新模块名 | 本 brief 模块映射总表 | A2, A4 | covered | 本 change 主体 |
| 重组 §3 新增 4 个模块 | complete | model×3 与 generator-cli | — | — | non-goal | 后续 change |
| 重组 §3 drawing board 取消 | complete | 该模块不再存在 | — | — | non-goal | 独立 change（D2） |
| 重组 §4 only-engine 布局 | complete | addon 拆分、其余 15 模块不动 | — | — | non-goal | 独立仓、独立 change |
| 重组 §5 addon 拆分规则 | complete | 按生成物引用谁的 API 归属 | — | — | non-goal | 后续 change |
| 重组 §6 template 删仓、`keel new` | complete | template 迁到 `keel new`，留 samples | — | — | non-goal | 后续 change |
| 重组 §7 版本与发布 | complete | 单版本 + 一个 BOM | — | — | partially covered | 本 change 保证仍可发布，BOM 后续 |
| 重组 §8 步骤 1 目录分组 | complete | 移动模块、改 include 路径 | Directory structure | A2 | covered | 本 change 主体 |
| 重组 §8 步骤 2 改名 | complete | 包名、artifactId、模块名一次到位 | Directory structure + 映射总表 | A3, A4, A8 | covered | 本 change 主体 |
| 重组 §8 步骤 3–7 | complete | addon 拆分、配置外置、CLI、删 template、POC 迁移 | — | — | non-goal | 后续 change |
| 重组 §9 完成判据 | complete | 零残留、全量构建通过 | — | — | partially covered | "零残留"按 D3/D5 边界执行 |
| 重组 §10 不做 | complete | 不留别名、不做旧坐标兼容 | Constraints | A4 | covered | 破釜沉舟口径 |
| PRD §4.2 改名执行面 | complete | groupId、包名、artifactId、模块名、skill 路径、文档、域名 | Modified 全表 | A3, A4, A5 | covered | groupId 按 D1 不动（Central 只认已验证命名空间） |
| PRD §13 D-012 / D-014 / D-041 | complete | 不做兼容；定名 Keel；两仓落法 | Constraints | A4 | covered | 命名与不兼容口径 |

# Non-goals

- 不改任何模块的业务行为、不新增或删除对外能力。
- 不删除 drawing board 模块（D2）。
- 不动 `only-engine`、不迁 `cap4k-template`、不建 model / generator-cli / addon / samples 模块。
- 不改 `docs/comet/**`（spec、archive、runtime）、`docs/superpowers/**`、`docs/public/**`、`docs/reviews/**`（D3）。
- 不改六份 Keel 文档正文，只做位置迁移（D4）。
- 不改公开 API 名：任务 id、插件 id、DSL 块名、`build/cap4k` 输出目录、`cap4k-runtime` 边界标识（D5）。
- 不改 GitHub 仓库名与本地目录名 `cap4k/`：change 绑定当前工作区，改目录会让 change 失效，归档后单独做。
- 不做旧坐标兼容层、不保留 `cap4k-*` 别名或转发 artifact。

# Constraints

- 目录迁移用 `git mv`，保留文件历史。
- 全量构建必须通过（JDK 17 toolchain）。
- 只改本 change 范围内文件；`only-engine` 的未提交改动在另一个仓，不受影响。
- 产物等价性口径："除包名与坐标外一致"，不要求字节相同。
- 当前仓已提交 `.comet/config.yaml`（commit `2cfb1522`），这是项目级 Comet 安装，不要删除。

# Acceptance examples

- **A1** 仓根执行 `./gradlew build` 全绿，无编译与测试失败。
- **A2** `settings.gradle.kts` 中 40 个模块以分组路径 include（如 `runtime:keel-runtime-core`、`generator:keel-generator-api`），`rootProject.name` 为 `keel`。
- **A3** 仓内 `rg -l 'com\.only4\.cap4k' -g '*.kt' -g '*.kts' -g '*.java' -g '*.peb' -g '!build/**' -g '!docs/**'` 结果为 0。
- **A4** 模块目录名与 artifactId 不存在 `cap4k-` 前缀；`settings.gradle.kts` 无 `cap4k` 字样。
- **A5** `skill/keel-authoring` 存在且 `skill/scripts/validate-keel-skills.ps1` 校验通过；`skills/` 目录不再存在。
- **A6** `.github/workflows/ci.yml` 中无 `CAP4K_` 环境变量前缀，引用的脚本路径全部存在。
- **A7** 六份 Keel 文档位于 `docs/keel/`，`git ls-files docs/keel` 返回 6 条；`D:\code\only-workplace\docs` 不再保留这六份文件。
- **A8** `META-INF/services/` 下不存在含 `com.only4.cap4k` 的文件名；`AutoConfiguration.imports` 与 service 描述符内容均为 `com.only4.keel.*`。
- **A9** `scripts/test-pr-workflow.ps1` 与 `scripts/test-capability-contract.ps1` 通过，且不再断言本仓不得携带 Comet 配置（P1）。

# Verification commands

在仓根依次执行，结果贴进 verification：

```powershell
./gradlew build
rg -l 'com\.only4\.cap4k' -g '*.kt' -g '*.kts' -g '*.java' -g '*.peb' -g '!build/**' -g '!docs/**'
Select-String -Path settings.gradle.kts -Pattern 'cap4k'
Get-ChildItem -Directory | Where-Object Name -like 'cap4k-*'
git ls-files docs/keel
rg -l 'com\.only4\.cap4k' -g 'META-INF/**'
./scripts/export-capability-contract-facts.ps1
./scripts/validate-capability-contract.ps1
./scripts/test-capability-contract.ps1
./scripts/test-pr-workflow.ps1
./skill/scripts/validate-keel-skills.ps1
```

# Execution order

1. `git mv` 40 个模块目录到分组目录并改名；同步 `settings.gradle.kts`。
2. 全仓包路径替换：目录 `com/only4/cap4k` → `com/only4/keel`，内容 `com.only4.cap4k` → `com.only4.keel`。
3. 非 Kotlin 载体（services、imports、`.peb`、fixture、Java 测试）。
4. `buildSrc` POM 元数据与 `cap4k-analysis-metadata` 特判。
5. `scripts/` 与 `.github/workflows/ci.yml` 路径与变量。
6. `skills/` → `skill/`，含脚本与 skill 内引用。
7. 六份文档迁入 `docs/keel/`，并订正 brief 里对 `docs/keel/keel-repo-reorg-plan.md` 的路径引用。
8. 跑完整验证命令清单。

# Known pitfalls

- **P1 Comet 配置断言冲突。** `scripts/test-pr-workflow.ps1:174` 断言"cap4k 不得带嵌套 Comet 配置"。本仓现在已按项目级安装持有 `.comet/config.yaml`，该断言必须改成允许项目级配置（或删除），否则 CI 与本地校验必失败。这是安装方式变更带来的，不是重组引入的缺陷。
- **P2 skill 路径硬编码。** `scripts/test-pr-workflow.ps1` 多处硬编码 `skills/cap4k-authoring/...` 与 `skills/scripts/validate-cap4k-skills.ps1`；`scripts/test-capability-contract.ps1:49` 的 managed surface 列表同样。三处都要改成 `skill/keel-authoring` 与 `skill/scripts/validate-keel-skills.ps1`。
- **P3 契约校验的源路径。** `scripts/validate-capability-contract.ps1:118` 把 `cap4k-plugin-pipeline-api/src/main/kotlin/com/only4/cap4k/.../PipelineCapabilityDescriptors.kt#PipelinePublicTasks` 写成常量；模块改名后必须指向 `generator/keel-generator-api/src/main/kotlin/com/only4/keel/...`。
- **P4 Gradle 任务路径。** `scripts/export-capability-contract-facts.ps1:25` 调 `:cap4k-plugin-pipeline-gradle:exportCapabilityContractFacts`，要改成 `:generator:keel-generator-gradle-plugin:exportCapabilityContractFacts`。
- **P5 发布插件 marker 名。** `buildSrc/src/main/kotlin/buildsrc/convention/CentralPublishTaskPolicy.kt` 里写死了 `publishCap4kPipelinePluginMarkerMavenPublicationToCentralPortalRepository`。本轮**不改插件注册名**（D5），所以这里保持不动；若有人顺手改了 `create("cap4kPipeline")`，必须同时改该常量与其测试。
- **P6 Service 描述符文件名。** `GeneratorProvider` 的 services 文件名含包名，只改内容不改文件名会导致 `ServiceLoader` 找不到实现，编译期无感、运行期才炸。
- **P7 包目录大小写与残留空目录。** `git mv` 后确认没有遗留空目录 `com/only4/cap4k`。
- **P8 文档内相对引用。** 六份文档互相用 `./keel-xxx.md` 引用，必须整目录一起移动，不能只移一部分。

# Decisions

- **D1 groupId 保持 `io.github.ldmoxeii`。** 发 Maven Central 只能用已验证的 GitHub 命名空间。统一的是包名 `com.only4.keel` 与 artifactId `keel-*`。PRD §4.2 那句 groupId 描述与实现不符，属文档待修项。
- **D2 drawing board 删除移出本次。** 模块本体只有 2 个文件，改名成本可忽略；删除会牵动公开 DSL、canonical 装配、agent 快照特判、契约路径规则与相关 spec，属能力变更。
- **D3 文档清理边界取 A。** 只清代码与构建面；`docs/comet/**`、`docs/public/**`、`docs/superpowers/**`、`docs/reviews/**` 本轮不动。
- **D4 六份 Keel 文档归位本仓。** 迁到 `docs/keel/`，文件名不变，只搬迁不改内容。
- **D5 公开 API 名本轮不改。** 任务 id、插件 id、DSL 块名、`build/cap4k` 输出目录、`cap4k-runtime` 边界标识、`Cap4k*` 类名全部保持，避免牵动 `docs/public` 与能力契约校验；与文档清理同批处理。

# Open questions

无。
