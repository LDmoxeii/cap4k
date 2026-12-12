# Analyzer Evidence Model 合同

## 目标与权威边界

Analyzer 的代码观测与结构核验都提供证据，不注册为 Generator 声明来源。编译器因果 Graph、CLI tree-sitter 观测和 IR 结构核验各自使用独立证据，不能彼此填补缺失事实。

## 编译器 Graph transport

因果 Graph 使用 `nodes.json` 与 `rels.json`；`AnalyzerSnapshot.graph` 投影到 `CanonicalModel.analysisGraph`。每个输入目录保有稳定的来源标识，公开输出不得把外部临时绝对路径当作长期标识。

## Graph 分区

- 最小事实粒度为稳定 node identity 和 directed relationship identity。
- Graph 可以保留 Query、Capability、Validator、read-side dependency 和其他低层技术关系；它们保留在 Graph 不代表进入默认 causal Flow。
- 默认业务因果入口按触发来源解释为 Actor、Event、Time 三类，但分类不是封闭 NodeType allowlist。每个当前支持入口都必须由生产 Analyzer 观察到实际代码节点及明确 relationship evidence；未来 adapter 通过新增真实 detector 扩展，不由 Flow、文档或 generic fallback 猜测。
- Actor 当前生产 evidence 包含三类真实 entry：annotated Spring HTTP Controller method、typed `EndpointMvcBinding` Spring MVC Provider registration，以及 typed `EndpointRpcProviderBinding` RPC Provider registration。Endpoint detectors 必须把 registration 与 generated operation/Request evidence及独立 Provider `EndpointHandler` 的显式 Command/Query invocation关联，不得假设 binding 与 Handler 同类/同文件。Consumer RPC proxy不是入站Actor evidence。GraphQL、CLI、Admin 与 workflow task 属于 Actor 概念家族，但在没有对应 Analyzer detector 前不得声明为当前支持。
- Event 当前生产 evidence 为无上游 Inbound Integration Event 经实际 `@EventListener` Handler 到 Command。Domain Event Handler、outbound Integration Event 和有上游 Integration Event 是已有因果链 continuation，不是新入口。
- Time 当前生产 evidence 为带 `org.springframework.scheduling.annotation.Scheduled` 的实际 method。Analyzer 必须使用该 method 的稳定 identity，生成 `temporaltriggermethod` node；当方法直接发送 Command 时生成 `TemporalTriggerMethodToCommand` relationship。只执行 Query、Capability 或纯技术逻辑的 scheduled method 不产生默认 causal entry evidence。
- `commandsendermethod` NodeType 与 `CommandSenderMethodToCommand` RelationshipType 完全删除。普通未分类方法即使直接发送 Command，也不得生成 generic sender node、relationship、alias、deprecated value 或迁移桥；需要成为入口时必须先实现明确 trigger detector。
- typed Endpoint HTTP entry 的 Graph node type MUST be `endpointhttpbinding`，stable node identity MUST derive from binding kind plus referenced operation identity，并保留真实 method/route作为安全的静态 evidence而不得包含credential/header value。Command mapping MUST use `EndpointHttpBindingToCommand`; Query mapping MUST use `EndpointHttpBindingToQuery`。两类relationship都由Analyzer观察Provider Handler的显式调用后投影，不由binding mapper直接dispatch或名称猜测产生。
- Endpoint contract declaration、Provider Handler单独存在、Consumer remote Handler/client artifact、local `Mediator.endpoints` dispatch、copied operation literal或缺失真实typed registration都不得产生Endpoint HTTP/RPC Provider node或上述relationships。同一个WebMvc.fn binding不得再被annotated Controller detector重复观察；ordinary Controller detector行为保持不变。
- typed Endpoint RPC Provider entry 的 Graph node type 为 `endpointrpcproviderbinding`，稳定 identity 为 `endpoint-rpc:<serviceId>:<operationName>`。Analyzer 以直接 `OPERATION_NAME` 引用、Request/Response owner、真实 registration 与 Provider Handler 显式调用作为证据；Command / Query mapping 分别使用 `EndpointRpcProviderBindingToCommand` / `EndpointRpcProviderBindingToQuery`。
- 同一 node identity 的 `name`、`fullName`、`type` 必须一致；去重与冲突处理必须稳定。
- Pipeline Flow 只消费 Graph，不从漂移、字段或其他投影推断关系。
- Graph 不是通用 Kotlin AST、CFG 或 runtime trace，也不证明业务设计正确或运行时顺序。
- Relationship 以稳定的 from/to/type/label identity 去重；任何丢失 endpoint 或无效 identity 必须形成 Graph diagnostic，不得由其他分区补齐。


## Agent analysis wire

`keel.agent.analysis.v3`（`schemaVersion: 3`）只提供 `graph` 和 `drift` 两个分区，并保留状态、计数、来源、证据新鲜度、计划/可用输出和诊断。`drift` 直接复用 `verify` 的 IR 核验清单，不能作为因果 Graph 节点或边。缺失、无效及未配置的证据必须可区分，不能报告为完整。

## 能力传播与验证

从生产描述符、实际 detector、归属和输出合同派生 CapabilityContractFacts、AgentFacts、Public Docs 和 Skill。验证覆盖真实编译器 Graph detector（含 HTTP、RPC、Event、Time 及非入口反例）、跨输入合并和冲突、Agent wire 以及与结构核验的边界。`verify` / `observe` 的解析器、范围、退出码与只读行为遵循 `code-model-verification`。
