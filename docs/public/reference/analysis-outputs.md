# Analysis Outputs

本页的 analysis outputs 是 observation evidence，用来审查既有代码结构；它们不生成 ordinary source skeletons。

## 输入 Root

Compiler analysis output root：

```text
build/cap4k-code-analysis
```

必要 IR files：

| File | Purpose |
| --- | --- |
| `nodes.json` | code element nodes。 |
| `rels.json` | relationships between nodes。 |
| `aggregate-elements.json` | Aggregate element 结构证据；没有元素时也必须存在，内容为 `[]`。 |

`design-elements.json` 仍是 optional input。Compiler analysis 会输出 `nodes.json`、`rels.json`、`design-elements.json` 和 `aggregate-elements.json` 四个文件。

## DSL Selection

```kotlin
cap4k {
    sources {
        irAnalysis {
            inputDirs.from(
                "demo-domain/build/cap4k-code-analysis",
                "demo-application/build/cap4k-code-analysis",
                "demo-adapter/build/cap4k-code-analysis"
            )
        }
    }
    generators {
        flow { }
    }
}
```

使用 `sources.irAnalysis.inputDirs`。Analysis 使用 source id `ir-analysis` 与 generator id `flow`；`generators.flow` 的 block 存在时显式启用 Flow 输出。

## Plan Output

`cap4kAnalysisPlan` 写出：

```text
build/cap4k/analysis-plan.json
```

analysis plan 审查重点：

- input dirs。
- generator id `flow`。
- 固定 output root 与 planned paths。
- 是否被误读成 ordinary source generation。

## Generated Evidence

`cap4kAnalysisGenerate` 导出 analysis artifacts。Flow 输出根固定为：

```text
build/keel/views/flows/
```

该 root 不可配置，并位于仓库根 `build/` 忽略规则之内，因此 flow 产物是本地 generated evidence，不是提交源码。

## Flow Files

每个入口产出以下文件：

```text
build/keel/views/flows/
├── index.json
├── <slug>.json
├── <slug>.architecture.json
└── detail/
    ├── <detailId>.json
    └── <detailId>.architecture.json
```

| Path | Purpose |
| --- | --- |
| `index.json` | `flows[]` 入口清单与 `skipped[]` 跳过原因。 |
| `<slug>.json` | 图数据契约：`entry`、`trigger`、`nodes`、`edges`、`details`、`digest`。 |
| `<slug>.architecture.json` | archify `architecture` candidate；由 archify 渲染为 HTML。 |
| `detail/<detailId>.json` | 折叠路径的完整 detail 子图数据。 |
| `detail/<detailId>.architecture.json` | detail 子图的 archify candidate。 |

`<slug>` 由入口节点 id 派生；入口按 id 排序后分配 slug，重名追加 `-2`、`-3`。

## Flow Contract

主干图只保留真实入口、Command、Domain Event 与 Integration Event。任意长度的已知隐藏路径先按 `(from, to, type)` 合并为等价类，再替换为一个 `role=detail` 节点：`A → D → B`。`D` 带 `detail` 引用；同一等价类的全部 raw path 节点与边保存在 `detail/<detailId>.json`，不丢失信息。

`index.json` 的 `flows[]` 按 `entryId` 排序，记录 `entryId`、`entryType`、`json`、`architecture`、`nodeCount`、`edgeCount` 与 `detailCount`。`skipped[]` 记录 `no-analysis-graph` 或 `not-a-command-entry`；没有 analysis graph 时仍产出只含 `flows: []` 与 skip 原因的 `index.json`。

Flow evidence 是从实际代码入口出发的默认业务因果投影。概念入口分为 Actor、Event、Time；当前生产 detector 包括 Spring HTTP Controller method、typed Spring MVC `EndpointMvcBinding` registration 与 generated `EndpointRpcProviderBinding` registration（Actor）、无上游 Inbound Integration Event（Event）和 Spring `@Scheduled` method（Time）。Endpoint HTTP/RPC Provider registration 通过 generated Request/operation identity 跨类、跨文件关联独立 Provider Handler；各自到 Command 的协议专属关系可形成独立 Flow root，到 Query 的关系只保留在 raw Graph。generated RPC Consumer handler/client artifact 不是 Actor evidence 或 Flow root。Query、Capability、Validator 等事实仍可存在于 raw graph，但不进入默认 Flow。它们不证明 business behavior 正确。

Spring `@Scheduled` method 以真实 method 节点 `temporaltriggermethod` 出现在 raw graph 中，且只有直接发送 Command 时才通过 `TemporalTriggerMethodToCommand` 形成默认 causal Flow。仅发送 Query、调用 Capability 或执行纯技术逻辑的 scheduled method 不形成 Flow；普通内部 method 直接发送 Command 也不会生成通用 sender 入口。未来 CLI 等真实 adapter detector 可以用与来源节点语义匹配的显式 `*ToCommand` relationship 扩展 Flow，但任意后缀关系不自动获得入口资格，旧 `commandsendermethod` / `CommandSenderMethodToCommand` fallback 已删除。

Temporal Trigger detection 只描述 Analyzer 观察到的代码入口与因果关系，不提供 scheduler runtime、Job generator、cron/misfire/retry 语义、`entryFamily` wire 或跨入口 process stitching。

阅读 Flow 数量时使用以下规则：

- 连续的 raw graph evidence 从同一个真实入口到达后续 Command/Event 时，保持在同一张 entry-centered Flow 中，不需要 process stitching。
- 两个各自具有入口证据、完成投影后均为零入度的真实入口分别生成两张 Flow，即使它们共享下游 Command 或 Event。
- 多张 Flow 通过 `index.json`、稳定 entry identity 和共享可见节点关联阅读；共享后缀本身不证明它们属于一个自动推断的业务过程。

## Analysis Metadata Completeness

Metadata-dependent Flow Analysis 依赖专用的 BINARY-retained compile-time contract：

- `DesignBlockMetadata`：设计载体 identity、package、description、aggregate ownership、artifact family/variant 等；
- `AggregateElementMetadata`：Aggregate element 的 carrier identity、aggregate、name、package、description、type 与 root 等结构信息。

它们来自 `io.github.ldmoxeii:cap4k-analysis-metadata`，业务模块只在 `compileOnly` classpath 使用。默认 templates 会生成这些 annotations；自定义 templates 删除 annotation 时，项目明确 opt out 对应分析能力。

当已显式请求的 analysis capability 发现必要 metadata 缺失时，`cap4kAnalysisPlan` 和 `cap4kAnalysisGenerate` 会在 planning/rendering 前失败。Diagnostic 会列出 metadata owner symbol、缺失 annotation、受影响能力，并提示恢复默认 template，或补回 annotation 与 compile-only dependency。cap4k 不会通过命名、路径或 sidecar skeleton index 猜测 authoring metadata，也不会把残缺结果伪装为完整 evidence。

事件 metadata 的 `eventName` 必须与 runtime annotation 的未修改字面值一致。Analyzer 不会 trim runtime `eventName` 或用 runtime 值补齐缺失 metadata。Integration Event 的 inbound/outbound direction 只来自显式设计 metadata；runtime `@IntegrationEvent` 只携带 eventName，Analyzer 不从 runtime annotation 推断 direction。只有 metadata 与 runtime 都没有名称的 transient Domain Event 可以保持空名称。

## Source Generation 边界

`cap4kAnalysisGenerate` 不是 source generation。Flow output 是 observation evidence，用来观察已有代码结构。

任意 analysis output 都不能自动当作 ordinary source-generation input skeleton，也不能注册到 `sources.designJson.files`。跨上下文修改事件方向等设计决策必须在显式 design input 中表达；cap4k 不会自动转换。

## 边界检查

- `cap4kAnalysisGenerate` 不是 source generation。
- `flow` 是显式配置的 analysis/observation output；Pipeline `flow` 是唯一公开 Flow 产品入口。
- 缺失必要 analysis metadata 时必须 fail fast；恢复默认 template/annotation 与 `compileOnly` dependency 后才能重新启用能力。
- 缺少 `nodes.json`、`rels.json` 或 `aggregate-elements.json` 表示 analysis input 不完整；无 Aggregate element 时后者也必须为 `[]`。
- `build/cap4k/analysis-plan.json` 是 `build/` 下的本地 generated evidence。
- `build/keel/views/flows/` 下的 flow 产物是本地 generated evidence，不是提交源码，也不是 runtime configuration。
