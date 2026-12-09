# Outcome

`cap4k` 仓在**代码与构建层面**变成 Keel 核心仓：现有 41 个模块按成员分组到 `runtime/` `generator/` `contract/` `analyzer/`，模块名、artifactId、Java 包名改为 keel，仓内不再出现 `cap4k` 作为包名或模块名。

本 change 只做机械的"搬家 + 改名"，**不改变任何模块的行为**：同一输入生成的产物，除包名与坐标外保持一致。

依据：`docs/keel-repo-reorg-plan.md` §8 步骤 1（目录分组）与步骤 2（改名）。两步合并执行，因为"已分组但还没改名"的中间态对任何人都没有价值，反而多一轮全量构建与一次全仓 `project(":...")` 引用改写。

六份 Keel 决策文档现在躺在工作区根目录 `D:\code\only-workplace\docs`，不在任何 git 仓里，也没有任何历史。本 change 把它们迁入 `docs/keel/`，让产品族定位从"裸奔的本地文件"变成有版本、可 review、可随 change 归档的正式产物。

# Scope

功能改造（模型层、生成器 CLI、再生成合并、结构核验、图视图、addon 拆分）全部在后续 change，本 change 不碰机制。

## Directory structure

### Created

不新增 Gradle 模块。只建立分组目录，作为已有模块的落位点：

- `runtime/`、`runtime/starters/`、`generator/`、`generator/source/`、`generator/plan/`、`generator/diagram/`、`contract/`、`analyzer/`
- `skill/`：由现 `skills/` 改名而来（非 Gradle 模块，随仓发布）
- `docs/keel/`：迁入六份 Keel 文档——`keel-product-family-positioning.md`、`keel-model-design.md`、`keel-regeneration-design.md`、`keel-structure-verification-design.md`、`keel-diagram-design.md`、`keel-repo-reorg-plan.md`

### Modified

| 位置 | 改动 | 责任 |
|---|---|---|
| `settings.gradle.kts` | 41 条平铺 `include` → 按路径 include（如 `include("runtime:core")`）；`rootProject.name = "keel"` | 模块落位 |
| 40 个模块目录 | `git mv` 到分组目录，目录名同步改为 `keel-*`；`ddd-*` 与 `cap4k-*` 两套前缀归一 | 模块落位 |
| 含 `com.only4.cap4k` 的源文件（实测 807 个） | 目录路径、`package`、`import` 全量改 `com.only4.keel` | 包名 |
| 各模块 `build.gradle.kts` | `project(":旧模块名")` → `project(":新路径")` | 模块依赖 |
| `buildSrc/src/main/kotlin/kotlin-jvm.gradle.kts` | POM `description` / `url` / `scm` 改 keel；`cap4k-analysis-metadata` 的 `functionalAlias` 特判改 `keel-analyzer-metadata` | 发布 |
| `buildSrc/src/main/kotlin/buildsrc/convention/CentralReleaseVersion.kt` | groupId 保持 `io.github.ldmoxeii`（D1），只改基线版本描述 | 发布 |
| `skills/cap4k-authoring` → `skill/keel-authoring` | `SKILL.md`、`routing.yaml`、`references/` 内互相引用与 skill 名同步 | 随仓产物 |
| `skills/scripts/validate-cap4k-skills.ps1` → `validate-keel-skills.ps1` | CI 调用路径同步 | CI |
| `.github/workflows/ci.yml` | `CAP4K_TEST_POSTGRES_*` → `KEEL_TEST_POSTGRES_*`；测试库名、`build/cap4k/` 产物路径改名 | CI |
| `scripts/*.ps1`、`README.md` | 去 cap4k 命名 | 文档面 |

### Deleted

无。`cap4k-plugin-pipeline-generator-drawing-board` 保持原样随大流改名，删除放到紧随其后的独立 change（D2）。

### Not created

`model/keel-model-schema`、`model/keel-model-loader`、`model/keel-model-view`、`generator/keel-generator-cli`、`generator/addons/keel-addon-validator-annotation`、`samples/` —— 都属后续 change。

## Source coverage

覆盖边界：`keel-repo-reorg-plan.md` 的模块布局（§3）与迁移顺序的步骤 1、步骤 2（§8），加上 `keel-product-family-positioning.md` 中与之直接相关的命名决策。这两份来源当前位于工作区根目录 `D:\code\only-workplace\docs`，本 change 会连同其余四份一起迁入 `docs/keel/`（D4）。用户已指定本 change 只做"打扫屋子"这一段；其余章节按后续 change 登记为 `non-goal`，不在本次实现。

| 来源条目与位置 | 读取状态 | 需要保留的内容 | Spec 位置 | 验收 ID | 覆盖状态 | 理由或替代关系 |
|---|---|---|---|---|---|---|
| 重组 §1 结论：两仓 + template 消解 | complete | 最终两个仓，`cap4k-template` 不再是成员 | — | — | background | 目标态，本 change 只动 keel 侧 |
| 重组 §2 依赖单向 `only-engine → keel` | complete | 依赖方向不可反转 | — | — | non-goal | 由 only-engine 侧 change 兑现 |
| 重组 §3 模块布局表（41 → 40 落位） | complete | 每个旧模块的新目录与新模块名 | 本 brief 的 Directory structure；验收 A2、A4 | A2, A4 | covered | 本 change 主体 |
| 重组 §3 "新增 4 个模块" | complete | 新增 model×3 与 generator-cli | — | — | non-goal | 后续 change |
| 重组 §3 drawing board 取消 | complete | 该模块不再存在 | — | — | non-goal | 独立 change（D2），不在本次 |
| 重组 §4 only-engine 布局 | complete | addon 拆分、其他 15 个模块不动 | — | — | non-goal | 独立仓、独立 change |
| 重组 §5 addon 拆分判定规则 | complete | 按生成物引用谁的 API 归属 | — | — | non-goal | 后续 change |
| 重组 §6 template 删仓、`keel new` | complete | template 能力迁到 `keel new`，留 samples 冒烟 | — | — | non-goal | 后续 change |
| 重组 §7 版本与发布 | complete | 单版本 + 一个 BOM；lock 记录 CLI 坐标 | — | — | partially covered | 本 change 只保证同一版本号继续可发布，BOM 后续建 |
| 重组 §8 步骤 1 目录分组 | complete | 移动模块、改 include 路径 | Directory structure / Modified 第 1、2 行 | A2 | covered | 本 change 主体 |
| 重组 §8 步骤 2 改名 | complete | 包名、artifactId、模块名一次到位，不留别名 | Directory structure / Modified 全表 | A3, A4 | covered | 本 change 主体 |
| 重组 §8 步骤 3–7 | complete | addon 拆分、配置外置、CLI、删 template、POC 迁移 | — | — | non-goal | 后续 change |
| 重组 §9 完成判据 | complete | 零 cap4k 残留、全量构建通过 | Modified 全表 | A1, A3, A4 | covered | "零残留"按 D3 的文档边界执行 |
| 重组 §10 不做（兼容层、别名、合并 only-engine） | complete | 不留 `cap4k-*` 别名、不做旧坐标兼容 | Constraints | A4 | covered | 破釜沉舟口径 |
| PRD §4.2 改名执行面 | complete | groupId、包名、artifactId、模块名、skill 路径、文档、域名 | Modified 全表 | A3, A4, A5 | covered | groupId 按 D1 保持 `io.github.ldmoxeii`，包名与 artifactId 统一为 keel |
| PRD §13 D-012 / D-014 / D-041 | complete | 不做兼容；定名 Keel；两仓落法 | Constraints | A4 | covered | 命名与不兼容口径 |

# Decisions

- **D1 groupId 保持 `io.github.ldmoxeii`。** 发 Maven Central 只能用已验证的 GitHub 命名空间，`com.only4.keel` 无法验证。统一的是包名与 artifactId：Java 包 `com.only4.keel`，artifactId `keel-*`。PRD §4.2 那句 groupId 描述与实现不符，属于文档待修项，不在本 change。
- **D2 drawing board 删除移出本次。** 模块本体只有 2 个文件，改名成本可忽略；但删除会牵动 `ProjectConfig.drawingBoard`、`PipelineModels` 的 `pipeline.generator.drawing-board`、`DefaultCanonicalAssembler`、`Cap4kAgentSnapshotTask`、契约路径规则与相关 spec，属能力变更。它作为紧随其后的独立 change 处理，不与搬家混在一起。
- **D3 文档清理边界取 A。** 只清代码与构建面（`.kt` / `.kts` / `settings` / `buildSrc` / CI / skill / scripts / README）；`docs/comet/specs`、`docs/public`、`docs/comet/archive` 本轮不动。
- **D4 六份 Keel 文档归位本仓。** 迁到 `docs/keel/`，文件名不变，文档间相对引用因此保持有效；只搬迁不改内容。工作区根目录那份 `docs/` 在迁移后清空。

# Non-goals

- 不改任何模块的业务行为、不新增或删除对外能力。
- 不删除 drawing board 模块（D2，移出本次）。
- 不动 `only-engine`、不迁 `cap4k-template`、不建 model / generator-cli / addon 模块 / samples。
- 不改 `docs/comet/archive/**` 内的历史归档内容。
- 不改六份 Keel 文档的正文内容，只做位置迁移（D4）。
- 不改 GitHub 仓库名与本地目录名 `cap4k/`：change 绑定在当前工作区，改目录会让 change 失效，放到归档后单独做。
- 不做旧坐标兼容层、不保留 `cap4k-*` 别名或转发 artifact。

# Constraints

- 目录迁移用 `git mv`，保留文件历史，不用"删除 + 新建"。
- 全量构建必须通过（JDK 17 toolchain）。
- 只改本 change 范围内的文件；`only-engine` 的未提交改动在另一个仓，不受影响。
- 生成物等价性以"除包名与坐标外一致"为口径，不要求字节相同。

# Acceptance examples

- **A1** 在仓根执行 `./gradlew build` 全绿，无编译与测试失败。
- **A2** `settings.gradle.kts` 中 40 个模块以分组路径 include（如 `runtime:core`、`generator:api`），且 `rootProject.name` 为 `keel`。
- **A3** 在仓内对 `*.kt` / `*.kts` 执行 `rg -l 'com\.only4\.cap4k'` 结果为 0。
- **A4** 模块目录名与 artifactId 中不存在 `cap4k-` 前缀；`settings.gradle.kts` 无 `cap4k` 字样。
- **A5** `skill/keel-authoring` 存在且 `validate-keel-skills.ps1` 校验通过；`skills/` 目录不再存在。
- **A6** `.github/workflows/ci.yml` 中无 `CAP4K_` 环境变量前缀，引用的脚本路径全部存在。
- **A7** 六份 Keel 文档位于 `docs/keel/`，`git ls-files docs/keel` 返回 6 条；工作区根目录 `D:\code\only-workplace\docs` 不再保留这六份文件。

# Open questions

无。Q1 / Q2 / Q3 已由 D1 / D2 / D3 结案。
