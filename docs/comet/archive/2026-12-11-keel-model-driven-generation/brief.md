# 目标

让模型真正成为生成器的声明输入，并让“模型改了 → 再生成”这件事可重放、可解释、不吞手写逻辑。

四条结果：

1. **模型驱动生成。** `design.json` 与 `sources.db` 不再参与生成；`model/` 装配出的完整模型是唯一声明源，聚合、实体、仓储、操作、入口、事件、类型全部由它投影。
2. **`keel.lock` 是可重放证据。** 只记模型 commit、规范化模型摘要、配置摘要、生成器版本和产物指纹，不存 Base 文件树。
3. **再生成走同文件三方合并。** Base 用旧模型 commit + 旧生成器版本重渲染，合并用 `git merge-file --diff3`，冲突保留为 git 标记，`keel accept` 在零冲突后推进 lock。
4. **POC 棕地干跑。** `qifu-website-demand-cap4k-poc` 换成 `keel.yaml` + `model/`，业务源码一行不改；首次运行“收养”现有文件，之后改模型一个字段重跑，手写逻辑不丢、无冲突标记、编译通过。

本 change 结束后，一个项目只有一个声明面（模型），一个实现载体（代码），一份对齐证据（lock）。`design.json` 不再是任何生成路径的输入。

# Scope

## Directory structure

### Created

| 模块 / 路径 | 职责 |
|---|---|
| `generator/source/keel-generator-source-model` | 模型 → 现有 IR 的投影：`ModelDesignSourceProvider`（操作/入口/事件/类型 → `DesignSpecSnapshot`）、`ModelSchemaSourceProvider`（聚合 → `DbSchemaSnapshot`）、`ModelProjection`（共享投影逻辑）、`ModelTypeMapping`（keel 标量 → JDBC/Kotlin 类型、`managed` → 列策略） |
| `generator/keel-generator-core/src/main/kotlin/com/only4/keel/plugin/pipeline/core/regeneration/` | `KeelLock`、`KeelLockCodec`、`ConfigDigest`、`ModelDigest`、`BaselineRenderer`（git archive + 指定版本生成器）、`RegenerationPlanner`（六类分类）、`ThreeWayMerger`（git merge-file 封装）、`ConflictMarkerScanner`、`ArtifactOwnership`、`UpdateOutcome` |
| `generator/keel-generator-cli/src/main/kotlin/com/only4/keel/cli/UpdateCommand.kt` | `keel update`：预检、重放 Base、分类、合并、写盘、推进或停止 |
| `generator/keel-generator-cli/src/main/kotlin/com/only4/keel/cli/AcceptCommand.kt` | `keel accept`：冲突标记检查、推进 lock |
| `generator/keel-generator-renderer-pebble/src/main/resources/presets/ddd-default/design/endpoint_handler.kt.peb` | EndpointHandler 骨架模板（http / rpc） |
| `generator/plan/keel-generator-plan-design/.../DesignEndpointHandlerArtifactPlanner.kt` | 入口 → `<Name>EndpointHandler` 产物 |
| `generator/examples/regeneration/` | 再生成 fixture：模型切片、模板覆盖、可重复 git 仓库脚本、期望树哈希 |
| `docs/keel/keel-lock-design.md` | `keel.lock` 字段、退出码、收养语义、六类分类表 |

### Modified

| 路径 | 改动 |
|---|---|
| `model/keel-model-schema/src/main/resources/keel/model/model.schema.json` | `operations.*.paging`（boolean，仅 query）、`endpoints.*.context`（http/rpc 必填）、`endpoints.*.description` |
| `model/keel-model-loader/...` | 解析并规范化上述三个键；`endpoints.*.context` 参与引用与落点校验 |
| `model/keel-model-view/.../DdlRenderer.kt` | 只读新键不参与 DDL（回归不改输出） |
| `generator/keel-generator-api/.../PipelineModels.kt` | `ArtifactPlanItem.ownership: ArtifactOwnership = SHARED`；`ArtifactOwnership` 枚举 |
| `generator/keel-generator-api/.../ProjectConfig.kt` | 删除 `sources` 字段；新增 `regeneration { lockFile, generatorHome }` 默认值 |
| `generator/keel-generator-config/.../KeelConfigLoader.kt` | 拒绝 `sources` 键（未知键报 `CONFIG`）；解析 `regeneration` 段 |
| `generator/keel-generator-core/.../KeelPipeline.kt` | 内置源只剩模型源；`KeelRenderer` 内加载模型并传给模型源 |
| `generator/keel-generator-core/.../KeelRenderer`（同文件） | 新增 `update()` / `accept()` 门面，`render()` 保持纯函数、不读写 lock |
| `generator/keel-generator-cli/.../KeelCli.kt` | 新增 `update` / `accept` 子命令与退出码 3/4；`render` 行为不变 |
| `generator/plan/**` 各 planner | 纯投影产物标 `OWNED`（contract endpoint DTO、Cmd/Qry/Capability 载荷）；其余保持 `SHARED` |
| `generator/keel-generator-gradle-plugin/**` | `keelUpdate` / `keelAccept` 任务（薄壳，调同一门面）；`keelPipeline` 配置不变 |
| `settings.gradle.kts` | 删两个源模块，增 `generator:source:keel-generator-source-model` |
| `generator/keel-generator-core/build.gradle.kts` | 加 `model:keel-model-loader`、`generator:source:keel-generator-source-model`；去掉 design-json / db |
| `generator/keel-generator-cli/build.gradle.kts` | 加 `model:keel-model-loader` |
| `generator/examples/parity/**` | `keel.yaml` 去掉 `sources`；期望树按模型投影重算 |
| `docs/keel/keel-regeneration-design.md` | 标记 lock / 合并 / accept 已实现；补退出码与收养语义 |
| `docs/keel/keel-config-design.md` | 删除 `sources` 段，补 `regeneration` 段 |
| `docs/keel/keel-model-design.md` | 补 `paging`、`endpoints.context`、`endpoints.description` |
| `docs/keel/keel-product-family-positioning.md` | C4 状态与决策行同步 |

### Deleted

| 路径 | 原因 |
|---|---|
| `generator/source/keel-generator-source-design-json/` | 模型成为唯一声明输入，design.json 不再有生成入口 |
| `generator/source/keel-generator-source-db/` | 聚合由模型声明，数据库不再是声明源 |

### Not created

- 不建 `keel new` / archetype / `samples/`（C4.5）。
- 不建分析器 `verify` / `observe` / 证据包（C5、C5.5）。
- 不建 CST/语法树合并（D-025，C4 只用行级 `diff3`）。
- 不建 Maven 坐标发布或 fat jar；生成器版本从本地 store 解析。
- 不建模型编辑器、可视化、import 工具。

## Source coverage

来源：用户提供的 C4 交接摘要（§1–§9）+ 仓库设计文档。覆盖边界是“C4 交付”，C5/C5.5/C7/C8 的内容只作为边界与非目标。

| 来源 | 需要保留的内容 | 本 brief 位置 | 验收 | 状态 |
|---|---|---|---|---|
| 交接 §2.1–§2.3 | Keel 是 AI native 交付体系；模型是声明唯一真相；分析器不产模型 | Outcome、§3、§12 D1 | A1、A2 | covered |
| 交接 §2.4–§2.5 | 证据三层与生成器两类 | §10 非目标、§12 D2 | — | background |
| 交接 §2.6 | 依赖选型不进模型/keel.yaml | §10 非目标、§12 D3 | A1 | covered |
| 交接 §2.7 | 证据包 AI 优先 | §10 非目标（C5.5） | — | non-goal |
| 交接 §2.8 | 已发布生成器版本不删除，Base 可按版本重建 | §4.2、§5 | A13 | covered |
| 交接 §3.3 | CLI 加载模型但结果未传 renderer；生成仍读 design.json | §3、§12 D4 | A1、A2 | covered |
| 交接 §4.1 | 模型驱动生成 + lock + 合并 + accept + EndpointHandler + POC 干跑 | Outcome、§13 | A1–A22 | covered |
| 交接 §4.2 | C4 不做 C4.5/C5/C5.5/C7/C8/import/CST/发布 | §10 | — | non-goal |
| 交接 §4.3 | 改字段重跑逻辑不丢；冲突保留；lock 零冲突推进；Handler 不绑 operation；模板覆盖不回归；渲染确定性不回归；POC 编译 | §5、§6、§7、§13 | A3、A4、A6–A12、A19 | covered |
| 交接 §4.5 | POC 只有 design.json，无 model/ | §9 | A19、A20 | covered |
| 交接 §6.2 | 干跑模型放哪、design-json 去留、lock outputs、六类分类、Handler 粒度 | §4、§9、§12 D21/D22 | A5、A13、A15 | covered（按 PRD 收敛，见 §17） |
| `keel-regeneration-design.md` §2–§7 | owned/shared、Base 来源、lock 字段、update 流程、六类、accept、三种生成后状态 | §3–§8、§12 | A5–A18 | covered |
| `keel-model-design.md` §2–§5 | 七键、对象原子/唯一、规范化、逻辑身份 | §3、§4.2 | A2、A14 | covered |
| PRD D-022 ~ D-049、D-054 ~ D-058 | 生成路径、lock、merge-file、CLI、无兼容、核验范围 | §12 | 全部 | covered |

# 3 模型 → IR 投影

生成器不重写装配，也不让模板层认识 `KeelModel`。模型先投影到现有 IR，再走原有 `DefaultCanonicalAssembler` 与 planner：

```text
keel.yaml + model/*.model.yaml
        │  KeelModelLoader（已有）
        ▼
     KeelModel
        │  ModelProjection（本 change）
        ├── DesignSpecSnapshot  ← 操作 / 入口 / 事件 / 类型
        └── DbSchemaSnapshot    ← 聚合 → 表 / 列 / 主键 / 唯一 / 外键 / 索引
                 │  DefaultCanonicalAssembler（不改）
                 ▼
            CanonicalModel → planner → 模板
```

## 3.1 投影规则

| 模型 | IR | 说明 |
|---|---|---|
| `aggregates.<A>` | `DbTableSnapshot` | `table` 为表名；`fields` 保序；`id` 是主键；`references` → 外键 + 引用语义；`unique` / `indexes` 原样映射；`managed` → `managedPolicyKey` |
| `types.kind: enum` | `EnumDeclarationSnapshot` | 值、描述、存储类型映射到现有枚举声明 |
| `types.kind: value-object` | `ValueObjectDeclarationSnapshot` | 字段按 ValueField 规则 |
| `types.kind: read-model` | 无独立产物 | 被 `input`/`output` 引用时展开为嵌套结构（`items: list<T>` → `items` + `items[].*`），与现有模板的 `Response.Item` 一致 |
| `operations.kind: command` | `DesignSpecEntry(tag=command)` | 默认 artifacts：`command`、`command-handler` |
| `operations.kind: query` | `DesignSpecEntry(tag=query)` | 默认 artifacts：`query`、`query-handler`；`paging: true` 时 query 带 `variant=page` |
| `operations.kind: capability` | `DesignSpecEntry(tag=capability)` | 默认 artifacts：`capability`、`capability-handler` |
| `endpoints.transport: http` / `rpc` | `DesignSpecEntry(tag=endpoint)` | 条目名 = `<逻辑名>Endpoint`（保持 POC 现有文件名）；投影 `operationId`、`description`、`context`；默认 artifacts：`endpoint`、`endpoint-handler` |
| `endpoints.transport: event` | `DesignSpecEntry(tag=endpoint)`，仅 `endpoint` | 不生成 handler：入站事件类型由运行时决定，生成器不能凭空命名（见 §10） |
| `events.kind: domain` | `DesignSpecEntry(tag=domain-event)` | 默认 artifacts：`domain-event`、`domain-event-handler` |
| `events.kind: integration` | `DesignSpecEntry(tag=integration-event)` | `variant=outbound`，默认 artifacts：`integration-event` |

硬约束：

- 包名只来自 `keel.yaml` 的 `project.basePackage` + `artifactLayout` + 模型里的 `context`；模型不写 JVM 包名。
- 条目按逻辑名排序，输出顺序确定；`fields` / `input` / `output` 保留声明顺序。
- 投影失败必须报模型来源文件与键路径，不允许“生成为空但退出 0”。

## 3.2 类型映射

`ModelTypeMapping` 是唯一映射表：

| keel 标量 | Kotlin | JDBC |
|---|---|---|
| `uuid` | `String` | `VARCHAR(36)` |
| `string` | `String` | `VARCHAR(max ?: 255)` |
| `text` | `String` | `VARCHAR(max ?: 4000)` |
| `int` | `Int` | `INTEGER` |
| `long` | `Long` | `BIGINT` |
| `boolean` | `Boolean` | `BOOLEAN` |
| `decimal` | `BigDecimal` | `DECIMAL(precision, scale)` |
| `date` | `LocalDate` | `DATE` |
| `datetime` | `LocalDateTime` | `TIMESTAMP` |
| `json` | `JsonNode` | `VARCHAR(max ?: 1000000)` |

`managed` 键原样作为 `managedPolicyKey` 传给现有受管字段解析；模型不新增策略白名单。

# 4 keel.lock

## 4.1 文件形状

固定路径 `<projectDir>/keel.lock`，提交入库，YAML 1.2，未知键报错：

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

- `config.digest` = `keel.yaml` 原始字节的 sha256。配置里有按项目根解析出的绝对路径，规范化配置会跨机器漂移；原始字节是最小且确定的输入。
- `model.digest` = `KeelModel.canonicalYaml()` UTF-8 字节的 sha256（D-040）。
- `outputs` 只记 `CHECKED_IN_SOURCE` 产物；`GENERATED_SOURCE` / `GENERATED_RESOURCE` / `OUTPUT_ARTIFACT` 落在 `build/` 下，永远整文件覆盖，不进 lock、不参与合并。
- 不记切片清单；切片怎么拆、叫什么名字都不影响 lock 与 digest。

## 4.2 生成器版本解析

`keel update` 需要两版生成器：`lock.generator.version`（Base）与当前版本（Theirs）。

解析顺序：

1. 版本等于当前 CLI 版本 → 直接用当前进程渲染。
2. 否则查 `<generatorHome>/<version>/bin/keel`（Windows 为 `keel.bat`），`generatorHome` 默认 `~/.keel/generators`，可由 `keel.yaml` 的 `regeneration.generatorHome` 覆盖。
3. 查不到 → 退出码 4，消息给出缺失版本、查找路径与安装方式（把对应版本 `installDist` 解压到该目录）。

不做网络拉取、不做坐标发布。已发布版本由使用者保留；lock 里的版本号足以让任何一台机器重建 Base。

# 5 keel update

## 5.1 命令

```text
keel update --project <dir> [--dry-run] [--verbose]
```

- `--dry-run` 只打印分类结果，不写盘、不动 lock。
- 不带 `--dry-run`：写新文件、合并已存在文件、报告冲突、必要时推进 lock。
- `keel render` 保持 C3 语义：纯渲染到 `--out`，不读 lock、不合并、不写 lock。

## 5.2 前置检查（任一失败即退出，不写盘）

| 条件 | 失败行为 |
|---|---|
| `keel.yaml`、模型目录、`codegen/` 无未提交改动 | 退出码 4，列出脏文件 |
| `lock.model.commit` 存在于当前仓库 | 退出码 4，提示 commit 缺失 |
| `lock.generator.version` 可解析 | 退出码 4（见 §4.2） |
| 模型能装配且 `model.digest` 与 lock 不同 | digest 相同 → 打印 `no model change`，退出码 0，不动 lock |

## 5.3 六类分类

记 `L = lock.outputs`、`B = Base 渲染结果`、`T = Theirs 渲染结果`、`O = 磁盘现状`。

| 情况 | 判据 | 动作 |
|---|---|---|
| 新增 | `∈T`，`∉B`，`∉O` | 写入 T |
| 路径已被占用 | `∈T`，`∉B`，`∉L`，`∈O` 且内容不等 | 不覆盖，报告 `UNMANAGED_PATH_OCCUPIED`，退出码 3 |
| 模板已移除 | `∈B`，`∉T` | `sha(O)==L[path]` → 删除；否则保留并报告 |
| 未改动的已有文件 | `∈B∩T` 且 `sha(O)==L[path]` | 直接写 T |
| 两边都没动 | `sha(B)==sha(T)` | 跳过 |
| 用户主动删除 | `∈T∩L`，`∉O` | 不重建，记入 `suppressed` |
| 需要合并 | 其余 | 走 §5.4 |

## 5.4 合并

```text
cp <O> <staging/path>
git merge-file --diff3 -L keel:ours -L keel:base -L keel:theirs \
  <staging/path> <B> <T>
```

- 退出码 = 冲突块数；`0` 表示干净合并。
- 结果先落 staging，全部成功后再逐个移到目标路径；中途失败用 `git checkout -- .` 回退。
- 合并前后都按字节比较，不做换行归一。

## 5.5 所有权

| 归属 | 行为 |
|---|---|
| `OWNED` | `sha(O)==L[path]` → 直接写 T；否则报告 `OWNED_FILE_DRIFT`，不覆盖、不合并、退出码 3 |
| `SHARED` | 走 §5.3 / §5.4 |

默认 `SHARED`；只有纯投影产物标 `OWNED`（见 Scope 的 planner 列表）。`OWNED` 文件首行必须含 `// Code generated by Keel. DO NOT EDIT.`。

# 6 首次运行：收养

项目没有 `keel.lock` 时，`keel update` 是收养运行：

1. 正常渲染 T。
2. 磁盘上不存在 → 写 T。
3. 磁盘上已存在且字节等于 T → 不动。
4. 磁盘上已存在且字节不等于 T → **不覆盖**，原样保留。
5. 为所有 `CHECKED_IN_SOURCE` 路径写 lock：`merged = sha(磁盘当前内容)`，`model.commit = HEAD`，`model.digest` 与 `generator.version` 取本次。

收养运行按定义零冲突，因此写 lock。之后任何一次 `update` 都以"收养时的文件"为 Ours 基线，手写增量被当作人的改动保护起来。

这一步是棕地能用的前提：没有它，所有已存在文件永远“无记录、不覆盖”，模板升级永远到不了项目里。

# 7 keel accept

```text
keel accept --project <dir> [--verbose]
```

- 扫描 lock 覆盖路径 + 本次 plan 路径：存在 `<<<<<<<` / `=======` / `>>>>>>>` 任一标记 → 退出码 3，不动 lock。
- 零冲突：
  - `generator` = 当前版本
  - `config.digest` = 当前 `keel.yaml` 字节
  - `model.commit` = HEAD
  - `model.digest` = 当前规范化模型
  - `outputs` = 当前 `CHECKED_IN_SOURCE` 文件与磁盘哈希
  - `suppressed` 保留
- 冲突解决后没有跑 `update` 也允许 `accept`：它以磁盘现状为准推进 lock，这就是“我确认这份代码就是新的对齐点”。

# 8 EndpointHandler 模板

## 8.1 形态

```kotlin
package <adapter 包>

import com.only4.keel.ddd.core.application.endpoint.EndpointHandler
import <contract 包>.<Name>Endpoint
import org.springframework.stereotype.Service

/**
 * <description>
 */
@Service
class <Name>EndpointHandler :
    EndpointHandler<<Name>Endpoint.Request, <Name>Endpoint.Response> {

    override fun handle(request: <Name>Endpoint.Request): <Name>Endpoint.Response =
        TODO("实现 <Name> 入口：解析请求、调用应用层、组装响应")
}
```

- 产物名 `<Name>EndpointHandler`，包 `artifactLayout.endpointHandlerPackage(...)`，模块 `adapter`。
- 不写 `@DesignBlockMetadata`（注解在 C5 退役，新骨架不引入）。
- 不引用任何 `*Cmd` / `*Qry` / capability 类型：入口调用谁由人写。
- 构造函数为空；需要依赖时人自己加。
- `TODO(...)` 编译通过，运行即失败——骨架的语义就是“还没实现”。

## 8.2 传输差异

| transport | 产物 |
|---|---|
| `http` | 上述 handler |
| `rpc` | 同上；RPC 的 provider 绑定由现有 `endpoint-rpc-*` 生成链负责，模板不重复 |
| `event` | 不生成 handler（见 §10） |

# 9 POC 棕地干跑

## 9.1 迁移清单（业务源码不动）

`D:\code\only-workplace\qifu-website-demand-cap4k-poc`：

| 文件 | 动作 |
|---|---|
| `settings.gradle.kts` | `pluginManagement { includeBuild("../cap4k") }`；保留 mavenLocal（运行时仍用已发布坐标） |
| `build.gradle.kts` | 删 `cap4k { }` 整块；`cap4kPipelineExtension` → `keelPipeline`；插件 alias 改 `keel.pipeline` |
| `gradle/libs.versions.toml` | 插件 id 改 `io.github.ldmoxeii.keel.pipeline`；`cap4k-plugin-pipeline-api` 改 `keel-generator-api` |
| `codegen/website-audit-policy/**` | 13 行 import 从 `com.only4.cap4k.plugin.pipeline.api` 改 `com.only4.keel.plugin.pipeline.api` |
| `keel.yaml` | 新建：`project` / `modules` / `model` / `templates` / `managedFields` / `regeneration` |
| `model/*.model.yaml` | 新建：3 个聚合（`website_customer`、`website_demand`、`website_complex_template_config`）、5 个命令、4 个查询、3 个 capability、9 个入口、所需类型 |
| `.gitattributes` | 生成物路径 `*.kt text eol=lf`，避免 CRLF 让哈希永远对不上 |
| `design/` | 保留不动，本 change 不删（C8 删） |

## 9.2 干跑序列

1. 在 POC 提交 `keel.yaml` + `model/` + 构建脚本改动。
2. `keel update` → 收养：现有 21 个设计元素的产物全部保留，新生成的 handler 不覆盖已有文件。
3. 全量编译通过。
4. 改模型一个字段（新增一个可选字段到 `WebsiteDemand`），提交，`keel update` → 只动相关实体/DDL，手写 handler 与业务逻辑不变。
5. 编译通过、`keel accept` → lock 推进。
6. 人为制造一次同行冲突（模板与模型同时改同一行签名），确认 1 个冲突块、退出码 3、lock 不动；解决后 `accept`。

## 9.3 已知会暴露的模型缝隙

干跑允许暴露表达力缺口，但只有影响 POC 编译的缺口才在本 change 修复；修完写回模型设计文档。

| 缝隙 | 本 change 处理 |
|---|---|
| 查询分页 | 加 `operations.*.paging`（仅 query） |
| endpoint 落点包 | 加 `endpoints.*.context`（http/rpc 必填） |
| endpoint 描述 | 加 `endpoints.*.description`（可选） |
| read-model 顶层 DTO | 本 change 只做载荷内展开；独立 DTO 产物记录为后续项 |
| value-object 持久化投影 | 沿用 manifest 源；模型不表达，记录为后续项 |
| 入站事件 handler | 不生成，C5 处理 |

# 10 非目标

- 不做 C4.5 `keel new`、archetype、删 `cap4k-template`。
- 不做 C5 分析器 `verify` / `observe`、删注解、tree-sitter。
- 不做 C5.5 证据包。
- 不做 C7 addon 拆分，不改 `cap4k.*` 运行时/分析器前缀。
- 不做 C8 的 `design.json` 删除与全链路核验。
- 不做 `import`（D-053）。
- 不做 CST/语法树合并（D-025）。
- 不做 Maven 坐标发布、fat jar、shadow。
- 不在模型里表达契约、依赖、基础设施。
- 不为 `transport: event` 生成 handler。
- 不做 `.codegen/` 状态目录（D-029）。

# 11 Constraints

- `keel render` 必须继续是纯函数：不读 lock、不读磁盘产物、不读时钟/环境/随机；两次渲染树哈希一致。
- Base 与 Theirs 必须走同一个渲染入口；Base 只换“模型目录 + 生成器版本”，不换代码路径。
- 所有路径比较用项目根相对路径、`/` 分隔；绝对路径只出现在进程内部。
- 冲突是数据不是异常：merge 非零退出不抛内部错误，按冲突结果继续。
- 不允许吞错：lock 解析失败、Base 缺失、版本不可用、路径被占用都必须非 0 退出并指明位置。
- 不做兼容：`sources` 键、`design-json`/`db` provider、旧任务名一律不保留。
- 新增依赖走 `gradle/libs.versions.toml`。

# 12 Decisions

- **D1 模型是唯一声明源。** `design.json` 与数据库不再是生成输入；删两个内置源模块。判据是“同一项目只有一份声明能被生成器读取”。
- **D2 证据与生成器分工不变。** 契约由视图/生成器投影，事实由分析器观测，本 change 不碰分析器。
- **D3 依赖与技术选型不进模型、不进 `keel.yaml`。** 由 C4.5 的 archetype 固定基线。
- **D4 模型通过 IR 投影接入，不重写装配。** `ModelProjection` 只做模型 → `DesignSpecSnapshot` / `DbSchemaSnapshot`；`DefaultCanonicalAssembler` 不改。
- **D5 `keel.yaml` 删除 `sources` 段。** 模型源恒定启用；写 `sources` 即 `CONFIG` 错误，避免“空 sources 静默不生成”。
- **D6 `render` 与 `update` 分离。** `render` 纯函数、无状态；`update` 有状态、读写 lock、走合并。复制 C3 的纯函数判据到 `render` 上。
- **D7 Base = 旧模型 commit + 旧生成器版本重渲染。** 不存 Base 文件树；版本不可解析就失败，不降级成整文件冲突。
- **D8 lock 记产物 `outputs`，不记模型切片清单。** `outputs` 是身份映射与过期判定的唯一来源。
- **D9 `config.digest` 用 `keel.yaml` 原始字节。** 规范化配置含绝对路径，跨机器必漂移。
- **D10 首次运行是显式收养。** 已存在文件不覆盖、记入 lock；没有 lock 的项目第一次 `update` 就是零冲突的收养运行。
- **D11 六类分类按 `keel-regeneration-design.md` §5.2 执行**，路径被未受管文件占用单列为 `UNMANAGED_PATH_OCCUPIED`。
- **D12 所有权只区分 `OWNED` / `SHARED`；默认 `SHARED`。** `OWNED` 漂移不覆盖，报错退出。
- **D13 只有 `CHECKED_IN_SOURCE` 进 lock。** `build/` 下的派生物永远整文件覆盖。
- **D14 EndpointHandler 不绑 operation。** 模板只引用 `Endpoint.Request/Response`，方法体 `TODO`。
- **D15 `event` 入口不生成 handler。** 入站事件类型由运行时决定，生成器命名会造出不存在的类型；模型仍能渲染。
- **D16 模型补三个键：`operations.*.paging`、`endpoints.*.context`、`endpoints.*.description`。** 前两个是 POC 编译所必需，第三个避免生成物丢描述。
- **D17 read-model 在载荷内展开。** 不新增独立 DTO planner；`Response.Item` 与现有 POC 代码一致。
- **D18 退出码固定五档。** `0` 成功；`2` 配置/模型错误；`3` 冲突或未受管路径；`4` 前置条件/版本不可用；`1` 内部错误。
- **D19 POC 用 composite build 接本地生成器。** 不发布坐标、不改运行时依赖；只换插件与 pipeline API 坐标。
- **D20 不保留兼容路径。** 旧 `sources`、旧源模块、旧配置键全部删除，不设别名或转发。
- **D21 声明面收敛取最彻底一档：模型唯一。** `design-json` 与 `db` 两条内置输入一起删除。依据是 PRD D-041/D-050 的“单一真相”与用户“不做兼容、破釜沉舟”的明确要求；保留 `db` 会让聚合有两份声明。
- **D22 POC 在 C4 内完成配置与模型迁移。** PRD §10.1 把“POC 棕地干跑能编译”写成 C4 判据；不迁移 POC 就没有棕地干跑。C8 因此收缩为：删 `design.json`、跑 verify/observe/证据包全链路。

# Acceptance examples

- **A1** `keel.yaml` 写 `sources:` 任意内容时抛 `CONFIG`，消息含 `[keel.yaml] sources`；仓库内 `design-json`、`db` 两个源模块目录与 Gradle include 均不存在；`rg -n "DesignJsonSourceProvider|DbSchemaSourceProvider" generator --glob '!**/build/**'` 为 0 命中。
- **A2** `generator/examples/regeneration` 的模型（3 聚合 / 4 操作 / 2 入口 / 1 枚举 / 1 read-model / 1 分页查询）渲染后，产物集合覆盖：entity、schema、repository、Cmd、Qry、QueryHandler、Capability、Endpoint DTO、EndpointHandler、enum、DDL 视图片段；产物树哈希等于 `expected-tree.sha256`。
- **A3** 同一 fixture 连续渲染两次（两个临时目录），`writtenPaths` 集合与顺序一致，产物树哈希一致（C3 A3 不回归）。
- **A4** fixture 的 `codegen/templates/` 放入同名覆盖模板后，`keel render` 与 Gradle `keelGenerate` 的产物树哈希都等于 `expected-tree.override.sha256`，且与 `expected-tree.sha256` 不同（C3 A13 不回归）。
- **A5** 无 lock 的 fixture（预置一个与渲染结果不同的既有文件）执行 `keel update`：退出码 0；既有文件字节不变；生成 `keel.lock`；该文件出现在 `outputs` 且 `merged` 等于磁盘哈希；`model.commit` 等于 HEAD。
- **A6** 收养后把模型某聚合加一个可选字段、提交，再 `keel update`：退出码 0；只有该聚合相关文件内容变化；预置的手写 handler 与手写业务文件字节不变；lock 的 `model.commit` 与 `model.digest` 更新。
- **A7** 模型不变、只改覆盖模板的方法签名，`keel update`：签名字段更新，手写方法体保留，退出码 0，零冲突。
- **A8** 模板与磁盘同一行改成不同内容，`keel update`：该文件出现恰好 1 个 `<<<<<<<` 冲突块，退出码 3，`keel.lock` 字节不变。
- **A9** 磁盘存在冲突标记时执行 `keel accept`：退出码 3，stderr 列出含标记的文件，lock 不变。
- **A10** 解决冲突后执行 `keel accept`：退出码 0；`outputs[*].merged` 等于磁盘哈希；`model.commit` 等于 HEAD；`generator.version` 等于当前 CLI 版本。
- **A11** 模型删掉一个 endpoint 后 `keel update`：未改过的对应文件被删除；改过的文件保留并在报告中列为保留项；lock 中不再包含被删且未保留的路径。
- **A12** 用户手动删除一个受管生成文件后 `keel update`：文件不复活；路径进入 `suppressed`；再次 `update` 仍不复活。
- **A13** `lock.generator.version` 与当前版本不同且本地 store 有该版本时，Base 由该版本渲染且与上次 lock 时的 `outputs` 指纹一致；把 store 中该版本移除后 `keel update` 退出码 4，消息含版本号与查找路径。
- **A14** 两个切片内容相同但文件顺序打乱时，`canonicalYaml()` 逐字节相同、`model.digest` 相同、`keel.lock` 内容除 `model.commit` 外完全相同；`outputs` 按 path 排序写出。
- **A15** http 与 rpc 入口各生成一个 `<Name>EndpointHandler`：实现 `EndpointHandler<Request, Response>`；`handle` 体只有 `TODO(...)`；无 `@DesignBlockMetadata`；不 import 任何 `*Cmd`/`*Qry`/capability 类型；编译通过。
- **A16** 含 `transport: event` 的模型渲染成功，且不生成对应 handler；文档 `keel-regeneration-design.md` 与 `keel-model-design.md` 写明原因。
- **A17** `OWNED` 文件未被改动时 `update` 直接覆盖为新内容；人为改动 `OWNED` 文件后 `update` 退出码 3、报告 `OWNED_FILE_DRIFT`、文件不变、lock 不变。
- **A18** `GENERATED_SOURCE` 产物不出现在 `keel.lock`；被修改后下次渲染直接覆盖，`update` 不报冲突。
- **A19** POC 完成 §9.1 迁移后：`keel update` 收养成功；`design/design.json` 仍在但未被读取（`--verbose` 计划中无 design-json 源）；`.\gradlew.bat build -x test` 编译通过；业务源码 `git diff --stat` 为 0。
- **A20** POC 收养后给 `WebsiteDemand` 加一个可选字段并提交：`keel update` 只改实体/DDL 相关产物，手写 handler 不变；`git diff` 无冲突标记；编译通过；`keel accept` 后 lock 推进。
- **A21** CLI 退出码：成功 0；`sources`/模型错误 2；冲突或未受管路径 3；脏工作区/版本不可用 4；故意损坏模板 1。每次失败 stdout 不写半截摘要。
- **A22** lock 损坏（非法 YAML、缺 `schema`、未知键）、`lock.model.commit` 不存在、Base 渲染失败，均非 0 退出，消息含 `keel.lock` 路径与具体键或 commit。

# 14 Verification

```powershell
./gradlew :generator:keel-generator-config:test `
          :generator:source:keel-generator-source-model:test `
          :generator:keel-generator-core:test `
          :generator:keel-generator-cli:test `
          :generator:keel-generator-gradle-plugin:test
./gradlew check
```

POC：

```powershell
cd D:\code\only-workplace\qifu-website-demand-cap4k-poc
.\gradlew.bat build -x test
```

静态自检：

- `rg -n "DesignJsonSourceProvider|DbSchemaSourceProvider|sources\." generator --glob '!**/build/**' --glob '!**/src/test/**'` 为 0 命中。
- `rg -n "Instant\.now|LocalDateTime\.now|System\.currentTimeMillis|Random\(|System\.getenv" generator --glob '!**/src/test/**' --glob '!**/build/**'` 为 0 命中。
- `rg -n "git merge-file|--diff3" generator` 只命中 `ThreeWayMerger`。
- `git status` 中不出现 `build/` 或 `keel.lock` 之外的未预期文件。

# 15 Known pitfalls

- **PowerShell 管道会破坏二进制。** 取历史子树必须 `git archive --format=tar -o <tmp>.tar <commit> -- model keel.yaml codegen` 再 `tar -xf <tmp>.tar -C <dir>`，不要 `git archive | tar`。
- **CRLF 会让哈希永远不等。** 生成物统一 LF；POC 与 fixture 加 `.gitattributes`。比较用字节，不做归一。
- **`git merge-file` 退出码是冲突数**，可能大于 1；只有 0 是干净合并，负数才是错误。
- **`merge-file` 原地改写第一个参数**，所以先 copy 到 staging 再调用，顺序是 ours、base、theirs。
- **`core.autocrlf=true` 的 Windows 环境**会让 `git status` 把未改动文件报脏；预检与哈希都显式按工作区字节处理，不用 `git diff` 判断内容。
- **`lock.outputs` 必须排序写出**，否则两次 update 产生无意义 diff。
- **收养运行时不要写任何已存在文件**，否则第一次就可能覆盖手写逻辑。
- **`TODO(...)` 骨架会让运行期失败**，这是预期；验收只要求编译通过且无冲突标记。
- **POC 的 `codegen` 扩展模块依赖旧包名**，不改 import 会在 composite build 下编译失败；这是机械替换，不是业务改动。
- **composite build 需要 `pluginManagement.includeBuild`**，只写 `includeBuild` 在 settings 根部不参与插件解析。
- **Gradle configuration cache**：新任务里不要捕获 `Project`。

# 16 Execution order

1. 模型三键（`paging` / `context` / `description`）+ schema + loader + 测试。
2. `keel-generator-source-model`：`ModelProjection`、两个 SourceProvider、类型映射；单测按 fixture 断言 IR。
3. `KeelPipeline` 换源、删两个旧源模块、`ProjectConfig` 去 `sources`、config loader 与测试同步。
4. `keel.lock`：数据类、codec、digest、排序写出；单测。
5. `BaselineRenderer`：git archive + 版本解析；单测用临时 git 仓库。
6. `RegenerationPlanner` 六类 + `ThreeWayMerger`；表驱动测试覆盖六类与冲突。
7. `OWNED/SHARED`：`ArtifactPlanItem.ownership`、planner 标注、`OWNED_FILE_DRIFT`。
8. `endpoint_handler` 模板 + planner；编译型 fixture 断言。
9. CLI `update` / `accept` + 退出码；Gradle 薄任务。
10. fixture `generator/examples/regeneration` 与期望树。
11. POC §9.1 迁移与 §9.2 干跑。
12. 文档同步（§Scope Modified 表）。
13. 跑 §14 全量验证。

# 17 Shape 确认时请重点看的两点

交接摘要把这两点留成未决项。C4 的判据与已确认原则只能推出一种组合，因此本 Shape 直接采用，不再挂 blocking：

1. **声明面取“模型唯一”**（D21）：删除 `design-json` 与 `db` 两条内置输入。代价是 POC 必须在本 change 内写完模型；收益是 C4 结束时不存在第二份声明。
2. **POC 在本 change 内迁移**（D22）：`keel.yaml` + `model/` + 构建脚本 + 11 行 import 替换，业务源码不动。代价是 C4 变大；收益是棕地干跑真实发生，而不是推迟到 C8。

若你不接受其中任一条，请在确认 Shape 时直接指出；改动会落回 §3 / §9 / §12，并重新准备 Shape。
