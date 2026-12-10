# Keel 仓库重组方案（方案 A）

> 状态：已选定方案 A。目录重组（第 1、2 步）已落地；配置外置与 CLI（第 4、5 步）已实现（C3）；其余步骤未实施。
> 定位见 [keel-product-family-positioning.md](./keel-product-family-positioning.md)，生成器机制见 [keel-regeneration-design.md](./keel-regeneration-design.md)。
> 本文只回答一个问题：三个仓怎么变成两个仓、模块怎么落位、按什么顺序动。

## 1. 结论

**两个仓：`keel` 承载核心一致性域，`only-engine` 承载配套层。`cap4k-template` 消解为 `keel new` 的输出，不再独立存在。**

依据：核心一致性域的五件（skill、生成器、运行时、契约、分析器）共享同一份模型，改模型格式必须同时改它们，分仓就要维护五套版本号——现在的 `2.0.1` 与 `0.6.0-dev` 断层就是分仓的必然结果。配套层不共享模型，必须能独立发布。

`cap4k-template` 全文只有 12 个文件（4 个 `build.gradle.kts`、一个 `DemoApplication.kt`、一个 `application.yml`、一个测试、wrapper、README），没有业务逻辑。它不是成员，是生成器的输出。

## 2. 两仓职责与依赖方向

| 仓 | 职责 | 依赖 |
|---|---|---|
| `keel` | 模型、生成器、运行时、契约、分析器、skill | 只依赖第三方库 |
| `only-engine` | 通用 Spring Web 能力 | 可依赖 `keel` 的扩展 API；**不得反向** |

铁律：**依赖只能单向 `only-engine → keel`。** 反向一次，配套层就变成核心域的必需项，"可独立演进"当场失效。

约束落地方式：只在 `only-engine` 的 addon 模块声明 keel 依赖；其余 `engine-*` 模块一律不许出现 `com.only4.keel` 坐标，用构建检查兜住。

## 3. keel 仓模块布局

按成员分目录，Gradle 用路径 include（`include("runtime:core")` → `:runtime:core`）。

| 目录 | 新模块 | 现名 |
|---|---|---|
| `model/` | `keel-model-schema` | 新增（模型 JSON Schema） |
| | `keel-model-loader` | 新增（装配：对象原子/唯一 + 跨文件引用 + 冲突报错） |
| | `keel-model-view` | 新增（模型 → DDL） |
| `generator/` | `keel-generator-api` | `cap4k-plugin-pipeline-api` |
| | `keel-generator-core` | `cap4k-plugin-pipeline-core` |
| | `keel-generator-json` | `cap4k-plugin-pipeline-json` |
| | `keel-generator-agent` | `cap4k-plugin-pipeline-agent` |
| | `keel-generator-renderer-api` | `cap4k-plugin-pipeline-renderer-api` |
| | `keel-generator-renderer-pebble` | `cap4k-plugin-pipeline-renderer-pebble` |
| | `keel-generator-config` | 新增（`keel.yaml` → `ProjectConfig`） |
| | `keel-generator-cli` | 新增（D-035 的主入口） |
| | `keel-generator-gradle-plugin` | `cap4k-plugin-pipeline-gradle`（降为壳） |
| `generator/source/` | `keel-generator-source-design-json` | `cap4k-plugin-pipeline-source-design-json` |
| | `keel-generator-source-db` | `cap4k-plugin-pipeline-source-db` |
| | `keel-generator-source-enum-manifest` | `cap4k-plugin-pipeline-source-enum-manifest` |
| | `keel-generator-source-value-object-manifest` | `cap4k-plugin-pipeline-source-value-object-manifest` |
| | `keel-generator-source-ir-analysis` | `cap4k-plugin-pipeline-source-ir-analysis` |
| `generator/plan/` | `keel-generator-plan-common` | `cap4k-plugin-pipeline-generator-common` |
| | `keel-generator-plan-design` | `cap4k-plugin-pipeline-generator-design` |
| | `keel-generator-plan-types` | `cap4k-plugin-pipeline-generator-types` |
| | `keel-generator-plan-aggregate` | `cap4k-plugin-pipeline-generator-aggregate` |
| `generator/diagram/` | `keel-generator-diagram` | `cap4k-plugin-pipeline-generator-flow` |
| | —（取消） | `cap4k-plugin-pipeline-generator-drawing-board` |
| `generator/addons/` | `keel-addon-validator-annotation` | 从 `engine-cap4k-addon` 上收（见 §5） |
| `runtime/` | `keel-runtime-core` | `ddd-core` |
| | `keel-runtime-endpoint-http` | `ddd-endpoint-http` |
| | `keel-runtime-endpoint-rpc` | `ddd-endpoint-rpc` |
| | `keel-runtime-endpoint-rpc-http` | `ddd-endpoint-rpc-http` |
| | `keel-runtime-application-command-jpa` | `ddd-application-command-jpa` |
| | `keel-runtime-domain-event-jpa` | `ddd-domain-event-jpa` |
| | `keel-runtime-domain-repo-jpa` | `ddd-domain-repo-jpa` |
| | `keel-runtime-integration-event-http` | `ddd-integration-event-http` |
| | `keel-runtime-integration-event-rabbitmq` | `ddd-integration-event-rabbitmq` |
| | `keel-runtime-integration-event-rocketmq` | `ddd-integration-event-rocketmq` |
| `runtime/starters/` | 9 个 `keel-runtime-*-starter` | `cap4k-ddd-*-starter` |
| `contract/` | `keel-contract-api` | `cap4k-contract-api` |
| `analyzer/` | `keel-analyzer-metadata` | `cap4k-analysis-metadata` |
| | `keel-analyzer-core` | `cap4k-plugin-code-analysis-core` |
| | `keel-analyzer-compiler` | `cap4k-plugin-code-analysis-compiler` |
| `skill/` | 非 Gradle 模块，随仓发布 | `cap4k/skills` |
| `samples/` | 可选：`keel new` 生成的可编译样例 | 取代 `cap4k-template` |

合计 41 个现有模块：40 个有归属，1 个取消（drawing board，职责并入图视图与模型）；另加 5 个新增（`model/*` 三个 + `generator-config` + `generator-cli`）。

## 4. only-engine 布局与边界

保持独立仓、独立版本。改动只有两处：

| 现在 | 之后 |
|---|---|
| `engine-cap4k-addon`（validator + enum-translation） | 拆分，只留 `engine-keel-addon`（enum-translation） |
| 包名 `com.only.engine.cap4k.addon` | `com.only.engine.keel.addon` |

其余 15 个模块不动。**它们不许出现任何 keel 坐标。**

## 5. addon 拆分

判定规则：**按"生成物引用了谁的 API"归属，不按"谁在用"归属。**

| 部分 | 生成物引用 | 归属 |
|---|---|---|
| validator 注解生成 | `jakarta.validation.*`（第三方标准） | **keel**：通用能力 |
| enum 翻译实现 | `com.only.engine.translation.*` | **only-engine**：它生成的是自己的实现 |

证据：`validator.kt.peb` 里零个 only-engine 类型；`enum_translation.kt.peb` import 了三个 `com.only.engine.translation.*`。

上收 validator 后删掉 `SimpleJsonParser`（400 行手写 JSON 解析），改用 `keel-generator-json`。

配套层仍可发布扩展件，但扩展件是挂在边界上的插件：只依赖扩展 API（`compileOnly`）、不被反向依赖、用户显式装配才生效。

## 6. template 处置

删仓。能力迁到 `keel new`：

- 输入：项目名、basePackage、模块清单、是否启用 only-engine 能力；
- 输出：`keel.yaml` + 四个空模块 + wrapper，等价于现有 template 的 12 个文件；
- 保留一个生成结果作 `samples/`，在 CI 里重新生成并编译，作为冒烟。

删仓后 **Q2「主版本号如何与 template 对齐」自动消失**。

## 7. 版本与发布

| 仓 | 版本策略 |
|---|---|
| `keel` | 全部模块同一个版本，发一个 BOM；CLI 与 Gradle 插件同版本号 |
| `only-engine` | 独立版本；addon 声明兼容的 `keel-generator-api` 区间 |

`keel.lock` 里记录的生成器坐标（`com.only4.keel:keel-generator-cli:<version>`）必须能在私服解析，这是 Base 可重放的前提（D-030、D-035）。

## 8. 迁移顺序

每步都能独立验收，失败可停在原地。

| 步 | 动作 | 判据 |
|---|---|---|
| 1 | **目录分组**：移动模块到 `runtime/` `generator/` 等目录，只改 Gradle include 路径，包名不动 | 全量构建通过，产物坐标不变 |
| 2 | **改名**：groupId → `com.only4.keel`，包名、artifactId、模块名一次到位，不留别名 | 全量构建通过，无 `cap4k` 残留坐标 |
| 3 | **拆 addon**：validator 上收，enum-translation 留 only-engine | 两边各自构建通过；POC 生成结果与拆分前一致 |
| 4 | **配置外置**：`cap4k {}` DSL → `keel.yaml`，DSL 退化为读 YAML（已实现，C3） | 同一项目两种入口产出字节一致 |
| 5 | **拆 CLI**：`keel render` 独立可执行（已实现，C3） | 任意历史版本 `java -jar` 可渲染 |
| 6 | **删 template**：能力迁到 `keel new`，加 `samples/` 冒烟 | `keel new` 产出的工程可编译 |
| 7 | **迁移 POC**：改用新坐标与新目录，验证跑通 | 生成 + 合并 + 测试通过 |

顺序理由：1、2 是纯机械搬运，先把"屋子"整理干净，后续每一步都在干净地基上做；3 到 6 是功能改造，依赖 1、2 的命名与分组；7 是首个真实使用方验证。

## 9. 完成判据

- 三个仓变成两个，`cap4k` 这个名字在代码、坐标、模块名、文档里零残留。
- `keel` 全量构建通过，产出一个 BOM。
- `only-engine` 除 addon 外无任何 keel 坐标，且 addon 是可选装配。
- `keel new` 能产出可编译工程，CI 冒烟通过。
- POC 迁移后生成结果与迁移前等价（除坐标与目录差异）。

## 10. 不做

- 不做旧坐标兼容层、不保留 `cap4k-*` 别名（D-012）。
- 不保留 `cap4k-template` 仓作为"历史参考"。
- 不把 only-engine 并进 keel。
- 不在重组同批做模型格式（B 方案）的落地——那是功能开发，排在重组之后。

