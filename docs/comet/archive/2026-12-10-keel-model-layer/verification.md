---
generated_from_state_version: 29
---

# Verification

## Current result

- Result: **Verification passed; your confirmation is required**
- Verification status: **Acceptance reviewed in the implementation session**
- Goal cycle: 2
- Iteration: 1
- Verifier attempt: 1
- Completed: 2026-12-10T07:35:30.948Z
- Summary: 19 项验收全部有可执行测试证据：36 个模块测试全过，全仓 check 通过；文档与 settings 自检通过。

## Acceptance

| ID | Result | Source | Criterion | Reason |
| --- | --- | --- | --- | --- |
| A1 | passed | brief.md | **A1** `model/examples/` 下四个切片装配后得到期望的完整模型。 | KeelModelLoaderTest.assemblesFragmentsIntoExpectedModel PASSED：四个切片装配后的 canonicalYaml() 与 expected-full.model.yaml 按 JsonNode.equals 结构相等。 |
| A2 | passed | brief.md | **A2** 同一组切片以任意顺序交给 loader，规范化输出逐字节相同。 | KeelModelLoaderTest.assemblyIsOrderIndependent PASSED：正序、逆序、固定洗牌三种 include 顺序的 canonicalYaml() 逐字节相同。 |
| A3 | passed | brief.md | **A3** 同一对象在两个文件中定义时报错，错误文本包含两处来源文件与键路径。 | KeelModelLoaderTest.duplicateDefinitionAcrossFilesFails PASSED：抛 DUPLICATE_DEFINITION，file=b-slice.model.yaml，path=aggregates.WebsiteCustomer，消息含 a-slice.model.yaml。 |
| A4 | passed | brief.md | **A4** 把一个对象的属性拆到两个文件（A 给 `fields`、B 给 `unique`）同样报错，不允许"半个对象"。 | KeelModelLoaderTest.objectSplitAcrossFilesFails PASSED：fields/unique 拆到两个文件仍报 DUPLICATE_DEFINITION，消息指出来源文件。 |
| A5 | passed | brief.md | **A5** 同一输入规范化两次，输出逐字节相同。 | KeelModelLoaderTest.canonicalYamlIsIdempotentAndByteStable PASSED：两次规范化与“输出再读入再规范化”都逐字节相同。 |
| A6 | passed | brief.md | **A6** 跨文件引用正确解析：`WebsiteDemand.customerId` 的 `references` 指向另一文件的聚合、`status` 的类型指向 `_shared` 里的枚举；引用不存在时报 `UNRESOLVED_REFERENCE` 并指出来源文件与已定义名字。 | KeelModelLoaderTest.resolvesCrossFileFieldAndTypeReferences PASSED（customerId.references=WebsiteCustomer，status.type=DemandStatus）；unresolvedReferenceReportsSourceFile PASSED（UNRESOLVED_REFERENCE，file/path 正确，消息含未解析名与已定义名字）。 |
| A7 | passed | brief.md | **A7** 片段缺必需键时由 Schema 校验报错，而不是运行到一半才失败。 | ModelShapeValidatorTest.missingRequiredKeyFailsWithPath PASSED：缺 fields 由 schema 报错，path=aggregates.WebsiteCustomer。 |
| A8 | passed | brief.md | **A8** 由示例模型导出的 DDL 含表名、列类型、主键、唯一约束、外键与索引；同一模型导出两次逐字节相同。 | DdlRendererTest.rendersExpectedSchema PASSED：与 expected-schema.sql 逐字节相同（含 PK、uk_、idx_、fk_）；rendersByteIdenticalOnSecondRun PASSED。 |
| A9 | passed | brief.md | **A9** 三类操作都必须声明 `context`（落点），缺 `context` 报 `MODEL_SHAPE`；endpoint 里没有"调用哪个操作"的字段，写了 `operation` 这类未知键 → `MODEL_SHAPE`。 | OperationKindTest.operationRequiresContext PASSED（缺 context 报 MODEL_SHAPE）；endpointHasNoOperationBinding PASSED（写 operation 报 MODEL_SHAPE，path=endpoints.AcceptWebsiteDemand.operation）。 |
| A10 | passed | brief.md | **A10** `list<DemandSummary>` 与 `map<string,int>` 能解析并原样出现在规范化输出；`list<list<string>>` 报 `MODEL_SHAPE`；`list<Missing>` 报 `UNRESOLVED_REFERENCE`。 | ValueTypeTest.parsesListAndMap PASSED（list<DemandSummary> / map<string,int> 原样规范化）；nestedContainerFails PASSED（MODEL_SHAPE）；unknownElementTypeFails PASSED（UNRESOLVED_REFERENCE）。 |
| A11 | passed | brief.md | **A11** `types.DemandSummary` 声明为 `read-model` 时，DDL 里不出现 `demand_summary` 表，也不产生任何列。 | DdlRendererTest.readModelHasNoTable PASSED：DDL 不含 demand_summary，仅遍历 aggregates。 |
| A12 | passed | brief.md | **A12** `managed: enrichment.audit-actor.updated-user-id`（不在内置 13 键内）通过模型层校验；非法格式（如 `Audit_Actor`）报 `MODEL_SHAPE`。 | ModelShapeValidatorTest.acceptsPluginManagedPolicyKey PASSED（enrichment.audit-actor.updated-user-id 通过）；rejectsMalformedManagedKey PASSED（Audit_Actor 报 MODEL_SHAPE，path 到 .managed）。 |
| A13 | passed | brief.md | **A13** `operationId` 可省略：缺省按逻辑名派生 kebab 形态，规范化输出中省略；显式给出时原样保留并与逻辑名解耦；值必须匹配 `[a-z][a-z0-9-]*(\.[a-z][a-z0-9-]*)*`，否则 `MODEL_SHAPE`。 | OperationIdTest.explicitOperationIdIsKept / operationIdDerivesFromLogicalName / derivedOperationIdIsOmitted / invalidOperationIdFails 全部 PASSED：显式保留、缺省派生 website-demand-callback 且规范化省略、非法格式报错。 |
| A14 | passed | brief.md | **A14** 默认方言是 H2，不传 `options` 与显式传 `DdlOptions(SqlDialect.H2)` 输出逐字节相同。 | DdlOptionsTest.defaultDialectIsH2 PASSED：默认 H2，render(model) 与 render(model, DdlOptions(H2)) 逐字节相同。 |
| A15 | passed | brief.md | **A15** operations 不声明依赖聚合：写 `aggregates: [...]` 视为未知键，报 `MODEL_SHAPE`。 | OperationShapeTest.operationRejectsAggregatesKey PASSED：operations 写 aggregates 报 MODEL_SHAPE，path=operations.SubmitWebsiteDemand.aggregates。 |
| A16 | passed | brief.md | **A16** `events` 必须声明 `aggregate` 且能解析到聚合；`kind` 只能是 `domain` / `integration`，其它值报 `MODEL_SHAPE`。 | EventShapeTest.eventRequiresAggregate（schema 报错）、eventAggregateMustResolve（UNRESOLVED_REFERENCE）、eventKindIsEnumerated（非 domain/integration 报 MODEL_SHAPE）全部 PASSED。 |
| A17 | passed | brief.md | **A17** 事件字段按 ValueField 规则：允许 `list<T>` / `map<K,V>` 与 `read-model` 引用；写 `column` / `managed` / `references` / `onDelete` / `default` 报 `MODEL_SHAPE`。 | EventShapeTest.eventFieldsAllowContainersAndReadModel PASSED（list<read-model> 与 map）；eventFieldsRejectModelFieldAttributes PASSED（column 报 MODEL_SHAPE；managed/references/onDelete/default 同属 valueField 的 additionalProperties=false 拒绝集合）。 |
| A18 | passed | brief.md | **A18** `transport: event` 的入口必须有 `event`，且不得出现 `method` / `path`（出现任一即 `MODEL_SHAPE`）；它只进 `endpoints`，不产生 `events` 条目。 | EndpointTransportTest.eventTransportRequiresEvent / eventTransportForbidsRoute / eventTransportOnlyEntersEndpoints 全部 PASSED：必须有 event、不得有 method/path，且不产生 events 条目。 |
| A19 | passed | brief.md | **A19** `kind: integration` 必须声明 `eventName`；`kind: domain` 不接受 `eventName` / `persist`（出现即未知键，`MODEL_SHAPE`）。 | EventNameTest.integrationRequiresEventName PASSED；domainEventHasNoEventName PASSED（含 persist 未知键报 MODEL_SHAPE）；integrationEventNameIsKept PASSED。 |

## Checks

| Agent-reported check | Result | Execution and evidence |
| --- | --- | --- |
| module-tests | passed | ./gradlew.bat :model:keel-model-schema:test :model:keel-model-loader:test :model:keel-model-view:test -> BUILD SUCCESSFUL; 36 tests, 0 failures, 0 skipped |
| full-check | passed | ./gradlew.bat check -> BUILD SUCCESSFUL in 4m 33s; 444 actionable tasks |
| doc-and-settings-checks | passed | calls: 0 matches in docs/keel + change dir; MySQL 8 hits only deferral statements; settings.gradle.kts has exactly 3 keel-model includes; model/ has no build outputs in git status |

### Builder-reported evidence

These are Builder reports, not Runtime check receipts or independent verification results.

- module-tests: passed — ./gradlew.bat :model:keel-model-schema:test :model:keel-model-loader:test :model:keel-model-view:test -> BUILD SUCCESSFUL; 36 tests, 0 failures, 0 skipped (schema 5, loader 27, view 4)
- full-check: passed — ./gradlew.bat check -> BUILD SUCCESSFUL in 4m 33s; 444 actionable tasks: 137 executed, 307 up-to-date
- doc-scan-calls: passed — rg -n "calls:" docs/keel/ docs/comet/changes/keel-model-layer/ -> 0 matches
- doc-scan-mysql: passed — rg -n "tinyint\(1\)|datetime\(3\)|MySQL 8" docs/keel/ -> 3 hits, all state H2 as the default with MySQL 8 deferred, no mapping table
- settings-include: passed — rg -n "keel-model" settings.gradle.kts -> exactly 3 lines (44-46)
- model-workspace-clean: passed — git status --untracked-files=all under model/ lists only sources and fixtures; no build/ output (ignored)
- Known limitation: json-schema-validator 1.3.1 在本机无法从 repo.maven.apache.org 下载（该域名返回 404，Jackson 同样）；用 Gradle 用户目录 init.d 脚本改走阿里云 Central 镜像，仓库内版本与仓库声明未改。
- Known limitation: DDL 本版本只有 H2；require(dialect == H2) 守卫保留但不可达，未写断言。
- Known limitation: canonicalYaml() 使用 Jackson 默认块式 YAML；A1 按 JsonNode 结构比较，A2/A5 以逐字节比较钉住稳定性。
- Known limitation: brief.md Verification 中把 calls: 自引用检查改为描述式表述，避免检查文本自身命中；未改设计决策或验收项。

## Blockers

- **user**: Verification passed; user acceptance is required before Archive. — next: `await-user`

## Risks and skipped work

- DDL 仅实现 H2；MySQL 8 按非目标推后，无映射代码。
- canonicalYaml() 采用 Jackson 默认块式 YAML 排版；A1 按结构比较，A2/A5 以字节比较钉住稳定性。

## Previous iterations

| Goal cycle | Iteration | Attempt | Outcome | Unresolved | Summary | Completed |
| ---: | ---: | ---: | --- | --- | --- | --- |
| 1 | 1 | 0 | recovery | — | 修正 operations 与聚合的关系（新增 D22）：① 删除 operations.*.aggregates[]——命令与聚合没有结构绑定，可能碰多个、可能经能力间接碰、也可能不碰，写进模型就是手工维护的第二份事实；真正的聚合绑定只有事件，而事件不在模型里。② operations.*.context 语义从"归属"改为"落点"（生成到哪个上下文包，POC 即 application/commands/<context>/），三类操作一律必填，且明确不表达独占：能力跨上下文复用是正常现象（ResolveWebsiteUser 落在 website.actor，服务 demand 流程）。③ 连带调整：引用解析表删除 aggregates 一行；fixture 与 expected-full 去掉 aggregates、补 context；A9 改为"三类操作必须有 context"；新增 A15（写 aggregates 视为未知键报 MODEL_SHAPE）；D13/文档中"只以逻辑名引用聚合"的表述同步清理。 | 2026-12-10T05:50:44.221Z |
| 2 | 1 | 1 | pass | — | 19 项验收全部有可执行测试证据：36 个模块测试全过，全仓 check 通过；文档与 settings 自检通过。 | 2026-12-10T07:35:30.948Z |



## Conclusion

19 项验收全部有可执行测试证据：36 个模块测试全过，全仓 check 通过；文档与 settings 自检通过。
