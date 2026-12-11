# Keel 配置设计（keel.yaml）

> 状态：C4 已实现，2026-12-11。`sources` 已删除；`analysis` / `database` / `regeneration` 已加入。
> 定位见 [keel-product-family-positioning.md](./keel-product-family-positioning.md)，生成器与 CLI 形态见 [keel-regeneration-design.md](./keel-regeneration-design.md)。
> 本文只回答一个问题：`keel.yaml` 写什么、谁解释、默认值是什么、错了报什么。

## 1. 唯一配置源

- 固定路径 `<projectDir>/keel.yaml`，没有第二个候选位置，不支持拆分文件。
- 一次读取、一次解析：同一条命令（CLI 或 Gradle 任务）只读一次文件，解析出的 YAML 树同时供 `keel-generator-config` 与 `keel-model-loader` 使用。
- YAML 1.2 core schema；同层重复键必须报错（`STRICT_DUPLICATE_DETECTION`）。隐式类型按 core schema 取值：只有 `true`/`false` 是布尔，`yes`/`on`/`off`/`no` 保持字符串。
- 只允许单个文档；出现第二个 `---` 文档即报错。
- 未知键一律报错，不静默忽略；唯一例外是 `model:` 子树，它只由 `keel-model-loader` 解释。
- 不读环境变量决定生成行为；所有输入来自参数或本文件。

## 2. 段与解释方

规则只有一条：**一个键只有一个解释方。**

| 段 | 解释方 | 说明 |
|---|---|---|
| `project` | `keel-generator-config` | 技术坐标：`basePackage`、`layout` |
| `modules` | `keel-generator-config` | 模块角色 → 仓库相对路径 |
| `types` | `keel-generator-config` | 类型注册表与清单文件 |
| `analysis` | `keel-generator-config` | 分析通道的 IR 目录（不属于生成输入） |
| `database` | `keel-generator-config` | 物理库方言，只影响软删除 SQL 等运行时片段 |
| `regeneration` | `keel-generator-config` | `lockFile` 与历史生成器目录 |
| `generators` | `keel-generator-config` | 生成器 id → options |
| `templates` | `keel-generator-config` | 预设、覆盖目录、冲突策略 |
| `artifactLayout` | `keel-generator-config` | 产物路径规则（只写需要覆盖的键） |
| `managedFields` | `keel-generator-config` | 标识默认策略、按列策略 |
| `model` | `keel-model-loader` | `dir` 与 `include` |

`keel-generator-config` 解析时跳过 `model` 子树，不校验它的内容；`keel-model-loader` 只读 `model` 子树。两边各自对自己负责的键报未知键错误。

## 3. 完整形状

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
  endpoint-client: endpoint-client       # endpoint-rpc 时使用

model:                                   # 本段由 keel-model-loader 解释
  dir: model
  include: ["*.model.yaml"]

types:
  registry:                              # 内联类型注册表
    Money:
      fqn: java.math.BigDecimal
      converter: { kind: nested }        # none | nested | explicit
  registryFile: ""                       # 相对项目根；与 registry 合并，名字不得重复
  enumManifests: []                      # 相对项目根的清单路径
  valueObjectManifests: []

analysis:                                # 分析通道输入；模型是唯一生成输入
  inputDirs: []                          # 相对项目根，构造配置时解析成绝对路径

database:
  dialect: h2                            # h2 | mysql | mariadb | postgresql，默认 h2

regeneration:
  lockFile: keel.lock                    # 项目根相对路径
  generatorHome: null                    # 历史生成器目录；缺省 ~/.keel/generators

generators: {}                           # id -> { options: {...} }

templates:
  preset: ddd-default                    # 默认 ddd-default
  overrideDirs: []                       # 相对项目根；构造配置时解析为绝对路径
  conflictPolicy: skip                   # skip | overwrite | fail，大小写不敏感
  templateConflictPolicies: {}           # templateId -> 策略

artifactLayout: {}                       # 只写需要覆盖的键，其余取默认值
managedFields:
  identifierDefaultPolicy: identifier.uuid7
  columnPolicyDefaults: {}               # 列名 -> 策略键
```

## 4. 段内规则

### 4.1 project 与 modules

- `project.basePackage` 必填，且必须是合法的 Kotlin 包片段。
- `layout: multi-module` 时 `modules` 至少声明一个角色；`layout: single-module` 时 `modules` 必须为空或省略。
- 模块值是仓库相对路径，统一用 `/`；不允许绝对路径（含 Windows 盘符相对路径 `C:outside` 与 `C:`），不允许 `..`，不允许空段。
- 模块角色不设封闭枚举：`contract` / `domain` / `application` / `adapter` / `start` / `project` / `endpoint-client` 是当前生成器认识的集合，其它角色会被原样保存但不参与生成。

### 4.2 types

- `types.registry.<name>` 的类型名必须是简单名（不含 `.`），不得覆盖 Kotlin 内建类型。
- `converter.kind: none` 与 `nested` 不接受 `fqn`；`explicit` 必须给 `fqn`。
- `registryFile` 是项目相对路径，读取 JSON 对象；与内联 `registry` 同名即报错。注册表文件保留既有 `converter: false | "nested" | "<Fqn>"` 形状，同时接受本文的对象形状。
- `enumManifests` 与 `valueObjectManifests` 是项目相对路径列表；运行时分别接到 `enum-manifest` / `value-object-manifest` Provider。

### 4.3 analysis / database / regeneration / generators

- `analysis.inputDirs` 是分析通道的 IR 目录列表，按项目根解析成绝对路径；解析出的 `analysis.projectDir` 恒为项目根。它只供分析通道使用，**不是生成输入**。
- `database.dialect` 只允许 `h2 | mysql | mariadb | postgresql`，缺省 `h2`。它决定软删除等运行时 SQL 片段的标识符引用与类型转换，不进入模型。
- `regeneration.lockFile` 是项目根相对路径，缺省 `keel.lock`；`regeneration.generatorHome` 是历史生成器目录，缺省 `~/.keel/generators`，相对值按项目根解析。
- `generators` 的键是 Provider id；值只允许 `options` 一个键。
- `options` 是 `Map<String, Any?>`：YAML 标量保留类型（字符串、布尔、整数、浮点），数组保留列表，映射保留嵌套映射；不统一转成字符串。
- 项目相对路径在进入 Provider 前由共享层按 `projectDir` 解析成绝对路径，因此 CLI 与 Gradle 得到同一组输入。
- Provider 自己解释 options 的语义；`keel-generator-config` 不做第二次解释。
- 写 `sources:` 一律报 `CONFIG`：模型是唯一声明输入，不存在第二个生成源。

### 4.4 templates

- `overrideDirs` 是项目相对路径，**构造 `ProjectConfig` 时就解析成绝对路径**，模板解析器不再依赖进程工作目录。
- `conflictPolicy` 与 `templateConflictPolicies` 的值是 `skip | overwrite | fail`。
- 预设模板仍从 `presets/<preset>/` 读取；扩展模板从 jar 内的 `keel/<templateId>` 读取。

### 4.5 artifactLayout 与 managedFields

- `artifactLayout` 的键名与 `ArtifactLayoutConfig` 字段同名，值形状与该字段的 data class 相同：
  - `PackageLayout`：`packageRoot`、`packageSuffix`、`defaultPackage`
  - `OutputRootLayout`：`outputRoot`
  - `ArtifactLayoutRule`：`id`
- 未写的键取 `ProjectConfig` 默认值；默认值唯一来源是 API 的 data class，不在 YAML 侧复制一份。
- `managedFields.identifierDefaultPolicy` 默认 `identifier.uuid7`；`snowflake` 已被移除，出现即报错。
- `managedFields.columnPolicyDefaults` 的列名不区分大小写地判重。

### 4.6 model

`model:` 的键集、切片发现和装配语义见 [keel-model-design.md](./keel-model-design.md) §7；配置侧只保证把同一棵 YAML 树原样交给 `keel-model-loader`。

## 5. 错误

统一格式：

```text
[keel.yaml] <键路径>: <期望>；实际 <实际>
```

| 场景 | 结果 |
|---|---|
| 文件不存在、YAML 语法错误、重复键、多文档 | `CONFIG` |
| 未知键、类型不符、必填缺失、绝对路径/`..`/盘符相对路径、`single-module` 却声明 `modules` | `CONFIG` |
| `model:` 子树错误 | `keel-model-loader` 自己的 `ModelException`（`CONFIG` / `MODEL_SHAPE` / …），CLI 原样透出 |

## 6. 两个入口

| 入口 | 配置读取 | 渲染 |
|---|---|---|
| `keel render --project <dir> [--out <dir>] [--plugin <jar>]... [--verbose]` | 一次读 `keel.yaml` | `KeelRenderer` → 共享 `KeelRunnerAssembly` → `DefaultPipelineRunner` |
| Gradle `keelGenerate` / `keelGenerateSources` / `keelPlan` / `keelAnalysis*` / `keelAgentSnapshot` | 每个任务读一次 `keel.yaml` | 共享 `KeelRunnerAssembly` → 同一个 `DefaultPipelineRunner` |

等价性：`keel render --project <dir>`（不传 `--out`）与 `./gradlew keelGenerate` 产出同一批文件、同样内容；差异只允许出现在 Gradle 自己的任务日志与 `build/` 元数据。

退出码固定五档：`0` 成功、`2` 配置/模型/插件装载错误、`3` 冲突或未受管路径、`4` 前置条件不满足或生成器版本不可用、`1` 内部错误。成功时 stderr 为空，stdout 只写一行摘要（`--verbose` 时加 plan 明细）。

## 7. 边界

- `keel.lock`、三方合并与 `keel accept` 见 [keel-regeneration-design.md](./keel-regeneration-design.md)。
- 不定义 pipeline extension 的 Maven 坐标；当前扩展只认本地 jar（CLI `--plugin`，Gradle `keelPipeline`）。
- 不定义 `keel new` 或 `samples/`；项目初始化属于后续 change。
