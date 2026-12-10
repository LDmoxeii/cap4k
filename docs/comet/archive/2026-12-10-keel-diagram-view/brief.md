# Outcome

Keel 的图视图从「Kotlin 手拼 Mermaid 字符串」改为「确定性数据契约 + archify 渲染」，并删除 drawing board。

交付后：`keel` 只产出 `flow.json` / `detail/*.json` / `index.json` 与 archify candidate JSON，全部落在 `build/keel/views/flows/`，不进 git；`drawing-board` 生成器、其模型、装配与配置面全部删除；仓库内不再存在 Mermaid 渲染路径。

# Scope

## 现状事实（worktree 基线 master `be637356`）

| 事实 | 位置 |
|---|---|
| flow 输出根可配置，默认项目根 `flows/` | `generator/keel-generator-api/src/main/kotlin/com/only4/keel/plugin/pipeline/api/ProjectConfig.kt:84` |
| drawing board 输出根默认 `design/` | 同文件 `:85` |
| `flowOutputRoot()` / `drawingBoardOutputRoot()` | `.../api/ArtifactLayoutResolver.kt:73`、`:76`、输出根映射表 `:145` |
| 每个入口产出 `<slug>.json` + `<slug>.mmd` | `generator/diagram/keel-generator-diagram/src/main/kotlin/com/only4/keel/plugin/pipeline/generator/flow/FlowArtifactPlanner.kt:53`、`:62` |
| Mermaid 由 Kotlin 手拼 | `.../flow/FlowGraphSupport.kt:447 renderMermaid` |
| 索引条目带 `mermaid` 文件名 | `.../flow/FlowGraphSupport.kt:29` |
| 隐藏链被直接删除（写死隐藏的 4 类节点） | `.../flow/FlowGraphSupport.kt:125 hiddenCausalNodeTypes` |
| 模板只有三件：`entry.json.peb` / `entry.mmd.peb` / `index.json.peb` | `generator/keel-generator-renderer-pebble/src/main/resources/presets/ddd-default/flow/` |
| drawing board 生成器 | `generator/diagram/keel-generator-drawing-board/.../DrawingBoardArtifactPlanner.kt:7` |
| `CanonicalModel.drawingBoard` | `.../api/PipelineModels.kt:684` |
| 装配阶段构造 drawing board | `generator/keel-generator-core/.../DefaultCanonicalAssembler.kt:537`、`:564` |
| agent 能力事实测试引用 drawing-board provider | `generator/keel-generator-agent/src/test/kotlin/.../CapabilityContractFactsTest.kt:271` |

架构决策与验证用例的权威设计文档：`docs/keel/keel-diagram-design.md`（本 brief 与它冲突时以 brief 为准）。

## Created

| 路径 | 职责 |
|---|---|
| `generator/keel-generator-renderer-pebble/src/main/resources/presets/ddd-default/flow/entry.architecture.json.peb` | 输出 archify candidate（`{{ jsonContent \| raw }}`） |
| `generator/keel-generator-renderer-pebble/src/main/resources/presets/ddd-default/flow/detail.json.peb` | 输出 detail 子图数据 |
| `generator/keel-generator-renderer-pebble/src/main/resources/presets/ddd-default/flow/detail.architecture.json.peb` | 输出 detail 子图的 candidate |
| `generator/diagram/keel-generator-diagram/src/main/kotlin/.../flow/FlowPayloads.kt` | `flow.json` / detail / index / candidate 的 payload 类型与序列化 |
| `generator/diagram/keel-generator-diagram/src/main/kotlin/.../flow/ArchifyCandidateMapper.kt` | 图数据 → archify `architecture` candidate 的纯映射 |

## Modified

| 路径 | 改动 |
|---|---|
| `.../flow/FlowGraphSupport.kt` | 投影产出「等价类」与 detail 子图；删除 `renderMermaid`、`escapeMermaidQuotedLabel`、`mermaidText` |
| `.../flow/FlowArtifactPlanner.kt` | 新文件布局、`skipped` 记录、candidate plan item；删除 `.mmd` plan item |
| `presets/ddd-default/flow/index.json.peb` | 索引 payload 结构更新（去掉 mermaid，加 skipped） |
| `.../api/ProjectConfig.kt` | 删除 `ArtifactLayoutConfig.flow` 与 `ArtifactLayoutConfig.drawingBoard` |
| `.../api/ArtifactLayoutResolver.kt` | 删除 `flowOutputRoot()` 的布局读取与 `drawingBoardOutputRoot()`；新增常量 `build/keel/views/flows`；`outputRoots()` 去掉两项 |
| `.../api/PipelineModels.kt` | 删除 `CanonicalModel.drawingBoard`、`DrawingBoardModel`、`DrawingBoardElementModel` |
| `generator/keel-generator-core/.../DefaultCanonicalAssembler.kt` | 删除 drawing board 装配（`:537`–`:582` 区块与 `drawingBoardElementKey`） |
| `generator/keel-generator-gradle-plugin/.../Cap4kExtension.kt` | 删除 `generators.drawingBoard` 与 `layout.drawingBoard` 入口 |
| `generator/keel-generator-gradle-plugin/.../Cap4kProjectConfigFactory.kt` | 删除 drawing board 的 layout/generator 映射 |
| `settings.gradle.kts` | 移除 `generator:diagram:keel-generator-drawing-board` |
| `docs/public/reference/analysis-outputs.md`、`plan-json.md`、`gradle-plugin.md`、`generator-dsl.md`、`generator/generation-tasks.md`、`docs/public/index.md` | 描述 flow 产物与 drawing board 的段落改为新契约 |
| `skill/keel-authoring/**` 中引用 flow 产物与 drawing board 的段落 | 同步 |
| `generator/keel-generator-agent/src/test/.../CapabilityContractFactsTest.kt` | 移除 drawing-board provider 事实 |

## Deleted

| 路径 | 原因 |
|---|---|
| `generator/diagram/keel-generator-drawing-board/**`（含主代码、测试、META-INF services） | 产出的是按 tag 分组的元素清单，模型里已有这些元素，注解消失后没有输入来源 |
| `presets/ddd-default/flow/entry.mmd.peb`、`presets/ddd-default/drawing-board/**` | Mermaid 与 drawing board 模板 |
| `generator/keel-generator-core/src/test/.../DefaultCanonicalAssemblerTest.kt` 中 drawing board 相关用例（约 `:1618`–`:2044`） | 被删能力的测试 |

## 目标形状

### 输出布局（固定，不可配置）

```text
build/keel/views/flows/
├── index.json
├── <slug>.json                      # 图数据契约
├── <slug>.architecture.json         # archify candidate
└── detail/
    ├── <detailId>.json
    └── <detailId>.architecture.json
```

`<slug>` 由入口节点 id 派生（kebab），按入口 id 排序后分配，重名追加 `-2`、`-3`。

### `flow.json` 契约

```json
{
  "entry": { "id": "<nodeId>", "label": "DailyMerchantSettlementScheduler::settlePreviousBusinessDay" },
  "trigger": "temporal",
  "nodes": [ { "id": "…", "label": "…", "role": "trigger|command|domain_event|integration_event|detail", "detail": "<detailId>" } ],
  "edges": [ { "from": "…", "to": "…", "kind": "temporalTriggerMethodToCommand" } ],
  "details": [ { "id": "<detailId>", "label": "处理细节" } ],
  "digest": "sha256:…"
}
```

- `role=detail` 的节点必须带 `detail` 字段，其余节点不得带。
- `details[]` 只存 `{id,label}`；节点与边在 `detail/<id>.json`。
- `detail/<id>.json`：`{ "id": "…", "entryId": "…", "from": "…", "to": "…", "nodes": [...], "edges": [...], "digest": "sha256:…" }`，节点含隐藏链节点与两端可见节点，边为该等价类的全部 raw path 边。

### 折叠语义

- 投影边 `A → B` 若吞掉了至少一个 raw path，主干替换为 `A → D → B`，`D` 是 `role=detail` 节点。
- 等价类键 = `(fromId, toId, type)`；同一键下的所有 raw path 合成一个 detail 子图，主干只有一条 `A → D → B`。
- `detailId` = `sha256("<entryId>|<from>|<to>|<type>")` 前 12 位十六进制，稳定、与遍历顺序无关。
- 信息不丢：detail 子图的节点集必须包含该键下所有 raw path 的全部节点。

### `index.json`

```json
{
  "flows": [ { "entryId": "…", "entryType": "…", "json": "<slug>.json", "architecture": "<slug>.architecture.json", "nodeCount": 0, "edgeCount": 0, "detailCount": 0 } ],
  "skipped": [ { "reason": "no-analysis-graph|not-a-command-entry", "entryId": "…" } ]
}
```

- `flows[]` 顺序按 `entryId` 排序。
- 没有 `analysisGraph` 时仍产出 `index.json`（`flows: []`，`skipped: [{ "reason": "no-analysis-graph" }]`），不抛异常。

### archify candidate

顶层按 `archify schemas/architecture.schema.json`：

- 必需：`schema_version`、`diagram_type: "architecture"`、`meta`、`components`；本 change 同时输出 `connections`。
- `meta`：`title`（入口 label）、`locale: "zh-CN"`、`output: "<slug>.html"`、`quality_profile: "standard"`。不写 `layout`，交给 archify auto 布局。
- `components[]`：`id` 与 flow 节点 id 相同；`label` 同；`type` 映射 `trigger→cloud`、`command→backend`、`domain_event→messagebus`、`integration_event→messagebus`、`detail→backend`；`role=detail` 的组件带 `drilldowns: [{ "href": "detail/<detailId>.html", "label": "处理细节" }]`。
- `connections[]`：`from`/`to` 取边两端，不写 `label`（内部边类型名不是业务语言）；主干边 `variant: "emphasis"`。

### 确定性

- 所有集合在构造 payload 前排序：nodes 按 id、edges 按 `(from,to,kind)`、details 按 `(from,to,type)`、flows 按 entryId。
- 不写时间戳、不写绝对路径、不写进程信息。
- `digest` = 对剔除 `digest` 字段后的同一份 JSON（同一 serializer、同样排序）取 SHA-256。
- 同一输入连续计划两次，所有产物内容逐字节相同。

### 标签与触发类型

- 节点 label：能在模型中按路径匹配到 endpoint 的，用 `operationId`；匹配不到用 `类名::方法名`。匹配失败只是标签退化，不构成漂移。
- `trigger`：`temporal | http | rpc | event`，由现有入口检测器判定。

## 边界决策（跨 change）

**接受图变浅。** 当前 flow 图里的 `entitymethod` 节点，以及 `CommandHandlerToEntityMethod` / `EntityMethodToDomainEvent` 两条边，身份来自 `@AggregateElementMetadata` 的 `type = "entity"` 声明。C5 删除注解后这一层会消失，链路退化为 `Command → CommandHandler → DomainEvent`。这是接受的结果：

- C6 不假设 `entitymethod` 层存在，也不新增任何"图至少有几层"的断言；A8 的"全部 raw path 节点"按分析器实际输出的图计算。
- 不按包名或基类形状去猜聚合根与实体方法，不用启发式规则补这一层。
- 本决策随 C5 的 Shape 继承：C5 删注解时不需要为 flow 图保留 `@AggregateElementMetadata`。

# Non-goals

- 变更图（Base/Theirs 差异高亮）：本阶段不做，契约不预留额外字段。
- 为删注解后的 `entitymethod` 层补结构化识别：不做，图深度跟随分析器输出。
- 查询用例的独立图：不产，记 `not-a-command-entry`。
- Mermaid 兜底：不保留。
- 从模型补调用边：不做，边只来自分析器。
- 自研渲染器、主题、布局：不做。
- C3 的 `keel.yaml` / CLI / 插件退壳：本 change 不碰（只处理与 drawing board 配置面的交叉）。
- C5 结构核验、C7 addon 拆分：不碰。
- 把 archify 渲染纳入 CI：不做，只在交付时手工跑一次留证。

# Acceptance examples

- **A1** `@Scheduled` 入口（temporal）产出 `<slug>.json`、`<slug>.architecture.json`、`index.json`；`flow.json` 含 `entry`/`trigger`/`nodes`/`edges`/`details`/`digest` 六键，`trigger == "temporal"`。
- **A2** `index.json.flows[]` 与实际计划产物一一对应：每个 `json`/`architecture` 文件都在产物集合中，`detailCount` 等于该入口 detail 文件数。
- **A3** 同一 `AnalysisGraphModel` 连续计划两次，所有产物内容逐字节相同（含 candidate 与 index）。
- **A4** `analysisGraph == null` 时不产 flow 数据文件，仍产 `index.json` 且 `skipped[0].reason == "no-analysis-graph"`，不抛异常。
- **A5** 所有 flow 产物路径以 `build/keel/views/flows/` 开头（因此被仓库根 `build/` 忽略规则覆盖）。
- **A6** 入口为纯查询时不为该入口产图，`skipped` 记录 `{reason: "not-a-command-entry", entryId}`。
- **A7** `@Scheduled` 入口第一跳为 `schedule → command`，不要求 endpoint 绑定存在。
- **A8** 存在隐藏链时：主干图出现 `role=detail` 节点且带 `detail` 引用，`detail/<id>.json` 的节点集包含该等价类全部 raw path 节点，边数与 raw path 边数一致。
- **A9** Mermaid 彻底消失：产物中无 `.mmd`，`presets/ddd-default/flow/` 下无 `entry.mmd.peb`，源码中不存在 `renderMermaid` / `mermaidText` / `escapeMermaidQuotedLabel` 符号。
- **A10** drawing board 彻底消失：`generator/diagram/keel-generator-drawing-board` 目录不存在、`settings.gradle.kts` 无该 include、provider 列表中无 `drawing-board`、`CanonicalModel` 无 `drawingBoard` 属性、`ProjectConfig` 无 `flow`/`drawingBoard` 布局项。
- **A11** candidate 结构合法：四个必需键齐全、`diagram_type == "architecture"`、`components[].type` 落在 archify 枚举内、`drilldowns[].href` 指向实际产出的 detail 候选文件名；并以 archify `finalize` 手工跑通一次，回执留作交付证据（不进入测试）。
- **A12** 契约投影同步：`docs/public/**` 与 `skill/keel-authoring/**` 中不再出现 drawing-board 生成器、`.mmd` 产物、`flows/` 旧位置的描述（`docs/comet/archive/**`、`docs/superpowers/**` 历史资产除外）。

# Verification

```powershell
./gradlew :generator:diagram:keel-generator-diagram:test :generator:keel-generator-core:test :generator:keel-generator-agent:test :generator:keel-generator-gradle-plugin:test
./gradlew check
```

补充自检：

```powershell
rg -n "mermaid|\.mmd|drawing-board|drawingBoard" generator docs/public skill --glob '!**/build/**' --glob '!**/archive/**'
```

预期：命中只剩「历史归档」与「本 brief 的否定性描述」。

# Execution order

1. 删 drawing board：模块目录、settings include、`CanonicalModel` 模型、装配、DSL 入口、测试。
2. 删布局配置：`ArtifactLayoutConfig.flow` / `.drawingBoard`、`flowOutputRoot()` / `drawingBoardOutputRoot()`、输出根映射；固定 `build/keel/views/flows`。
3. 重写 `FlowGraphSupport`：投影产出等价类 + detail 子图；删除 Mermaid 相关函数。
4. 新增 `FlowPayloads.kt` 与 `ArchifyCandidateMapper.kt`；`FlowArtifactPlanner` 改为新布局 + `skipped` + candidate plan item。
5. 模板：新增 `entry.architecture.json.peb` / `detail.json.peb` / `detail.architecture.json.peb`；删 `entry.mmd.peb`；更新 `index.json.peb`。
6. 测试：改写 `FlowArtifactPlannerTest`、`TemporalTriggerFlowTest`，新增确定性、跳过、detail 用例。
7. 文档与能力投影同步（A12）。
8. `./gradlew check` 全绿；用 archify `finalize` 对一份真实产物手工渲染一次并记录回执。

# Known pitfalls

1. **与 C3 的交叉冲突。** C3 正在删除 `Cap4kExtension.kt` / `Cap4kProjectConfigFactory.kt` 并改写 `ArtifactLayoutResolver.kt`、`settings.gradle.kts`。本 change 对前两个文件是"修改"，C3 是"整文件删除"，合并时出现 delete/modify 冲突——以 C3 的删除为准，保留本 change 对 `ArtifactLayoutResolver` 与 `settings` 的其余改动。
2. `slugify` 目前依赖插入顺序：必须先按 entryId 排序再分配 slug，否则两次计划可能产出不同文件名。
3. 序列化用 `PipelineJson.prettyWriter`：Map 必须先构造成有序结构（`linkedMapOf` + 显式排序），不要依赖 `HashMap` 迭代顺序。
4. `digest` 不能在计算时包含自身字段。
5. candidate 不要写 `layout` / `pos` / `size`：archify auto 布局，手写坐标会与其校验规则抢所有权。
6. `drilldowns` 上限 12；同一 detail 节点只允许一个 drilldown。
7. 删除 `ProjectConfig.flow` 后，Gradle DSL 与 `keel.yaml` 都不得再接受该键；`Cap4kExtension` 的 `layout.flow` 入口要一起删。
8. 现有 `FlowArtifactPlannerTest` / `TemporalTriggerFlowTest` 大量断言 `.mmd` 与 Mermaid 文本，需整体改写而不是局部修补。

# Open questions

无。
