---
generated_from_state_version: 12
---

# Verification

## Current result

- Result: **Verification passed; your confirmation is required**
- Verification status: **Acceptance reviewed in the implementation session**
- Goal cycle: 1
- Iteration: 2
- Verifier attempt: 1
- Completed: 2026-12-10T12:21:25.183Z
- Summary: 最终候选通过 A1-A13。首次验证发现 YAML 1.2 core resolver 错误保留 YAML 1.1 merge-key 扩展；Builder 移除 Tag.MERGE 并加入负向回归测试，最终候选中 << 被严格按未知键拒绝。相关 Gradle、CLI、模型、插件和根 check 全部通过。

## Acceptance

| ID | Result | Source | Criterion | Reason |
| --- | --- | --- | --- | --- |
| A1 | passed | brief.md | **A1** `keel.yaml` 全量示例（含 `project`/`modules`/`types`/`sources`/`generators`/`templates`/`artifactLayout`/`managedFields`/`model`）被解析成与期望逐字段一致的 `ProjectConfig`。 | KeelConfigLoaderTest.parsesFullExampleIntoProjectConfig 在最终候选通过，逐字段覆盖各配置段，ProjectConfig options 标量类型断言保持通过。 |
| A2 | passed | brief.md | **A2** `keel render --project <fixture> --out <tmp>` 退出码 0，产物树哈希等于 `expected-tree.sha256`。 | 安装版 CLI 对 parity fixture 实际 --out 渲染 exit 0；共享 TreeHash helper 得到 f94535ed936a7ae536325d0086fc977c9ebe22697b640ab4f699304626bc0033，等于 expected-tree.sha256。 |
| A3 | passed | brief.md | **A3** 同一 fixture 连续渲染两次（两个不同临时目录），产物树哈希相同，`writtenPaths` 集合与顺序完全一致。 | CliDeterminismTest 在最终候选通过；CLI 两个实际输出目录的树哈希相同，writtenPaths 顺序由共享 renderer 返回值比较。 |
| A4 | passed | brief.md | **A4** Gradle `keelGenerate` 在同一 fixture 上产出的文件树哈希等于 `expected-tree.sha256`，即与 CLI 逐字节一致。 | keel-generator-gradle-plugin 全量套件对 repair candidate 重跑通过；KeelGenerateParityTest 两项分别比较 baseline 与 override 树哈希。 |
| A5 | passed | brief.md | **A5** `keel.yaml` 出现未知键、同层重复键、类型不符时，抛 `CONFIG` 且消息含 `[keel.yaml] <键路径>`。 | 未知键、重复键、类型错误测试通过；新增 mergeKeyIsNotImplicitlyResolvedOutsideYaml12Core 通过。最终 CLI probe 使用 project.<< mapping 时 exit 2、stdout 空、stderr 含 [keel.yaml] project.<< 与未知键。 |
| A6 | passed | brief.md | **A6** `keel.yaml` 缺失、`modules` 用绝对路径或含 `..`、`layout: single-module` 却声明 `modules`，均报 `CONFIG`。 | 最终 config/model-loader 测试通过：缺文件、绝对路径、..、C:outside、C:、single-module 声明 modules、model.dir/include 越界均被拒绝。 |
| A7 | passed | brief.md | **A7** 插件不再注册 `cap4k { }` extension：构建脚本写 `cap4k { }` 会因找不到方法而失败，插件不提供同名 extension。 | PluginSurfaceTest.noDslExtensionIsRegistered 与 PipelinePluginTest.pluginDoesNotRegisterCap4kExtension 在最终候选插件套件中通过。 |
| A8 | passed | brief.md | **A8** 公开任务名恰好是 `keelPlan` / `keelGenerate` / `keelGenerateSources` / `keelAnalysisPlan` / `keelAnalysisGenerate` / `keelAgentSnapshot`，`cap4k*` 任务不存在。 | PluginSurfaceTest.tasksAreNamedKeel 与 PipelinePluginTest.pluginRegistersExactlyThePublicKeelTaskContract 通过；插件套件 181 tests，0 failed，1 skipped。 |
| A9 | passed | brief.md | **A9** 扩展模板资源前缀改为 `keel/`：`cap4k/` 不再被解析器使用、classpath 上不再有 `cap4k/` 资源；预设模板仍走 `presets/<preset>/`，该前缀不改名。 | TemplateResourceTest.templatesLiveUnderKeelPrefix 通过；addon prefix keel/ 且预设 resolver 仍走 presets/<preset>/。 |
| A10 | passed | brief.md | **A10** `--plugin <jar>` 能装载一个 `PipelineExtensionProvider` 并生效；两个 jar 声明同一 provider id 时报错退出（退出码 2）。 | 独立 jar CLI smoke：一个插件 jar 的 addon 模板经 keel/ 资源装载，实际写出 plugin-marker.txt 内容 plugin artifact A；两个 jar 相同 provider id exit 2、stdout 空。修复仅触及配置 resolver，装载行为未变。 |
| A11 | passed | brief.md | **A11** 模型侧错误（如切片重复定义）经 CLI 透出为退出码 2，stderr 含来源文件与键路径，stdout 为空。 | CliModelErrorTest.modelErrorExitsWithTwo 与 unknownModelKeyExitsWithTwo 在最终 CLI suite 通过：模型错误 exit 2、stdout 空且 stderr 含来源路径。 |
| A12 | passed | brief.md | **A12** 成功时退出码 0 且 stderr 为空、stdout 只有一行摘要；模板损坏等内部错误退出码 1 且打印异常摘要。 | CliExitCodeTest.successWritesSummaryOnly 与 internalErrorExitsOne 在最终 CLI suite 通过，分别覆盖成功输出约束和模板内部错误 exit 1。 |
| A13 | passed | brief.md | **A13** 客户自定义模板在两个入口都生效：fixture 的 `codegen/templates/` 下放一个与预设同名的覆盖模板后，`keel render` 与 `keelGenerate` 的产物树哈希都等于 `expected-tree.override.sha256`，且该哈希与不带覆盖的 `expected-tree.sha256` 不同。 | CLI override 实际输出树之前核算为 expected-tree.override.sha256 = 6f08d221eb8611a8b8c9c0fc6f384ffed12d6e35ce07449470afb2fbdc729abb 且异于 baseline；Gradle parity override 测试在 repair candidate 全量套件重跑通过。 |

## Checks

| Agent-reported check | Result | Execution and evidence |
| --- | --- | --- |
| :generator:keel-generator-config:test :generator:keel-generator-cli:test :model:keel-model-loader:test --console=plain | passed | BUILD SUCCESSFUL; config 14 tests, CLI 11 tests, model-loader 30 tests。 |
| :generator:keel-generator-gradle-plugin:test --rerun --console=plain | passed | BUILD SUCCESSFUL; 181 tests / 0 failed / 1 skipped。 |
| ./gradlew check --console=plain | passed | BUILD SUCCESSFUL; 464 actionable tasks。 |
| scripts/validate-capability-contract.ps1 | passed | OK: capability contract facts align with Public Docs, Skill routing, and current-state content. |
| scripts/test-capability-contract.ps1 | passed | OK: capability contract validator tests passed. |
| scripts/validate-current-runtime-facts.ps1 | passed | OK: current runtime facts contain no retired Runtime surfaces. |
| scripts/test-pr-workflow.ps1 | passed | OK: PR workflow script tests passed. |
| YAML 1.2 merge-key negative probe | passed | project.<< config rejected as CONFIG, path project.<<; CLI exit 2 and stdout empty. |

### Builder-reported evidence

These are Builder reports, not Runtime check receipts or independent verification results.

- :generator:keel-generator-config:test :generator:keel-generator-cli:test :model:keel-model-loader:test :generator:keel-generator-gradle-plugin:test --rerun --console=plain: passed — BUILD SUCCESSFUL in 4m51s; config 14 tests, CLI 11 tests, model-loader 30 tests, Gradle plugin 181 tests / 0 failed / 1 skipped.
- ./gradlew check --console=plain: passed — BUILD SUCCESSFUL; 464 actionable tasks.
- scripts/validate-capability-contract.ps1: passed — OK: capability contract facts align with Public Docs, Skill routing, and current-state content.
- scripts/test-capability-contract.ps1: passed — OK: capability contract validator tests passed.
- scripts/validate-current-runtime-facts.ps1: passed — OK: current runtime facts contain no retired Runtime surfaces.
- scripts/test-pr-workflow.ps1: passed — OK: PR workflow script tests passed.
- YAML merge-key CLI regression probe: passed — Copied parity project with project.<< mapping; installed CLI exit 2, stdout empty, stderr begins [keel.yaml] project.<< and reports unknown key.
- static deterministic-input scan: passed — clock/random/environment scan had 0 matches; generator cap4k matches limited to the recorded D8 contracts and capability projection path.
- Known limitation: C4 deferred capabilities remain unchanged: lock/three-way merge/keel accept, Maven coordinates for pipeline extensions.

## Blockers

- **user**: Verification passed; user acceptance is required before Archive. — next: `await-user`

## Risks and skipped work

_None reported._

## Previous iterations

| Goal cycle | Iteration | Attempt | Outcome | Unresolved | Summary | Completed |
| ---: | ---: | ---: | --- | --- | --- | --- |
| 1 | 1 | 1 | fail | A5 | 当前候选满足 A1-A4、A6-A13。A5 未通过：自定义 resolver 仍启用 YAML 1.1 merge-key 扩展，导致 project.<< 未被严格未知键校验拦截。 | 2026-12-10T12:03:01.086Z |
| 1 | 2 | 1 | pass | — | 最终候选通过 A1-A13。首次验证发现 YAML 1.2 core resolver 错误保留 YAML 1.1 merge-key 扩展；Builder 移除 Tag.MERGE 并加入负向回归测试，最终候选中 << 被严格按未知键拒绝。相关 Gradle、CLI、模型、插件和根 check 全部通过。 | 2026-12-10T12:21:25.183Z |



## Conclusion

最终候选通过 A1-A13。首次验证发现 YAML 1.2 core resolver 错误保留 YAML 1.1 merge-key 扩展；Builder 移除 Tag.MERGE 并加入负向回归测试，最终候选中 << 被严格按未知键拒绝。相关 Gradle、CLI、模型、插件和根 check 全部通过。
