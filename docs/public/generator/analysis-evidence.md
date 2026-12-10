# Analysis Evidence

analysis evidence 用来观察已经存在的代码结构。它帮助作者检查实际入口、Command 与 Domain/Integration Event 的业务因果连接，以及 raw graph、design projection 和 Aggregate Structure 观察是否与设计一致。Query、Capability、Validator 等事实可以保留在 raw graph 中，但不进入默认 Flow。analysis evidence 不是 ordinary source generation，也不产出 source skeleton。

`cap4kAnalysisPlan` 写出本地 `build/cap4k/analysis-plan.json`。`cap4kAnalysisGenerate` 根据 analysis plan 产出 flow evidence。与 `build/cap4k/plan.json` 一样，`build/cap4k/analysis-plan.json` 是本地 generated output，不是 committed source truth。

## Analysis Inputs

analysis generation 使用 `sources.irAnalysis.inputDirs` 选择 IR analysis input。Compiler analysis output root 是：

```text
build/cap4k-code-analysis
```

必要 input files 是：

- `nodes.json`
- `rels.json`
- `aggregate-elements.json`；没有 Aggregate element 时也必须存在，内容为 `[]`

`design-elements.json` 仍是可选 input。Compiler analysis 会输出 `nodes.json`、`rels.json`、`design-elements.json` 和 `aggregate-elements.json` 四个文件。

<!-- CAPABILITY_CONTRACT:ANALYZER_CAPABILITIES -->
当前 analysis lane 由这些 production descriptor capability 组成：

- `pipeline.source.ir-analysis`
- `pipeline.generator.flow`
<!-- /CAPABILITY_CONTRACT:ANALYZER_CAPABILITIES -->

<!-- CAPABILITY_CONTRACT:ANALYZER_OUTPUTS -->
当前公开 observation output family 是：

- `flow`
<!-- /CAPABILITY_CONTRACT:ANALYZER_OUTPUTS -->

<!-- CAPABILITY_CONTRACT:ANALYZER_PARTITIONS -->
当前 Analyzer canonical contract 将 evidence 分为三个独立观察分区；每行依次为 `partition id|contract node|source capability|consumer capability|public output`：

- `aggregateStructure|analyzer.partition.aggregate-structure|pipeline.source.ir-analysis||`
- `designProjection|analyzer.partition.design-projection|pipeline.source.ir-analysis||`
- `graph|analyzer.partition.graph|pipeline.source.ir-analysis|pipeline.generator.flow|flow`
<!-- /CAPABILITY_CONTRACT:ANALYZER_PARTITIONS -->

analysis generation 使用 source id `ir-analysis`，并 route 到 generator identity `flow`。当前只有 `graph` 分区有公开 artifact consumer；`designProjection` 与 `aggregateStructure` 仍是独立观察事实，供 Agent analysis snapshot 与诊断使用。三个分区可以共享一次 compiler observation 和同一组 input directories，但 schema、完整性、diagnostics 与消费者不能相互替代。

这些 input 描述的是代码结构关系。它们不替代 schema、`design/design.json`、`types.valueObjectManifest` 或 `types.enumManifest`。

## cap4kAnalysisPlan

`cap4kAnalysisPlan` 读取 IR analysis input，写出 `build/cap4k/analysis-plan.json`。它说明 flow generator 将如何生成产品输出。

阅读 analysis plan 时，重点看：

- input dirs 是否指向预期 IR analysis output。
- `flow` generator id 是否覆盖预期 evidence。
- planned paths 是否全部位于固定的 `build/keel/views/flows/`。
- plan item 是否被误解成 source generation item。

analysis plan 的价值是让 observation output 可审查。它不说明业务正确，也不应该被用来反推业务模型。

## cap4kAnalysisGenerate

`cap4kAnalysisGenerate` 生成 analysis/observation outputs。当前公开输出是 flow：

```text
build/keel/views/flows/
├── index.json
├── <slug>.json
├── <slug>.architecture.json
└── detail/
    ├── <detailId>.json
    └── <detailId>.architecture.json
```

Flow 输出根固定，不可通过 layout 配置。它位于仓库根 `build/` 忽略规则内，因此适合本地审查，不作为提交的 reference evidence。`<slug>.architecture.json` 是 archify `architecture` candidate，渲染为 HTML 由 archify 完成，不进入 cap4k 构建。

本地 `build/cap4k/*` plan outputs 只有在运行相关任务后才会出现。

## Flows

Flow 展示 entry-centered 业务因果投影。Pipeline `flow` generator 是唯一公开 Flow 产品入口。`index.json` 列出 `flows[]` 与 `skipped[]`；每个入口有一份图数据契约、一份 archify candidate，以及按需产生的 detail 子图。

flow evidence 可以帮助作者检查：

- Actor、Event、Time 三类概念入口是否由真实 detector evidence 委托到正确 Command。当前生产 detector 包括 Spring HTTP Controller method、typed Spring MVC `EndpointMvcBinding` registration 与 generated `EndpointRpcProviderBinding` registration（Actor）、无上游 Inbound Integration Event（Event）和 Spring `@Scheduled` method（Time）。Endpoint HTTP/RPC Provider registration 通过 generated Request/operation identity 跨类、跨文件关联独立 Provider Handler；各自到 Command 的协议专属关系可形成独立 Flow root，到 Query 的关系只保留在 raw Graph。generated RPC Consumer handler/client artifact 不是 Actor evidence 或 Flow root。
- `@Scheduled` method 只有直接发送 Command 时才建立 `TemporalTriggerMethodToCommand` 默认因果边；仅发送 Query、调用 Capability 或执行纯技术逻辑不会形成 Flow。
- Command、Domain Event、Integration Event 之间的业务因果链是否连到预期后继。
- Command Handler、Event Handler 与 Entity Method 被隐藏后，任意长度的中间路径是否按 `(from, to, type)` 合并为 detail 等价类，并以 `A → D → B` 折叠节点保留完整下钻子图。
- root 是否在投影完成后由真实入口证据与零入度共同决定，而不是把孤立 Command/Event 伪装成入口。
- 分支、汇合、共享后缀和循环是否保持有限、稳定且可审查；默认 Flow 不自动拼接跨入口 process。

Flow 可以由未来新增的真实 CLI 等 adapter detector 扩展，但不会仅凭任意 `*ToCommand` 后缀或普通内部方法发送 Command 来伪造入口。旧 `commandsendermethod` / `CommandSenderMethodToCommand` fallback 已删除。Temporal Trigger 直接使用真实 scheduled method 节点；它不是抽象 Entry、scheduler runtime、Job generator，也不表达 cron、misfire、retry 或 process stitching。

连续的 raw graph evidence 从同一个真实入口延伸到 follow-up Command 时，应留在一张 Flow 中。两个各自具有入口证据、投影后均为零入度的真实入口应生成两张 Flow，即使共享下游后缀。阅读这种结果时，通过 `index.json`、稳定 entry identity 和共享可见节点建立关联，不要把共享后缀解释成自动 process stitching 的依据。

flow evidence 只能说明代码连接方式。连接存在不代表业务规则正确；连接错位则应反馈到 technical design 或 implementation。

## Verification Usage

在 verification 中使用 analysis evidence，可以按这个顺序：

1. 先用 design inputs 和 source 确认作者本来想表达什么。
2. 再用 `cap4kAnalysisPlan` 的 `analysis-plan.json` 确认 observation output 将如何生成。
3. 再读 `build/keel/views/flows/index.json` 与每个入口的图数据，看每个真实入口到 Command 与 Domain/Integration Event 的默认因果投影是否完整，detail 折叠与 root 判定是否符合代码证据。
4. 需要查看被折叠的中间结构时，读 `detail/<detailId>.json`；需要渲染时，用 archify 读取对应的 `.architecture.json`。
5. 最后把发现反馈到 [Verification And Feedback](../authoring/verification-and-feedback.md)、[Technical Design](../authoring/technical-design.md) 或 [Implementation Inside Generated Skeletons](../authoring/implementation-inside-generated-skeletons.md)。

常见反馈包括：

- 入口 flow 绕过 Command，说明 adapter 和 application 边界需要修正。
- 预期的 Command/Event 因果边在隐藏 Handler 或 Entity Method 后丢失，说明 graph evidence 或投影规则需要修正。
- detail 子图中缺少预期中间节点，说明 analysis graph 证据不完整。
- flow 中出现第二套事实来源，说明 external capability 或 polling fallback 需要重新审查。

## Evidence Boundary

analysis evidence 是观察证据，不是 source truth。public docs 中要保持这些边界：

- `cap4kAnalysisPlan` / `cap4kAnalysisGenerate` 不参与 ordinary `cap4kPlan` / `cap4kGenerate` source generation。
- `flow` 是 analysis/observation output，不是 business source skeleton；Pipeline `flow` 是唯一公开 Flow 产品入口。
- `build/keel/views/flows/` 是本地生成目录，不是提交源码面。
- analysis outputs 都不是 Design JSON input，也不能注册到 `sources.designJson.files`。
- `build/cap4k/analysis-plan.json` 需要本地运行 analysis plan task 后才出现。
- 业务正确性仍需 source、tests、HTTP examples、generation plan 和 human review 共同证明。

analysis evidence 的价值，是让 authoring loop 在验证阶段看见结构反馈，而不是把代码连接图误当成业务设计本身。
