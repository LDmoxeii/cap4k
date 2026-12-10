# Outcome

生成器从"只能在 Gradle 里跑"变成"一个普通 JVM 进程就能跑"：

- **`keel.yaml` 成为唯一配置源**，`cap4k { }` DSL 删除，Gradle 插件退化为薄壳；
- **`keel` CLI 独立渲染**，`installDist` 产出 `bin/keel`，不依赖 Gradle、不依赖 Kotlin 编译器；
- **一条流水线两个入口**：CLI 与 Gradle 任务调同一个 `DefaultPipelineRunner`，同一项目产物逐字节一致；
- **render 是纯函数**：同一输入渲染两次，产物树哈希完全一致。

本 change 只做"生成器的入口形态与可重放前提"，不做 lock、不做三方合并（C4），不做模板补齐（C4），不动运行时与分析器的 `cap4k.*` 配置前缀。

# Scope

## Directory structure

### Created

| 模块 / 路径 | 职责 |
|---|---|
| `generator/keel-generator-config` | `keel.yaml` 解析（除 `model:` 段外的全部键）、严格未知键校验、`ProjectConfig` 构造 |
| `generator/keel-generator-cli` | `keel render` 命令、参数解析、退出码、`installDist` 分发 |
| `model/examples/` 之外的 fixture | 见 §8：一个可被 CLI 与插件同时渲染的最小工程 |
| `docs/keel/keel-config-design.md` | `keel.yaml` 键集与语义（新文档） |

### Modified

- `generator/keel-generator-gradle-plugin`：删 DSL 与 `Cap4kProjectConfigFactory`，改读 `keel.yaml`；任务改名；输出目录改 `build/keel`
- `generator/keel-generator-core`：把 `rebaseGeneratedSourcePlanItem`、`withValueObjectManifestSourceConfig` 等 Gradle 耦合逻辑下沉为 Path 版本
- `generator/keel-generator-api`：`PipelinePublicTasks` 常量改名；`PipelineCapabilityDescriptors` 内的任务名同步
- `generator/keel-generator-renderer-pebble`：模板资源前缀 `cap4k/` → `keel/`
- `settings.gradle.kts`、`gradle/libs.versions.toml`
- 五份 `docs/keel/*.md` 状态同步

### Deleted

- `Cap4kExtension.kt` 与它引用的 8 个 `*Extension` 类
- `Cap4kProjectConfigFactory.kt`
- 生成器表面所有 `cap4k` 字样（见 §6 改名表）

### Not created

- `keel.lock`、三方合并、`keel accept`（C4）
- 模板补齐（EndpointHandler 等，C4）
- pipeline extension 的 Maven 坐标发布（C4）
- `keel new` 与 `samples/`（重组方案第 6 步，后续 change）
- fat jar / shadow 插件（见 D5）
- 任何 `cap4k.*` 运行时或分析器配置前缀的改名（D8）

## settings.gradle.kts 改动

在 `model:` 三条 include 之后追加：

```kotlin
include(
    "generator:keel-generator-config",
    "generator:keel-generator-cli",
)
```

现有 44 个模块，新增后 46 个。

## Source coverage

| 来源 | 需要保留的内容 | Spec 位置 | 验收 |
|---|---|---|---|
| 重组方案 §8 第 4 步 配置外置 | `cap4k {}` → `keel.yaml`，DSL 退化为读 YAML；判据“两种入口字节一致” | §3、§5 | A4 |
| 重组方案 §8 第 5 步 拆 CLI | `keel render` 独立可执行 | §4 | A2 |
| 再生成设计 §7.1 CLI 是主入口 | 插件是薄壳，两入口共享同一个 render | §5 | A4 |
| 再生成设计 §7.2 配置外置 | `ProjectConfig` 已是数据类，CLI 不能求值 Kotlin DSL | §3 | A1 |
| 再生成设计 §3.4 render 必须是纯函数 | 不读时钟/随机/环境/生成物，输出顺序确定 | §7 | A3 |
| 再生成设计 §9 用例 7 | 同一输入连续渲染两次，树哈希一致 | §7 | A3 |
| PRD D-038 | 配置迁到 `keel.yaml`；pipeline extension 发布为带坐标 artifact（后者推到 C4） | §3、D6 | — |
| PRD D-035/D-037 | CLI 主入口；render 纯函数 | §4、§7 | A2、A3 |

# 3 keel.yaml

## 3.1 文件位置与读取

- 固定路径 `<projectDir>/keel.yaml`，没有第二个候选位置，不支持拆分。
- 一次读取、一次解析；YAML 1.2 core schema；**重复键必须报错**（`STRICT_DUPLICATE_DETECTION`）。
- 未知键一律报错，不静默忽略。`model:` 段除外——那一段只由 `keel-model-loader` 解释。
- 全文没有 `---` 文档头要求，也不允许多文档（`---` 出现第二个文档即报错）。

## 3.2 段与归属

| 段 | 解释方 | 说明 |
|---|---|---|
| `project` | `keel-generator-config` | 技术坐标：`basePackage`、`layout` |
| `modules` | `keel-generator-config` | 模块角色 → 仓库相对路径 |
| `types` | `keel-generator-config` | 类型注册表与清单文件 |
| `sources` | `keel-generator-config` | 数据源 id → options |
| `generators` | `keel-generator-config` | 生成器 id → options |
| `templates` | `keel-generator-config` | 预设、覆盖目录、冲突策略 |
| `artifactLayout` | `keel-generator-config` | 产物路径规则（可选择性覆盖默认值） |
| `managedFields` | `keel-generator-config` | 标识默认策略、按列策略 |
| `model` | **`keel-model-loader`（C2 已有）** | `dir` 与 `include` |

归属规则只有一条：**一个键只有一个解释方**。`keel-generator-config` 解析时跳过 `model` 子树，不校验它的内容；`keel-model-loader` 只读 `model` 子树，不看其余键。两边各自对"自己那几个键"的未知键报错。

## 3.3 完整形状

```yaml
project:
  basePackage: com.qifu.website.demand   # 必填
  layout: multi-module                   # single-module | multi-module，默认 multi-module

modules:                                 # 角色 -> 仓库相对路径；multi-module 时必填
  contract: contract
  domain: domain
  application: application
  adapter: adapter
  start: start                           # 可选
  project: .                             # 可选，图类产物的落点，默认 .

model:                                   # 本段由 keel-model-loader 解释，以下为默认值
  dir: model
  include: ["*.model.yaml"]

types:
  registry:                              # TypeRegistryConfig.entries
    Money:
      fqn: java.math.BigDecimal
      converter: { kind: nested }        # none | nested | explicit
  registryFile: ""                       # 相对项目根
  enumManifests: []                      # 相对项目根的路径列表
  valueObjectManifests: []

sources: {}                              # id -> { options: {...} }，options 原样传给 Provider
generators: {}                           # id -> { options: {...} }

templates:
  preset: ddd-default                    # 必填，默认 ddd-default
  overrideDirs: []                       # 相对项目根
  conflictPolicy: skip                   # skip | overwrite | fail
  templateConflictPolicies: {}           # templateId -> 策略

artifactLayout: {}                       # 只写需要覆盖的键，未写的取 ProjectConfig 默认值
managedFields:
  identifierDefaultPolicy: identifier.uuid7
  columnPolicyDefaults: {}               # 列名 -> 策略键

```

## 3.4 与 ProjectConfig 的映射

**一对一投影，不发明新概念。** 规则：

- 段名与 `ProjectConfig` 字段一一对应；YAML 用 camelCase（与 Kotlin 字段同名），不做 kebab 转换。
- 未出现的段或字段取 `ProjectConfig` 的默认值；出现的字段按类型严格校验（字符串/布尔/数组/映射）。
- `modules` 的键是模块角色（`contract` / `domain` / `application` / `adapter` / `start`），值是仓库相对路径，统一用 `/` 分隔，不允许绝对路径、不允许 `..`。
- `types.registry.<name>.converter`：`kind: none` 不接受 `fqn`；`kind: explicit` 必须给 `fqn`；`kind: nested` 不接受 `fqn`。
- `artifactLayout` 的每个键名与 `ArtifactLayoutConfig` 字段名相同，值形状与该字段的 data class 相同（`PackageLayout` 三个字段、`OutputRootLayout` 一个字段、`ArtifactLayoutRule` 一个字段）。
- `templates.conflictPolicy` 与 `templateConflictPolicies` 的值是 `skip | overwrite | fail`（大小写不敏感，落成 `ConflictPolicy`）。
- `templates.overrideDirs` **在配置构造阶段就按 `projectDir` 解析成绝对路径**再写进 `ProjectConfig`；模板解析器只接收绝对路径，不再用“进程工作目录”拼相对路径（现有实现是 `File(dir, templateId)`，CLI 从任意目录启动会静默回落到预设模板）。
- `layout: single-module` 时 `modules` 必须为空或省略。

## 3.5 错误

错误码与文案格式沿用 C2 的风格，便于统一：

```text
[keel.yaml] <键路径>: <期望>；实际 <实际>
```

| code | 触发 |
|---|---|
| `CONFIG` | 文件不存在、YAML 语法错误、重复键、多文档 |
| `CONFIG` | 未知键、类型不符、必填缺失、路径非法（绝对路径/`..`）、`single-module` 却声明 `modules` |

`model:` 段的错误由 `keel-model-loader` 抛它自己的 `ModelException(CONFIG/MODEL_SHAPE/...)`，CLI 原样透出，不包装成配置错误。

# 4 CLI

## 4.1 分发形态（D5）

- 新模块 `generator/keel-generator-cli` 应用 `application` 插件，`mainClass` 为 `com.only4.keel.cli.MainKt`。
- 产物是 `build/install/keel/{bin,lib}`；`bin/keel`（Windows 为 `bin/keel.bat`）可直接运行。
- **不做 fat jar、不引 shadow**：Gradle 9.6.1 下 shadow 只有 9.x 分支，多一个版本风险；而 C4 重放本来要从 Maven 取带版本号的坐标，distribution 足够表达"任意版本可跑"。
- `installDist` 的 `libs/` 里包含全部依赖 jar，等价于 `java -cp 'libs/*' com.only4.keel.cli.MainKt`。

## 4.2 命令

```text
keel render --project <dir> [--out <dir>] [--plugin <jar>]... [--verbose]
keel --version
```

| 参数 | 必填 | 语义 |
|---|---|---|
| `--project <dir>` | 是 | 项目根，内含 `keel.yaml` 与 `model/`；相对路径按当前工作目录解析 |
| `--out <dir>` | 否 | 渲染根。缺省等于 `--project`（原地生成，与 Gradle 任务一致） |
| `--plugin <jar>` | 否，可重复 | pipeline extension jar；按给出顺序装载，id 冲突报错 |
| `--verbose` | 否 | 把 plan 清单打到 stdout |

行为：

1. 读 `keel.yaml` → 构造 `ProjectConfig`（`keel-generator-config`）。
2. 读 `model:` → 装配完整模型（`keel-model-loader`）。
3. 用内置 Provider + `--plugin` jar 构造 `DefaultPipelineRunner`。
4. `render` 到一个根：默认项目根，`--out` 时写 staging 根。
5. 打印一行摘要：`rendered <n> artifacts into <dir>`。

## 4.3 退出码与输出流

| 退出码 | 含义 | 输出 |
|---|---|---|
| 0 | 成功 | stdout 一行摘要（`--verbose` 时加 plan 明细） |
| 2 | 配置或模型错误（`CONFIG` / `MODEL_SHAPE` / `DUPLICATE_DEFINITION` / `UNRESOLVED_REFERENCE`） | stderr 一行错误，含文件与键路径 |
| 1 | 生成器内部错误（未预期异常） | stderr 异常摘要 + `--verbose` 时堆栈 |

硬约束：

- 成功时 stderr 为空；失败时 stdout 不写半截摘要。
- 不允许把异常吞成退出码 0。
- 不读环境变量决定行为（`KEEL_*` 一律不认），所有输入走参数或 `keel.yaml`。

## 4.4 与 Gradle 的等价性

`keel render --project <dir>`（不传 `--out`）与 `./gradlew keelGenerate` 必须产出同一批文件、同样内容。差异只允许出现在 Gradle 自己的任务日志与 `build/` 下的 Gradle 元数据。

# 5 Gradle 插件退壳

## 5.1 删除 DSL

- 删除 `cap4k { }` extension 注册与全部 `*Extension` 类、`Cap4kProjectConfigFactory`。
- 构建脚本里不再有配置块；配置全部来自 `keel.yaml`。
- 插件 id 改为 `io.github.ldmoxeii.keel.pipeline`（marker 同步改名）。

## 5.2 任务

| 旧 | 新 | 作用 |
|---|---|---|
| `cap4kPlan` | `keelPlan` | 只产 plan 清单 |
| `cap4kGenerate` | `keelGenerate` | 渲染 + 落盘 |
| `cap4kGenerateSources` | `keelGenerateSources` | 只渲染 generated sources |
| `cap4kAnalysisPlan` | `keelAnalysisPlan` | 分析计划 |
| `cap4kAnalysisGenerate` | `keelAnalysisGenerate` | 分析产物 |
| `cap4kAgentSnapshot` | `keelAgentSnapshot` | agent 快照 |

- 不保留旧任务名别名（D12）。
- 任务内部只做三件事：把 `keel.yaml` 读成 `ProjectConfig`、把 `keelPipeline` 配置解析成 jar 列表、调共享的 render 入口。

## 5.3 扩展依赖

- 新增 Gradle configuration `keelPipeline`（`compileOnly` 语义的独立配置），声明扩展 jar：

```kotlin
dependencies {
    keelPipeline(files("codegen/plugins/enum-translation.jar"))
    // C4 起支持坐标：keelPipeline("com.example:keel-addon-enum:1.0.0")
}
```

- 插件把该配置解析成 `List<File>` 传给共享层；CLI 用 `--plugin` 传同样的东西。两边不各自实现装载逻辑。

## 5.4 输出目录

| 旧 | 新 |
|---|---|
| `build/cap4k/plan.json` | `build/keel/plan.json` |
| `build/cap4k/analysis-plan.json` | `build/keel/analysis-plan.json` |
| `build/cap4k/agent/` | `build/keel/agent/` |
| `build/generated/cap4k/main/kotlin` | `build/generated/keel/main/kotlin` |
| `build/generated/cap4k/main/resources` | `build/generated/keel/main/resources` |

# 6 改名表（只覆盖生成器表面）

| 位置 | 旧 | 新 |
|---|---|---|
| 插件 id | `io.github.ldmoxeii.cap4k.pipeline` | `io.github.ldmoxeii.keel.pipeline` |
| 插件 marker artifactId | `io.github.ldmoxeii.cap4k.pipeline.gradle.plugin` | `io.github.ldmoxeii.keel.pipeline.gradle.plugin` |
| DSL 块 | `cap4k { }` | 删除 |
| 任务名 | `cap4k*` 六个 | `keel*` 六个 |
| 输出目录 | `build/cap4k`、`build/generated/cap4k` | `build/keel`、`build/generated/keel` |
| 扩展模板资源前缀 | `cap4k/<templateId>`（addon 模板） | `keel/<templateId>`；预设模板的 `presets/<preset>/` 前缀不动 |
| 扩展配置名 | `cap4kPipelineExtension` | `keelPipeline` |

**不动**（D8）：`cap4k.ddd.application.jpa-uow` 等 Spring 配置前缀、`cap4k.codeanalysis.*` 分析器 options、`/cap4k/integration-events` 路由、DB 注释、`cap4k.capability-contract-facts.v3` schema id。

自检标准：`rg -n "cap4k" generator --glob '!**/build/**'` 只允许命中“不动”清单里的运行时/分析器字符串与历史归档；生成器入口表面零命中。

# 7 纯函数与确定性

## 7.1 允许的输入

render 只允许读四类东西：

1. `keel.yaml`；
2. `model/` 下命中 `model.include` 的切片（本 change 只做装配校验，见 D7）；
3. `codegen/` 下的模板覆盖目录，以及 jar 内的预设模板；
4. `--plugin` / `keelPipeline` 提供的扩展 jar。

禁止：

- 读时钟、随机数、进程环境变量、用户名、主机名；
- 读上一次生成的产物（`build/keel`、生成目录）反过来影响本次结果；
- 读网络；
- 依赖文件系统遍历顺序（必须先排序再处理）。

静态自检（写入 Verification）：

```text
rg -n "Instant\.now|LocalDateTime\.now|LocalDate\.now|System\.currentTimeMillis|Random\(|System\.getenv" generator --glob '!**/src/test/**' --glob '!**/build/**'
```

命中必须为 0（`keel-generator-cli` 里打印时间戳之类也禁止）。

## 7.2 产物树哈希

判据用"产物树哈希"而不是单个文件：

```text
treeHash(root) =
  manifest = 排序后的 "相对路径<TAB>sha256(内容)" 行，逐行以 \n 结尾
  hash     = sha256(manifest 的 UTF-8 字节)
```

规则：

- 相对路径统一 `/` 分隔；
- 只统计本次渲染写出的文件（`PipelineResult.writtenPaths`），不扫描无关文件；
- 空目录不参与；
- 换行统一 `\n`，不因平台变化。

同一个测试工具类 `TreeHash` 放在 `keel-generator-core` 的 test fixtures 或各模块共享的测试工具中，不允许两边各写一份实现。

## 7.3 可重放的前提边界

本 change 只保证"同一输入 → 同一输出"。**不保证跨版本可重放**——那需要 `keel.lock` 记录生成器坐标与模型 commit，属 C4。

# 8 Fixtures 与测试

## 8.1 新 fixture 工程

`generator/examples/parity/`（不是 Gradle 模块，只是测试素材）：

```text
parity/
├── keel.yaml
├── model/
│   └── _shared.model.yaml            # 最小模型，证明 model 段被读、被校验
├── design/
│   └── design.json                   # 现有 design-json 源的最小输入
├── codegen/
│   └── templates/                    # 覆盖模板（A13 用）：复制预设模板并加一行标记注释
├── expected-tree.sha256              # 无覆盖时的产物树哈希（A2/A3/A4）
└── expected-tree.override.sha256     # 带 codegen/templates 覆盖时的产物树哈希（A13）
```

`keel.yaml` 内容：

```yaml
project:
  basePackage: com.example.parity
  layout: single-module

model:
  dir: model
  include: ["*.model.yaml"]

sources:
  design-json:
    options:
      files: ["design/design.json"]

templates:
  preset: ddd-default
  conflictPolicy: skip
```

`expected-tree.sha256` 由第一次正确渲染产生后人工核对并提交；两个入口都必须命中它。

## 8.2 测试类与方法

| 验收 | 模块 | 类 | 方法 |
|---|---|---|---|
| A1 | config | `KeelConfigLoaderTest` | `parsesFullExampleIntoProjectConfig` |
| A5 | config | `KeelConfigLoaderTest` | `unknownKeyFails` / `duplicateKeyFails` / `typeMismatchFails` |
| A6 | config | `KeelConfigLoaderTest` | `missingFileFails` / `pathMustStayInsideProject` / `singleModuleRejectsModules` |
| A2 | cli | `CliRenderTest` | `rendersFixtureToExpectedTree` |
| A3 | cli | `CliDeterminismTest` | `secondRenderProducesIdenticalTree` |
| A4 | cli + plugin | `CliRenderTest` / `KeelGenerateParityTest` | `rendersFixtureToExpectedTree` / `keelGenerateMatchesExpectedTree` |
| A7 | plugin | `PluginSurfaceTest` | `noDslExtensionIsRegistered` |
| A8 | plugin | `PluginSurfaceTest` | `tasksAreNamedKeel` |
| A9 | renderer | `TemplateResourceTest` | `templatesLiveUnderKeelPrefix` |
| A10 | cli | `CliPluginLoadingTest` | `loadsPluginJars` / `duplicatePluginIdFails` |
| A11 | cli | `CliModelErrorTest` | `modelErrorExitsWithTwo` |
| A12 | cli | `CliExitCodeTest` | `successWritesSummaryOnly` / `internalErrorExitsOne` |
| A13 | config + cli + plugin | `TemplateOverrideTest` | `overrideDirsResolveAgainstProject` / `cliAndPluginMatchOverrideTree` |

## 8.3 断言约定

- A1 逐字段断言关键配置（`basePackage`、`layout`、`modules`、`sources` 键、`templates.preset`、`conflictPolicy`、`artifactLayout` 默认值），不比较 `ProjectConfig.toString()`。
- A2/A3/A4 全部用 §7.2 的 `treeHash`，不用逐文件 diff；`expected-tree.sha256` 是唯一期望来源。
- A3 额外断言两次渲染的 `writtenPaths` 集合相同且顺序稳定。
- A11 断言退出码 2、stderr 含 `文件:键路径` 形态，且 stdout 为空。
- A12 断言成功时 stderr 为空、退出码 0；内部错误用故意损坏的模板制造，退出码 1。
- 所有 CLI 测试走 `runCli(args): Int` 这个可测入口，`main` 只做 `exitProcess(runCli(args))`，保证测试不杀 JVM。

# 9 文档同步

| 文件 | 改动 |
|---|---|
| `docs/keel/keel-config-design.md`（新建） | `keel.yaml` 全部键、归属、默认值、错误、两种入口 |
| `docs/keel/keel-regeneration-design.md` | §7.1/§7.2 标注已实现；§7.3 标注推后 C4；流水线入口补 CLI 形态 |
| `docs/keel/keel-repo-reorg-plan.md` | §8 第 4、5 步标记完成；模块清单补两个新模块 |
| `docs/keel/keel-product-family-positioning.md` | 成员矩阵“生成器”交付形态写成 “CLI（主）+ Gradle 插件（壳）”；D-035/D-038 状态同步 |
| `docs/keel/keel-model-design.md` | 只在 `keel.yaml` 引用处补一句“其余段见配置设计” |

# Non-goals

- 不切换生成器的输入源：本 change 仍用现有 `sources:`（`design-json` / `db` / `enum-manifest` / `value-object-manifest` / `ir-analysis`）产生 CanonicalModel；**模型 → IR 的语义迁移不在本 change**（D7）。
- 不做 `keel.lock`、三方合并、`keel accept`（C4）。
- 不做 pipeline extension 的 Maven 坐标解析与发布（C4）。
- 不做 fat jar / shadow（D5）。
- 不做 `keel new` 与 `samples/`（重组方案第 6 步）。
- 不改 `cap4k.*` 运行时/分析器配置前缀（D8）。
- 不动 POC 工程（C8）。
- 不新增模型格式字段。
- 不重构 `DefaultPipelineRunner` 的内部结构，只抽出 Gradle 耦合的两处助手（D10）。

# Constraints

- CLI 与 Gradle 任务必须共用同一个渲染入口：允许新增 `KeelRenderer` 门面，不允许复制 `buildSourceRunner` 的组装逻辑。
- 配置只有一个来源：`keel.yaml`。插件不得再从 DSL 或 Gradle 属性注入任何生成配置（扩展 jar 列表除外）。
- 删除要彻底：DSL、任务旧名、旧输出目录、旧模板前缀都不留别名（D12）。
- 错误必须可定位：`[keel.yaml] <键路径>`，不允许“invalid config”这类文案。
- 所有新增依赖走 `libs.versions.toml`，不在模块里写死版本。

# Acceptance examples

- **A1** `keel.yaml` 全量示例（含 `project`/`modules`/`types`/`sources`/`generators`/`templates`/`artifactLayout`/`managedFields`/`model`）被解析成与期望逐字段一致的 `ProjectConfig`。
- **A2** `keel render --project <fixture> --out <tmp>` 退出码 0，产物树哈希等于 `expected-tree.sha256`。
- **A3** 同一 fixture 连续渲染两次（两个不同临时目录），产物树哈希相同，`writtenPaths` 集合与顺序完全一致。
- **A4** Gradle `keelGenerate` 在同一 fixture 上产出的文件树哈希等于 `expected-tree.sha256`，即与 CLI 逐字节一致。
- **A5** `keel.yaml` 出现未知键、同层重复键、类型不符时，抛 `CONFIG` 且消息含 `[keel.yaml] <键路径>`。
- **A6** `keel.yaml` 缺失、`modules` 用绝对路径或含 `..`、`layout: single-module` 却声明 `modules`，均报 `CONFIG`。
- **A7** 插件不再注册 `cap4k { }` extension：构建脚本写 `cap4k { }` 会因找不到方法而失败，插件不提供同名 extension。
- **A8** 公开任务名恰好是 `keelPlan` / `keelGenerate` / `keelGenerateSources` / `keelAnalysisPlan` / `keelAnalysisGenerate` / `keelAgentSnapshot`，`cap4k*` 任务不存在。
- **A9** 扩展模板资源前缀改为 `keel/`：`cap4k/` 不再被解析器使用、classpath 上不再有 `cap4k/` 资源；预设模板仍走 `presets/<preset>/`，该前缀不改名。
- **A10** `--plugin <jar>` 能装载一个 `PipelineExtensionProvider` 并生效；两个 jar 声明同一 provider id 时报错退出（退出码 2）。
- **A11** 模型侧错误（如切片重复定义）经 CLI 透出为退出码 2，stderr 含来源文件与键路径，stdout 为空。
- **A12** 成功时退出码 0 且 stderr 为空、stdout 只有一行摘要；模板损坏等内部错误退出码 1 且打印异常摘要。
- **A13** 客户自定义模板在两个入口都生效：fixture 的 `codegen/templates/` 下放一个与预设同名的覆盖模板后，`keel render` 与 `keelGenerate` 的产物树哈希都等于 `expected-tree.override.sha256`，且该哈希与不带覆盖的 `expected-tree.sha256` 不同。

# Decisions

- **D1 `keel.yaml` 是唯一配置源，删除 `cap4k { }`。** 配置只有一处，插件与 CLI 都从同一文件构造 `ProjectConfig`；不留 DSL 空壳、不做“DSL 覆盖 YAML”的第二优先级。
- **D2 `keel.yaml` 是 `ProjectConfig` 的一对一投影。** 段名与字段名同形（camelCase），未写的取默认值，不发明新配置概念。这样 CLI 与插件不可能对同一字段有两种解释。
- **D3 一个键只有一个解释方。** `model:` 归 `keel-model-loader`，其余归 `keel-generator-config`；互不校验对方的键，避免两套 schema 打架。
- **D4 CLI 是主入口，Gradle 插件是薄壳。** 两者共用一个渲染门面（内部仍是 `DefaultPipelineRunner`），插件只做“读 YAML + 解析扩展 jar + 注册任务”。
- **D5 分发形态用 `application` + `installDist`，不做 fat jar。** Gradle 9.6.1 下 shadow 只有 9.x，多一个版本风险；C4 的重放走 Maven 坐标，distribution 已足够表达“任意版本可跑”。
- **D6 扩展装载只认本地 jar。** CLI 用 `--plugin`，插件用 `keelPipeline` 配置；两边都归约成 `List<File>` 交给同一个 `ServiceLoader` 装载器。坐标解析与发布推 C4。
- **D7 本 change 不切换生成器的输入源。** 仍走现有 `sources:`（design-json / db / enum-manifest / value-object-manifest / ir-analysis）。模型 → IR 是语义迁移，混进入口改造会让“两入口字节一致”这个判据无法归因。
- **D8 改名只覆盖生成器表面。** 插件 id、任务名、输出目录、模板资源前缀、扩展配置名；`cap4k.*` 运行时与分析器前缀不动，留给 C7 或单独扫尾。
- **D9 确定性用产物树哈希判定。** 同一工具类实现 `treeHash(root, writtenPaths)`；两入口一致与两次渲染一致都用它，避免“逐文件 diff”在不同平台上抖动。
- **D10 只抽两处 Gradle 耦合，不重构 runner。** `rebaseGeneratedSourcePlanItem` 与 `withValueObjectManifestSourceConfig` 下沉为 Path 版本；`DefaultPipelineRunner` 的构造与执行顺序保持不变。
- **D11 退出码固定三档。** 0 成功、2 配置/模型错误、1 内部错误；不允许异常吞成 0，也不允许成功时往 stderr 写东西。
- **D12 旧表面不留别名。** 旧任务名、旧 DSL、旧输出目录、旧模板前缀一律删除；不做 `cap4kPlan` → `keelPlan` 的转发任务。
- **D13 模板覆盖目录按项目根解析。** `templates.overrideDirs` 在构造 `ProjectConfig` 时解析成绝对路径；解析器不再依赖进程工作目录。现有 `File(dir, templateId)` 的隐性 CWD 依赖是本 change 要消除的缺陷，不是兼容负担。

# Verification

```powershell
./gradlew :generator:keel-generator-config:test :generator:keel-generator-cli:test :generator:keel-generator-gradle-plugin:test
./gradlew check
```

补充自检：

- `rg -n "cap4k" generator --glob '!**/build/**' --glob '!**/src/test/**'` 只允许命中 D8 的“不动”清单（运行时/分析器字符串）；生成器入口表面必须零命中。
- `rg -n "Instant\.now|LocalDateTime\.now|System\.currentTimeMillis|Random\(|System\.getenv" generator --glob '!**/src/test/**' --glob '!**/build/**'` 必须 0 命中。
- `rg -n "fun main" generator/keel-generator-cli/src/main` 只命中 `Main.kt`，且 `exitProcess` 只出现在 `main` 里。
- `rg -n "keelPlan|keelGenerate|keelGenerateSources|keelAnalysisPlan|keelAnalysisGenerate|keelAgentSnapshot" generator/keel-generator-api/src/main` 六个常量齐全。
- `git status` 中两个新模块下不应出现 `build/` 产物。

# Known pitfalls

- **功能测试 fixture 是最大机械工作量。** `generator/keel-generator-gradle-plugin/src/test/resources/functional/**` 下大量样例用 `cap4k { }` 配置；删 DSL 后这些 build 脚本要改成写 `keel.yaml`。改写时保持每个 fixture 的语义不变，不要顺手改期望产物。
- **插件 marker 改名会连带改 `apply plugin` 字符串**（功能测试与 README 都有），漏一处就是 NoSuchPlugin。
- **模板资源前缀改名要同时改 `PresetTemplateResolver` 的 `cap4k/<templateId>` 常量与资源目录**，只改一边会导致所有模板解析失败。
- **`rebaseGeneratedSourcePlanItem` 依赖 Gradle `Project`**，下沉时用 `rootDir: Path` 重写；CLI 与 Gradle 必须用同一套相对路径规则，否则 A4 永远对不上。
- **`withValueObjectManifestSourceConfig` 把相对路径解析成绝对路径**，Path 版本要按 `projectDir.resolve(path)` 且不允许越界。
- **Gradle 9.6.1 的 configuration cache**：任务里不要捕获 `Project` 引用；现有代码已有此约束，退壳时别新引入。
- **`build/generated/keel` 改名要同步 sourceSet 注册**（`srcDir`），只改字符串会导致生成代码不参与编译。
- **CLI 里 `System.exit` 只能出现在 `main`**；`runCli` 必须返回 Int，否则测试进程会被杀掉。
- **`keel.yaml` 会被读两次**（config 跳读 `model`、loader 读 `model`），用一次性读入的字节/树分发，避免两次读到不同内容。
- **`sources` / `generators` 的 options 是 `Map<String, Any?>`**，YAML 标量要保留整数/布尔类型，不要全部转成字符串，否则 provider 的 `options["x"] as Int` 会崩。

# Execution order

1. `settings.gradle.kts` 加两个 include；`libs.versions.toml` 若需要新增依赖（YAML/JSON 复用 C2 已加的条目，不新增）。
2. 建 `keel-generator-config`：YAML 读入（严格重复键）→ 段校验 → `ProjectConfig` 构造 → 测试。
3. 在 `keel-generator-core` 抽 Path 版助手与 `KeelRenderer` 门面（Gradle 与 CLI 共用）。
4. 建 `keel-generator-cli`：`runCli` + `main` + `installDist` 配置 + 退出码 + 测试。
5. 插件退壳：删 extension/factory，改读 `keel.yaml`，任务与输出目录改名，扩展走 `keelPipeline` 配置。
6. 模板资源前缀 `cap4k/` → `keel/`，同步 `PresetTemplateResolver`。
7. 造 `generator/examples/parity/` fixture，跑出 `expected-tree.sha256` 并人工核对。
8. 改写功能测试 fixture 的构建脚本（`cap4k { }` → `keel.yaml`），跑通插件测试。
9. 跑 §Verification，全绿。
10. 按 §9 同步文档。

# Open questions

无。