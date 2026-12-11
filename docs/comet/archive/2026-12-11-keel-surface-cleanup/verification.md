---
generated_from_state_version: 8
---

# 验证

## 当前结果

- 结果: **已归档**
- 验证情况: **已在实现会话中完成验收**
- 目标周期: 1
- 迭代: 1
- 验证器尝试次数: 1
- 完成时间: 2026-12-11T03:28:30.425Z
- 摘要: 十项验收全部独立复核通过：生成器与脚本旧标识归零，agent 契约整体迁移到 keel.*，capability facts 落 build/keel 且两个契约脚本通过，docs 的 starter 坐标与 plan 路径与代码事实一致，图视图文档状态纠正为 C6 已实现；全量 check 通过且运行时/设计契约边界集合与 master 逐条一致。

## 验收

| 编号 | 结果 | 来源 | 验收项 | 原因 |
| --- | --- | --- | --- | --- |
| A1 | passed | brief.md | **A1** 生成器与脚本不再出现旧标识：`rg -n "CAP4K_AGENT_\|CAP4K_PLAN_EVIDENCE_SCHEMA\|CAP4K_RUNTIME\|CAP4K_CAPABILITY_CONTRACT_FACTS_SCHEMA\|cap4kVersion\|cap4k\.agent\.\|cap4k\.plan-evidence\|cap4k\.capability-contract-facts" generator scripts --glob '!**/build/**'` 为 0 命中。 | rg 命中 0（generator+scripts，排除 build）；generator 主源码 cap4k/Cap4k/CAP4K 亦 0 命中 |
| A2 | passed | brief.md | **A2** agent 快照的 `manifest.json` 中 `schema == "keel.agent.manifest.v1"`，版本字段名为 `keelVersion` 且非空；七个 section 的 schema 全部形如 `keel.agent.*`，section id 集合与改动前一致。 | 真实产物断言：KeelAgentSnapshotFunctionalTest 5/5 通过，其中对 manifest.json 断言 schema=keel.agent.manifest.v1 且 keelVersion 非空；AgentContracts 中 7 个 section schema 均为 keel.agent.*，section id 仍是 project/capabilities/inputs/ownership/runtime/analysis/diagnostics |
| A3 | passed | brief.md | **A3** capability contract facts 默认导出到 `build/keel/capability-contract-facts.json`，其中 `schema == "keel.capability-contract-facts.v3"`；`scripts/validate-capability-contract.ps1` 与 `scripts/test-capability-contract.ps1` 均通过。 | build/keel/capability-contract-facts.json 存在且 schema=keel.capability-contract-facts.v3；validate-capability-contract.ps1 exit 0 输出 'OK: ... align with Public Docs, Skill routing, and current-state content'；test-capability-contract.ps1 exit 0 |
| A4 | passed | brief.md | **A4** `docs/public/reference/agent-api.md` 的 RUNTIME_CAPABILITIES 九行与 `RuntimeAgentFactsCatalog.capabilities()/providers()` 的 implementationModule 与 starterModule 逐行一致，且全文无 `cap4k-ddd-`。 | 表内 9 条 capability 行 + integration-event-transport 汇总行，implementationModule/starterModule 与 RuntimeAgentFactsCatalog 逐条一致（core/endpoint-http/rpc/jpa/command/domain-event 六类 module 与对应 starter）；文件内 cap4k-ddd- 0 命中 |
| A5 | passed | brief.md | **A5** `docs/public` 不再出现 `build/cap4k/plan.json` 或 `build/cap4k/analysis-plan.json`；`build/cap4k-code-analysis` 的引用数量与改动前一致（证明 A9 边界没被越过）。 | docs/public 内 build/cap4k/plan.json 与 build/cap4k/analysis-plan.json 均 0 命中；build/cap4k-code-analysis 引用 master=8 worktree=8 未变 |
| A6 | passed | brief.md | **A6** `docs/keel/keel-diagram-design.md` 状态行标明 C6 已实现，§2 明确标注为 C6 之前的现状，不再把 `.mmd`、`renderMermaid()`、drawing board 陈述为当前实现。 | 第 3 行为 '状态：C6 已实现（2026-12-11）'；§2 标题为 'C6 之前的现状（历史）' 并声明 .mmd/renderMermaid()/drawing board 已按 §4 落地删除 |
| A7 | passed | brief.md | **A7** 生成行为不变：`KeelGenerateParityTest` 两个用例仍通过（产物树哈希等于 `expected-tree.sha256` 与 `expected-tree.override.sha256`）；CLI `CliRenderTest` 与 `CliDeterminismTest` 通过。 | KeelGenerateParityTest tests=2 failures=0（expected-tree 与 override-tree 两哈希）；CliRenderTest tests=1 failures=0；CliDeterminismTest tests=1 failures=0 |
| A8 | passed | brief.md | **A8** 全量 `./gradlew check` 通过。 | 最终树 gradlew check -> BUILD SUCCESSFUL, 455 actionable tasks (139 executed, 316 up-to-date), 4m12s, 0 FAILED（DefaultCanonicalAssemblerTest 的 13 个 skip 是既有 @Disabled('stale relation metadata contract...')，该模块零改动） |
| A9 | passed | brief.md | **A9** 运行时与设计契约未越界：`cap4k.ddd.`、`cap4k.codeanalysis.`、`cap4k-event-type`、`/cap4k/`、`CAP4K_EVENT_TYPE`、`CAP4K_PERSIST`、`build/cap4k-code-analysis`、`CAP4K_FUNCTIONAL_REPO__` 的命中集合与改动前逐条一致。 | 与 master 逐项计数一致：cap4k.ddd. 29、cap4k.codeanalysis. 11、cap4k-event-type 1、CAP4K_EVENT_TYPE 28、CAP4K_PERSIST 4、CAP4K_FUNCTIONAL_REPO__ 21、/cap4k/ 路由类（排除 build 路径）23 |
| A10 | passed | brief.md | **A10** `skill/scripts/checks/active-term-scan.ps1` 运行不抛错，证明 skill 投影没有旧词。 | skill/scripts/checks/active-term-scan.ps1 exit 0，无 retired term 抛出 |

## 检查

| Agent 报告的检查 | 结果 | 执行与证据 |
| --- | --- | --- |
| A1 old-identifier scan | passed | 0 hits in generator+scripts |
| A2 agent snapshot functional | passed | KeelAgentSnapshotFunctionalTest 5 tests, 0 failures; manifest schema/keelVersion asserted on real artifact |
| A3 contract scripts | passed | export -> build/keel; validate OK; self-test OK |
| A4 doc table vs code facts | passed | 10 rows match RuntimeAgentFactsCatalog; no cap4k-ddd- |
| A5 doc paths | passed | 0 stale plan paths; cap4k-code-analysis 8->8 |
| A6 diagram doc status | passed | status line + §2 historical |
| A7 parity + CLI | passed | parity 2/2, CliRenderTest 1/1, CliDeterminismTest 1/1 |
| A8 full gradle check | passed | 455 tasks, 4m12s, 0 FAILED |
| A9 boundary counts | passed | 29/11/1/28/4/21/23 all equal to master |
| A10 active-term scan | passed | exit 0 |

### Builder 报告的证据

以下为 Builder 报告，不等同于 Runtime 检查凭据或独立验收结果。

- A1 old-identifier scan: passed — rg 'CAP4K_AGENT_|CAP4K_PLAN_EVIDENCE_SCHEMA|CAP4K_RUNTIME|CAP4K_CAPABILITY_CONTRACT_FACTS_SCHEMA|cap4kVersion|cap4k.agent.|cap4k.plan-evidence|cap4k.capability-contract-facts' generator scripts --glob '!**/build/**' -> 0 hits; generator 主源码 cap4k/Cap4k/CAP4K 亦 0 hits
- A2 agent manifest contract: passed — KeelAgentSnapshotFunctionalTest 'analysis plan and agent snapshot form a bounded manifest-first dry run' 对真实 manifest.json 断言 schema=keel.agent.manifest.v1 且 keelVersion 非空；keel-generator-agent 与 keel-generator-api 测试套件全绿
- A3 capability contract facts: passed — export-capability-contract-facts.ps1 输出 build/keel/capability-contract-facts.json，schema=keel.capability-contract-facts.v3；validate-capability-contract.ps1 -> OK: capability contract facts align...；test-capability-contract.ps1 -> OK: validator tests passed
- A4 docs starter table: passed — docs/public/reference/agent-api.md 表 10 行（9 条 capability + integration-event-transport 汇总行）与 RuntimeAgentFactsCatalog 的 implementationModule/starterModule 逐行一致；该文件 cap4k-ddd- 0 命中
- A5 docs plan paths: passed — docs/public 内 build/cap4k/plan.json 与 build/cap4k/analysis-plan.json 0 命中；build/cap4k-code-analysis 引用 master=8 worktree=8
- A6 diagram design doc status: passed — 状态行改为 'C6 已实现（2026-12-11）'；§2 改为 'C6 之前的现状（历史）' 并声明 .mmd、renderMermaid()、drawing board 已按 §4 落地删除
- A7 parity and CLI behavior unchanged: passed — KeelGenerateParityTest keelGenerateMatchesExpectedTree 与 keelGenerateMatchesOverrideTree 通过；CliRenderTest、CliDeterminismTest 在 check 中通过
- A8 full gradle check: passed — gradlew --console=plain check -> BUILD SUCCESSFUL, 455 actionable tasks (139 executed, 316 up-to-date), 4m12s, 0 FAILED
- A9 D8 boundary sets unchanged: passed — master vs worktree 计数一致：cap4k.ddd. 29/29、cap4k.codeanalysis. 11/11、cap4k-event-type 1/1、CAP4K_EVENT_TYPE 28/28、CAP4K_PERSIST 4/4、CAP4K_FUNCTIONAL_REPO__ 21/21、/cap4k/ 路由类（排除 build 路径）23/23
- A10 skill active-term scan: passed — skill/scripts/checks/active-term-scan.ps1 exit 0，无 retired term 抛出
- 已知限制: docs/public 与 docs/keel 的散文品牌词（约 150 处 'Cap4k'）按 D1 不在本 change 范围，另做文档品牌 pass
- 已知限制: scripts/create-pr.ps1 的机器可读信封 schema 仍为 cap4k.pull-request-result.v1（工具信封，非生成器输出契约，未列入确认范围）
- 已知限制: build/cap4k/capability-contract-facts.json 为改动前的 gitignored 旧产物，沙箱策略拦截了删除；代码已不再写该路径
- 已知限制: docs/comet/archive/** 与 docs/superpowers/** 历史文档保持原样

## 阻塞项

_无。_

## 风险与跳过的工作

- docs/public 与 docs/keel 的散文品牌词（约 150 处 Cap4k）按 D1 明确不在本 change 范围
- scripts/create-pr.ps1 的机器信封 schema 仍为 cap4k.pull-request-result.v1（工具层，非生成器契约，未列入确认范围）
- gitignored 的 build/cap4k/capability-contract-facts.json 为改动前旧产物，删除被沙箱策略拦截；代码不再写该路径

## 之前的迭代

| 目标周期 | 迭代 | 尝试 | 结果 | 未解决项 | 摘要 | 完成时间 |
| ---: | ---: | ---: | --- | --- | --- | --- |
| 1 | 1 | 1 | pass | — | 十项验收全部独立复核通过：生成器与脚本旧标识归零，agent 契约整体迁移到 keel.*，capability facts 落 build/keel 且两个契约脚本通过，docs 的 starter 坐标与 plan 路径与代码事实一致，图视图文档状态纠正为 C6 已实现；全量 check 通过且运行时/设计契约边界集合与 master 逐条一致。 | 2026-12-11T03:28:30.425Z |



## 结论

十项验收全部独立复核通过：生成器与脚本旧标识归零，agent 契约整体迁移到 keel.*，capability facts 落 build/keel 且两个契约脚本通过，docs 的 starter 坐标与 plan 路径与代码事实一致，图视图文档状态纠正为 C6 已实现；全量 check 通过且运行时/设计契约边界集合与 master 逐条一致。
