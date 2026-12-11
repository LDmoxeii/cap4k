# Analysis Evidence

Analysis evidence observes existing code structure. It helps authors inspect real entry points and causal paths between Commands and Domain or Integration Events. It is not ordinary source generation and does not create source skeletons.

`keelAnalysisPlan` writes local `build/keel/analysis-plan.json`. `keelAnalysisGenerate` materializes the planned flow evidence. Like `build/keel/plan.json`, the analysis plan is local generated output, not committed source truth.

## Public Analyzer Contract

<!-- CAPABILITY_CONTRACT:ANALYZER_CAPABILITIES -->
- `pipeline.source.ir-analysis`
- `pipeline.generator.flow`
<!-- /CAPABILITY_CONTRACT:ANALYZER_CAPABILITIES -->

<!-- CAPABILITY_CONTRACT:ANALYZER_OUTPUTS -->
- `flow`
<!-- /CAPABILITY_CONTRACT:ANALYZER_OUTPUTS -->

<!-- CAPABILITY_CONTRACT:ANALYZER_PARTITIONS -->
- `aggregateStructure|analyzer.partition.aggregate-structure|pipeline.source.ir-analysis||`
- `designProjection|analyzer.partition.design-projection|pipeline.source.ir-analysis||`
- `graph|analyzer.partition.graph|pipeline.source.ir-analysis|pipeline.generator.flow|flow`
<!-- /CAPABILITY_CONTRACT:ANALYZER_PARTITIONS -->

The graph partition is the input to the public Flow generator. Design projection and aggregate-structure partitions remain distinct analyzer observations, but have no public artifact consumer.

## keelAnalysisPlan

`keelAnalysisPlan` reads IR analysis inputs and writes `build/keel/analysis-plan.json`. The plan shows how the Flow generator will produce observation artifacts.

Review whether the configured input directories point at the intended compiler outputs, whether the `flow` generator is enabled, and whether all planned paths are under the fixed `build/keel/views/flows/` root. Do not interpret the plan as ordinary source generation or as proof of business correctness.

## keelAnalysisGenerate

`keelAnalysisGenerate` writes analysis outputs under:

```text
build/keel/views/flows/
├── index.json
├── <slug>.json
├── <slug>.architecture.json
└── detail/
    ├── <detailId>.json
    └── <detailId>.architecture.json
```

The index lists generated flows and skipped potential entries. Flow JSON is the deterministic data contract; architecture JSON is an archify candidate. Detail JSON preserves raw path structure folded from the main view. These outputs remain local generated evidence and are ignored by the repository's `build/` rule.

The flow is an entry-centered causal projection based only on analyzer graph relationships. It does not reconstruct missing relationships from a design model. Query, Capability, and Validator nodes may remain in the raw graph without becoming default flow entries.

## Verification Usage

Use analysis evidence as one input to verification:

1. Read the design inputs and source to establish the intended behavior.
2. Read `build/keel/analysis-plan.json` to inspect the planned observation outputs.
3. Read `build/keel/views/flows/index.json` and each flow JSON to check entry selection and visible causal paths.
4. When a path is folded, read `detail/<detailId>.json`; when a rendered view is needed, pass the corresponding architecture candidates to archify.
5. Feed discrepancies back into technical design, implementation, or the authoring verification loop.

Examples of useful feedback:

- A flow bypasses a Command boundary: review the adapter and application relationship.
- A Command/Event path is missing after a hidden handler or entity method: inspect analyzer graph evidence and projection rules.
- A flow has an unexpected second source of facts: review the external capability or polling boundary.

## Evidence Boundary

Analysis evidence describes observed code relationships; it is not source truth.

- `keelAnalysisPlan` and `keelAnalysisGenerate` do not participate in ordinary `keelPlan` and `keelGenerate` source generation.
- `flow` is an observation output, not a business source skeleton.
- `build/keel/views/flows/` is a local generated directory and is not committed source.
- Analysis outputs are not Design JSON inputs and cannot be registered as `sources.design-json.options.files`.
- `build/keel/analysis-plan.json` appears only after running the analysis-plan task.
- Business correctness still requires source review, tests, HTTP examples, generation plans, and human review.

Analysis evidence lets the authoring loop inspect structural feedback without mistaking a code connection graph for the business design itself.
