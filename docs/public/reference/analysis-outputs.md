# Analysis Outputs

Analysis outputs are observation evidence for reviewing existing code structure. They do not generate ordinary source skeletons.

## Input Root

The compiler analysis output root is typically:

```text
build/cap4k-code-analysis
```

Flow planning reads the IR graph files `nodes.json` and `rels.json` from the configured `sources.ir-analysis.options.inputDirs`. Other analysis files may be present, but flow edges come only from the analyzer graph.

## Configuration

```yaml
sources:
  ir-analysis:
    options:
      inputDirs:
        - demo-domain/build/cap4k-code-analysis
        - demo-application/build/cap4k-code-analysis
        - demo-adapter/build/cap4k-code-analysis
generators:
  flow: {}
```

The source id is `ir-analysis` and the generator id is `flow`. Flow output does not have an `artifactLayout` override; its root is fixed.

## Plan Output

`keelAnalysisPlan` writes:

```text
build/keel/analysis-plan.json
```

Review the input directories, the `flow` generator, and the planned paths. The plan describes observation artifacts and is not an ordinary source-generation plan.

## Generated Flow Files

`keelAnalysisGenerate` writes under `build/keel/views/flows/`:

```text
build/keel/views/flows/
├── index.json
├── <slug>.json
├── <slug>.architecture.json
└── detail/
    ├── <detailId>.json
    └── <detailId>.architecture.json
```

The root is fixed and is covered by the repository's `build/` ignore rule. These files are local generated evidence, not committed source or runtime configuration.

`index.json` lists generated flows and skipped potential entries. A missing analysis graph still produces an index with `no-analysis-graph`; a detected entry with no command dispatch is reported as `not-a-command-entry`. Each flow's `detailCount` matches its detail JSON and architecture candidate pairs.

The flow JSON is the deterministic data contract: it contains `entry`, `trigger`, `nodes`, `edges`, `details`, and `digest`. Candidate JSON uses archify's `architecture` schema. Hidden handler/entity-method chains are folded into a `role=detail` node, and the detail JSON retains the raw path nodes and edges. Candidate component IDs are safe archify identifiers; raw analyzer IDs remain in flow and detail JSON.

## Flow Projection

A flow is an entry-centered causal projection from analyzer graph evidence. It keeps concrete entry, Command, Domain Event, and Integration Event nodes visible. Handler and entity-method nodes can be folded into a detail subgraph. The projection does not infer missing edges from model data.

Current entry families include Actor, Event, and Time. Detectors include Spring HTTP controller methods, typed Spring MVC `EndpointMvcBinding` registrations, generated `EndpointRpcProviderBinding` registrations, inbound Integration Events, and Spring `@Scheduled` methods. Endpoint HTTP/RPC registrations to Query remain in the raw graph but do not create command flows. Generated RPC consumer artifacts are not Actor evidence or flow roots.

A scheduled method appears as a temporal entry only when the analyzer graph contains a `TemporalTriggerMethodToCommand` relationship. Scheduled methods that only send queries, call capabilities, or perform technical work do not produce a flow. Ordinary internal methods do not become generic sender entries.

Read flow counts using these rules:

- Raw graph paths reached from one real entry remain in that entry's flow; no process stitching is inferred.
- Distinct root entries produce separate flows even when they share downstream Commands or Events.
- `index.json`, stable entry identity, and shared visible nodes help compare flows; a shared suffix alone does not prove one business process.

## Analysis Metadata

The analysis source may emit optional design and aggregate metadata alongside the graph. Flow uses graph relationships for its edges and does not require those metadata partitions as a substitute graph.

When an explicitly requested analysis capability requires metadata and that metadata is missing, `keelAnalysisPlan` or `keelAnalysisGenerate` fails before publishing partial evidence. Diagnostics identify the owner symbol and missing metadata. Keel does not infer authoring metadata from names, paths, or sidecar indexes.

Integration Event direction comes only from explicit design metadata. The runtime `@IntegrationEvent` annotation carries an event name but does not determine inbound or outbound direction.

## Source Generation Boundary

`keelAnalysisGenerate` is not source generation. Flow output is observation evidence for existing code structure, not an input to `keelPlan` or `keelGenerate`.

Analysis outputs are not Design JSON inputs and must not be registered through `sources.design-json.options.files`. Flow edges come from the analyzer graph; arbitrary analysis JSON does not become a supported input contract.

## Boundary Checks

- `keelAnalysisGenerate` does not create ordinary source skeletons.
- `flow` is the public flow-observation generator; there is no separate flow-export plugin.
- Flow output stays under `build/keel/views/flows/`.
- Missing `nodes.json` or `rels.json` means the graph input is incomplete.
- `build/keel/analysis-plan.json` appears only after running the local analysis-plan task.
