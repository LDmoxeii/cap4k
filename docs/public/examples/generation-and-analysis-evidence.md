# Generation And Analysis Evidence

`cap4k-reference-content-studio` provides evidence surfaces for checking design inputs, schema, generated plans, analysis plans, flow outputs, and tests.

Committed inspection surfaces include design inputs, schema, source, tests, and `.http` examples. `build/keel/plan.json` and `build/keel/analysis-plan.json` are local generated evidence after running the README commands; they are not committed source truth.

## Design Inputs And Source

`design/design.json` is the main building-block input for Commands, Queries, Capabilities, Endpoints, events, and Domain Services. Value Object and enum manifests are adjacent type inputs. Schema, Kotlin source, tests, and `.http` examples provide implementation and behavior evidence.

## Generation Plan

Run the generation commands from the reference project README, then inspect `build/keel/plan.json` for output paths, `generatorId`, `templateId`, module role, conflict policy, and output kind. The plan describes ownership and planned output, not business correctness.

## Analysis Plan

Run the analysis tasks:

```bash
./gradlew keelAnalysisPlan keelAnalysisGenerate
```

`build/keel/analysis-plan.json` records how the Flow generator consumes compiler graph inputs and plans observation artifacts.

## Flow Evidence

Generated flow evidence is local and fixed under:

```text
build/keel/views/flows/
├── index.json
├── <slug>.json
├── <slug>.architecture.json
└── detail/
    ├── <detailId>.json
    └── <detailId>.architecture.json
```

The flow JSON is a deterministic contract. The architecture JSON files are archify candidates. Detail subgraphs preserve the raw path nodes and edges folded into detail nodes in the main flow. These outputs help compare observed Controller, Subscriber, Scheduled entry, Command, and Event paths with source, tests, and `.http` examples; they do not replace those sources of truth.

## Review Order

1. Read design inputs to identify intended entry points and contracts.
2. Read schema and source to understand persistence and layer boundaries.
3. Read tests and `.http` examples to inspect observable behavior.
4. Read `build/keel/plan.json` to review planned generation ownership.
5. Read `build/keel/analysis-plan.json` and `build/keel/views/flows/index.json` to inspect observed causal paths.
6. For a folded path, inspect `detail/<detailId>.json`; render the matching architecture candidates with archify when a diagram view is useful.

If evidence disagrees, trace the mismatch to design input, source, analyzer graph relationships, or projection behavior. A graph edge proves an observed code relationship, not that the business rule is correct.
