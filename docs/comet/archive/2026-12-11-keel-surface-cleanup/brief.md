# 目标

清掉 Keel 生成器与对外文档表面上残留的 `cap4k` 命名和过期事实，让“产品叫 Keel”在机器标识、坐标、路径和文档上一致。只改名字、路径与事实陈述，不改任何生成行为。

本 change 是 C4 之前的一次表面收尾：C3 与 C6 已合入 `master`（`66c72c2e`），但归类时把一批生成器输出契约、构建产物路径和文档事实留在了旧名下；继续做 C4 之前先收干净，后续 diff 才读得懂。

# 现状事实

基线 `master@66c72c2e`，工作区干净。逐项核实过的残留：

| # | 位置 | 现状 | 问题性质 |
|---|---|---|---|
| 1 | `docs/keel/keel-diagram-design.md` | 状态行写“方案已定，未实施”；§2「现状」把 `.mmd`、`renderMermaid()`、drawing board 描述为当前实现 | 文档事实错误（C6 已实现并归档） |
| 2 | `generator/keel-generator-gradle-plugin/build.gradle.kts` | `exportCapabilityContractFacts` 默认输出 `build/cap4k/capability-contract-facts.json`，任务描述写 “Cap4k” | 构建产物路径与文案残留 |
| 3 | `scripts/export-capability-contract-facts.ps1` | 默认值同为 `build/cap4k/capability-contract-facts.json` | 同上 |
| 4 | `generator/keel-generator-api/.../AgentContracts.kt` | `CAP4K_AGENT_*`、`CAP4K_PLAN_EVIDENCE_SCHEMA`、`CAP4K_AGENT_CONTRACT_VERSION` 常量；schema 值 `cap4k.agent.*.v1`、`cap4k.plan-evidence.v1`；字段 `cap4kVersion` | 生成器输出契约命名残留 |
| 5 | `generator/keel-generator-api/.../PipelineCapabilityDescriptors.kt` | `CAP4K_RUNTIME = "cap4k-runtime"` | 能力边界 id 残留（被 design/aggregate 两个 planner 引用） |
| 6 | `generator/keel-generator-agent/.../CapabilityContractFacts.kt` | `CAP4K_CAPABILITY_CONTRACT_FACTS_SCHEMA = "cap4k.capability-contract-facts.v3"` | 同上 |
| 7 | `docs/public/reference/agent-api.md` | RUNTIME_CAPABILITIES 表把 starter 写成 `cap4k-ddd-*-starter`，与 `RuntimeAgentFactsCatalog` 的 `keel-runtime-*-starter` 不一致 | 文档给错坐标，用户会抄错依赖 |
| 8 | `docs/public/index.md` | 写 `build/cap4k/plan.json`、`build/cap4k/analysis-plan.json`，实际是 `build/keel/` | 文档事实错误 |
| 9 | `docs/public/concepts/execution-and-ownership/endpoint.md` | starter 写成 `cap4k-ddd-endpoint-http-starter`、`cap4k-ddd-endpoint-rpc-http-starter` | 同上 |
| 10 | `generator/keel-generator-json/.../PipelineJson.kt` | KDoc 写 “Cap4k build-time JSON boundaries” | 文案 |

**必须保留、不要顺手改的现役 `cap4k`**（本 change 非目标，见 D1/D8）：

- 分析器输出目录 `build/cap4k-code-analysis`（`Cap4kOptions.kt`、`Cap4kIrGenerationExtension.kt`）——仍在服役，文档 `analysis-outputs.md`、`common-mistakes.md`、`reference/index.md`、`generator/generation-tasks.md` 引用它是正确的。
- 运行时/分析器 Spring 配置前缀 `cap4k.ddd.*`、`cap4k.codeanalysis.*`、`cap4k.endpoint.rpc.http.*`。
- 运行时消息头 `cap4k-event-type`（`HEADER_KEY_CAP4K_EVENT_TYPE`）与集成事件路由 `/cap4k/...`。
- design.json 契约常量 `CAP4K_EVENT_TYPE`、`CAP4K_PERSIST`、`CAP4K_SCHEDULE`、`CAP4K_TIMESTAMP`、`CAP4K_EVENT_ID`、`CAP4K_EXECUTION_CONTEXT`。
- 功能测试环境变量前缀 `CAP4K_FUNCTIONAL_REPO__`（仅测试内部装配）。

外部消费方核实：`D:\code\only-workplace\only-engine` 与 `cap4k-template` 对 `cap4kVersion`、`cap4k.agent.*`、`CAP4K_AGENT_*`、`cap4k.plan-evidence`、`capability-contract-facts` 的引用为 **0 处**，改名没有跨仓破坏面。

# 范围

## 修改：生成器 API 与实现

| 文件 | 改动 |
|---|---|
| `generator/keel-generator-api/src/main/kotlin/com/only4/keel/plugin/pipeline/api/AgentContracts.kt` | 常量 `CAP4K_AGENT_CONTRACT_VERSION`/`CAP4K_AGENT_MANIFEST_SCHEMA`/`CAP4K_AGENT_PROJECT_SCHEMA`/`CAP4K_AGENT_CAPABILITIES_SCHEMA`/`CAP4K_AGENT_INPUTS_SCHEMA`/`CAP4K_AGENT_OWNERSHIP_SCHEMA`/`CAP4K_AGENT_RUNTIME_SCHEMA`/`CAP4K_AGENT_ANALYSIS_SCHEMA`/`CAP4K_AGENT_DIAGNOSTICS_SCHEMA`/`CAP4K_PLAN_EVIDENCE_SCHEMA` 全部改为 `KEEL_*`；schema 字符串值 `cap4k.` → `keel.`；`AgentManifest.cap4kVersion` → `keelVersion` |
| `generator/keel-generator-api/.../PipelineCapabilityDescriptors.kt` | `CAP4K_RUNTIME` → `KEEL_RUNTIME`，值 `"cap4k-runtime"` → `"keel-runtime"` |
| `generator/keel-generator-agent/.../AgentContractCatalog.kt` | 同步导入与引用 |
| `generator/keel-generator-agent/.../AgentSnapshotCodec.kt` | 参数名与 `require` 文案 `cap4kVersion` → `keelVersion` |
| `generator/keel-generator-agent/.../AgentFreshness.kt` | 同步 `KEEL_PLAN_EVIDENCE_SCHEMA` |
| `generator/keel-generator-agent/.../CapabilityContractFacts.kt` | `CAP4K_CAPABILITY_CONTRACT_FACTS_SCHEMA` → `KEEL_CAPABILITY_CONTRACT_FACTS_SCHEMA`，值 `keel.capability-contract-facts.v3` |
| `generator/keel-generator-gradle-plugin/.../KeelAgentSnapshotTask.kt` | 命名参数 `cap4kVersion = keelVersion()` → `keelVersion = keelVersion()`；同步 schema 常量引用 |
| `generator/plan/keel-generator-plan-design/.../DesignProviderSupport.kt`、`generator/plan/keel-generator-plan-aggregate/.../AggregateArtifactPlanner.kt` | 引用改为 `KEEL_RUNTIME` |
| `generator/keel-generator-json/.../PipelineJson.kt` | KDoc 改 “Keel” |

## 修改：构建与脚本

| 文件 | 改动 |
|---|---|
| `generator/keel-generator-gradle-plugin/build.gradle.kts` | 默认输出 `build/keel/capability-contract-facts.json`；任务描述去 “Cap4k” |
| `scripts/export-capability-contract-facts.ps1` | 默认输出同改 `build/keel/` |
| `scripts/validate-capability-contract.ps1` | 期望 schema 改 `keel.capability-contract-facts.v3`；临时文件名 `cap4k-` → `keel-` |
| `scripts/validate-pr-body.ps1` | 期望 schema 同步 |
| `scripts/test-capability-contract.ps1` | 合成用例 schema `cap4k.agent.advice.v1` → `keel.agent.advice.v1` |

## 修改：测试

`AgentSnapshotCodecTest`、`AgentSnapshotServiceTest`、`AgentFreshnessStatusTest`、`CapabilityContractFactsTest`、`RuntimeAgentFactsCatalogTest`（如有 schema 断言）、`KeelAgentSnapshotTaskTest`、`KeelAgentSnapshotFunctionalTest` 中引用旧常量/旧键的断言同步改名；断言语义不变。

## 修改：文档

| 文件 | 改动 |
|---|---|
| `docs/keel/keel-diagram-design.md` | 状态行改 “C6 已实现，2026-12-11”；§2 标题改“C6 之前的现状（历史）”，并补一句“现已按 §4 落地” |
| `docs/public/reference/agent-api.md` | RUNTIME_CAPABILITIES 表按 `RuntimeAgentFactsCatalog` 逐行对齐；`cap4k.agent.*` 改 `keel.agent.*`；“contract/cap4k version” 与 “当前 cap4k 版本” 改为 Keel |
| `docs/public/index.md` | `build/cap4k/plan.json`、`build/cap4k/analysis-plan.json` → `build/keel/...` |
| `docs/public/concepts/execution-and-ownership/endpoint.md` | 两个 starter 名改 `keel-runtime-*`；“cap4k 不把…” → “Keel 不把…” |

# 非目标

- 不改运行时与分析器配置前缀 `cap4k.ddd.*`、`cap4k.codeanalysis.*`、`cap4k.endpoint.rpc.http.*`（C7）。
- 不改运行时消息头 `cap4k-event-type`、集成事件路由 `/cap4k/...`、design.json 契约常量 `CAP4K_*`。
- 不改分析器输出目录 `build/cap4k-code-analysis` 及其文档引用。
- 不改测试环境变量前缀 `CAP4K_FUNCTIONAL_REPO__`（仅测试装配，改动收益低、回归面大）。
- 不做 `docs/public` 与 `docs/keel` 的散文品牌 pass（“Cap4k 框架是…”这类叙述另有约 150 处），单独一次文档 pass 处理。
- 不改 GitHub 仓库名 `LDmoxeii/cap4k`（涉及 clone URL 与 Comet 配置，用户侧操作）。
- 不碰 C4（lock/三方合并/`keel accept`）、C5（结构核验）、C7（addon 拆分、基础设施进 `keel.yaml`）、C8（POC 迁移）。
- 不新增兼容别名、不做双读（D3）。

# 决策

- **D1 只改机器标识与事实性文档。** 命名空间、常量、字段名、构建路径、文档里写错的坐标和状态；散文品牌词另做一次 pass，避免把 150 处编辑混进可审查的改名 PR。
- **D2 schema 命名空间整体换 `keel.`，版本后缀不变。** `cap4k.agent.runtime.v3` → `keel.agent.runtime.v3`。版本号表达内容演进，命名空间表达产品归属，不因换名而跳版本。
- **D3 不留别名、不做双读。** 旧常量、旧字段、旧 schema 值全部删除；`cap4kVersion` 的 JSON 键同步改为 `keelVersion`。
- **D4 能力边界 id 同步改值。** `KEEL_RUNTIME = "keel-runtime"`，planner 的 boundary 引用一起改。
- **D5 capability facts 落 `build/keel/`。** 构建默认值与脚本默认值必须同时改，只改一边会出现两份产物。
- **D6 docs 的模块清单以代码事实为唯一真相源。** `RuntimeAgentFactsCatalog` 是 owner 与 starter 的权威定义，文档表逐行对齐，不再手写。
- **D7 `validate-current-runtime-facts.ps1` 的“兼容正则”不动。** 它允许 `cap4k-` 或 `keel-` 两种写法来校验文档与运行时对应关系，属 C7 范围。
- **D8 `build/cap4k-code-analysis` 保持不动。** 它是分析器现役输出目录，改了会破坏 analyzer 与 ir-analysis source 的既有约定。

# 验收示例

- **A1** 生成器与脚本不再出现旧标识：`rg -n "CAP4K_AGENT_|CAP4K_PLAN_EVIDENCE_SCHEMA|CAP4K_RUNTIME|CAP4K_CAPABILITY_CONTRACT_FACTS_SCHEMA|cap4kVersion|cap4k\.agent\.|cap4k\.plan-evidence|cap4k\.capability-contract-facts" generator scripts --glob '!**/build/**'` 为 0 命中。
- **A2** agent 快照的 `manifest.json` 中 `schema == "keel.agent.manifest.v1"`，版本字段名为 `keelVersion` 且非空；七个 section 的 schema 全部形如 `keel.agent.*`，section id 集合与改动前一致。
- **A3** capability contract facts 默认导出到 `build/keel/capability-contract-facts.json`，其中 `schema == "keel.capability-contract-facts.v3"`；`scripts/validate-capability-contract.ps1` 与 `scripts/test-capability-contract.ps1` 均通过。
- **A4** `docs/public/reference/agent-api.md` 的 RUNTIME_CAPABILITIES 九行与 `RuntimeAgentFactsCatalog.capabilities()/providers()` 的 implementationModule 与 starterModule 逐行一致，且全文无 `cap4k-ddd-`。
- **A5** `docs/public` 不再出现 `build/cap4k/plan.json` 或 `build/cap4k/analysis-plan.json`；`build/cap4k-code-analysis` 的引用数量与改动前一致（证明 A9 边界没被越过）。
- **A6** `docs/keel/keel-diagram-design.md` 状态行标明 C6 已实现，§2 明确标注为 C6 之前的现状，不再把 `.mmd`、`renderMermaid()`、drawing board 陈述为当前实现。
- **A7** 生成行为不变：`KeelGenerateParityTest` 两个用例仍通过（产物树哈希等于 `expected-tree.sha256` 与 `expected-tree.override.sha256`）；CLI `CliRenderTest` 与 `CliDeterminismTest` 通过。
- **A8** 全量 `./gradlew check` 通过。
- **A9** 运行时与设计契约未越界：`cap4k.ddd.`、`cap4k.codeanalysis.`、`cap4k-event-type`、`/cap4k/`、`CAP4K_EVENT_TYPE`、`CAP4K_PERSIST`、`build/cap4k-code-analysis`、`CAP4K_FUNCTIONAL_REPO__` 的命中集合与改动前逐条一致。
- **A10** `skill/scripts/checks/active-term-scan.ps1` 运行不抛错，证明 skill 投影没有旧词。

# 执行顺序

1. `AgentContracts.kt` 常量与 `keelVersion` 字段 → 下游 agent 模块 → gradle 插件 → plan 模块（编译驱动，一次改完再编译）。
2. 同步 6 个测试类中对旧常量/旧键的引用。
3. 脚本与构建默认值（export / validate / test / validate-pr-body / build.gradle.kts）。
4. 文档四处：agent-api、index、endpoint、keel-diagram-design。
5. 跑 `./gradlew check` 与三个契约脚本。
6. 跑 A1/A5/A9 扫描，把结果贴进 verification。

# 验证命令

```powershell
./gradlew --console=plain check
pwsh scripts/export-capability-contract-facts.ps1
pwsh scripts/validate-capability-contract.ps1
pwsh scripts/test-capability-contract.ps1
pwsh skill/scripts/checks/active-term-scan.ps1
```

# 风险与坑

- **section 哈希会变。** `manifest.json` 的键改名必然改变其 section hash；A2 比较的是 section id 集合与 schema 形态，不是哈希字节。
- **脚本里的期望 schema 是硬编码。** `validate-capability-contract.ps1`、`validate-pr-body.ps1`、`test-capability-contract.ps1` 三处必须与代码同改，漏一处会红。
- **`cap4kVersion` 是命名参数。** `KeelAgentSnapshotTask` 调用点用 `cap4kVersion = keelVersion()`，改名要同时改形参与实参。
- **`CAP4K_RUNTIME` 有两处 planner 引用**（design、aggregate），只改常量声明会编译失败。
- **文档表在 CAPABILITY_CONTRACT 标记块内**，校验脚本不一定检查表体，A4 需要人工逐行对照 `RuntimeAgentFactsCatalog`。
- **不要顺手改 `build/cap4k-code-analysis`**：`Cap4kOptions` 与 `Cap4kIrGenerationExtension` 默认值、三个 docs 引用、ir-analysis 测试都依赖它。

# Open questions

无。
