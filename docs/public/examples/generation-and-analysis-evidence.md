# Generation And Analysis Evidence

`cap4k-reference-content-studio` 提供一组可追踪 evidence surfaces，用来检查设计输入、schema、generated plan、analysis plan、flow output 和测试之间是否一致。本页说明这些文件分别回答什么问题。已提交的 inspection surfaces 是 design inputs、schema、source、tests 和 `.http`。

`build/cap4k/plan.json` 与 `build/cap4k/analysis-plan.json` 是运行 README generation / analysis 命令后的本地 generated evidence。

## Design Input

`design/design.json` 是主要 building-block 输入。它描述 command、query、capability、domain event、integration event 和 domain service 等设计事实。它回答的问题是：“项目要求 generator 识别哪些业务入口和结构锚点？”

subscriber 和 job 会作为 downstream application surfaces 出现在 source 与 analysis evidence 中，但它们不是当前 `design/design.json` normal tag。

`design/value-objects.json` 和 `design/enums.json` 是相邻 type input manifest：

- `design/value-objects.json` 通过 `types.valueObjectManifest` 管理 `MediaProcessingResultSnapshot`。
- `design/enums.json` 通过 `types.enumManifest` 管理 `ReleasePolicy` 和 `MediaProcessingResultStatus`。

这些输入定义生成骨架的事实来源，不替代手写业务行为。

## Schema

`cap4k-reference-content-studio-start/src/main/resources/db/schema/content-studio-schema.sql` 是 generator 读取的数据库结构证据。它包含类型标记，例如：

- `release_policy int not null comment '@Type=ReleasePolicy;'`
- `result_snapshot clob comment '@Type=MediaProcessingResultSnapshot;'`

schema 与 design inputs 一起决定 generated skeleton 如何连接 persistence surface、domain types 和 application contracts。

## Generated Plan

`build/cap4k/plan.json` 是运行 `cap4kPlan` 后产生的本地 generation ownership 审查文件。它列出每个 plan item 的 `generatorId`、`moduleRole`、`templateId`、`outputPath`、`conflictPolicy`、`outputKind` 和 context。

阅读 `plan.json` 时，可以检查：

- `CreateContentDraftCmd`、`SubmitContentForReviewCmd`、`ApproveContentReviewCmd`、`StartMediaProcessingCmd`、`MarkMediaProcessingSucceededCmd`、`RecordContentMediaReadyCmd`、`PublishContentCmd` 是否落在 application module。
- controller、query adapter、Capability Handler 是否落在 adapter module；协议私有 DTO 是否保持为 adapter 手写实现类型。
- Value Object、enum、factory、domain event 是否落在 domain module，DB Source 派生的 provider-private Repository carrier 是否落在 adapter module。
- `conflictPolicy` 是否保护已有手写逻辑。

README 中列出的 generation 入口是：

```bash
./gradlew cap4kPlan cap4kGenerate
```

运行 README 中的 generation 命令后，可以在本地查看 `build/cap4k/plan.json`。

不要把本地 generated plan 当作已提交的 source truth；提交面仍然是 design inputs、schema、source、tests 和 `.http`。

## Analysis Plan

`build/cap4k/analysis-plan.json` 是运行 `cap4kAnalysisPlan` 后产生的本地 analysis generation 计划文件。它描述 flow 产物如何从已存在代码结构中生成。README 中列出的 analysis 入口是：

```bash
./gradlew cap4kAnalysisPlan cap4kAnalysisGenerate
```

阅读 `analysis-plan.json` 时，重点看 flow planned paths 是否全部位于固定的 `build/keel/views/flows/`，以及它是否被误当成业务规则来源。

## Flow Output

`build/keel/views/flows/` 保存 controller、subscriber 和 application flow 的结构化输出：

```text
build/keel/views/flows/
├── index.json
├── <slug>.json
├── <slug>.architecture.json
└── detail/
    ├── <detailId>.json
    └── <detailId>.architecture.json
```

参考项目中包含 controller flow 与 inbound integration subscriber flow。它们可以帮助对照 `http/content.http`、`http/review.http`、`http/media-processing.http` 和 application subscribers，检查 framework HTTP/message transport reachability、typed inbound subscriber dispatch/reaction、Command dispatch 和 Subscriber reaction 是否连接正确。`<slug>.architecture.json` 交给 archify 渲染；`detail/` 保存折叠路径的完整下钻子图。该目录是本地 generated evidence，不进入提交源码面。

## Tests As Evidence

测试不是 design input，但它们是重要证据面：

- `ContentStudioHappyPathHttpSmokeTest`：默认 HTTP happy path。
- `MediaProcessingCallbackIntegrationEventSmokeTest`：framework integration-event HTTP transport wiring 和 application subscriber reaction smoke path。
- `ContentStudioDesignContractTest`：设计合同证据。
- `PublishContentCommandContractTest`：默认发布 command contract。
- `MediaProcessingResultSnapshotTest`：JSON-backed Value Object output。
- `ContentBehaviorTest`、`ContentFactoryTest`：domain 行为。

读测试时，重点看它们保护的是手写业务行为、运行路径、合同还是 generated output。不要把测试名当作设计输入；设计输入仍然在 `design/`、schema 和 plan evidence 中。

## Reading Checklist

推荐按这个顺序审查 reference project evidence：

1. 先读 `design/design.json`、`design/value-objects.json`、`design/enums.json`，确认输入事实。
2. 再读 schema，确认 persistence surface 和类型标记。
3. 运行 README generation 命令后，再读本地 `build/cap4k/plan.json`，确认 generator output ownership。
4. 再读真实 Kotlin 文件，确认 generated skeleton 与 handwritten logic 的边界。
5. 再读 tests，确认行为、runtime path 和合同。
6. 运行 README analysis 命令后，读取本地 `build/cap4k/analysis-plan.json`，确认 flow planned paths。
7. 再读取本地 `build/keel/views/flows/index.json`、入口图数据与 detail 子图，从结构证据回看 controller、subscriber、job、Capability 和 application flow。

这组 evidence surfaces 共同服务于一个目标：让 public docs 中的概念、架构规则和 examples 页面都能回到同一个 sibling repo 中检查，而不是依赖不可追踪的叙述。
