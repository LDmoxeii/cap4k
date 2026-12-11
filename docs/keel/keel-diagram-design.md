# Keel 图视图设计（原 flow + drawing board）

> 状态：C6 已实现（2026-12-11）。承载 D-039、D-044。
> 模型层见 [keel-model-design.md](./keel-model-design.md)；结构核验见 [keel-structure-verification-design.md](./keel-structure-verification-design.md)。

## 1. 结论

三句话：

1. **drawing board 取消。** 它产出的是"按 tag 分组的元素清单"，而模型里本来就有这些元素；注解消失后它更没有输入来源。
2. **flow 保留并升级**为图生成器，产出"每个入口一张调用图"。
3. **不产 Mermaid。** 唯一的视觉产物是 archify 渲染的 HTML；Mermaid 手拼那条路直接删掉。
4. **所有图产物都是派生物**，落 `build/keel/views/flows/`，**不进 git**。
5. **只画命令流程。** 入口是 command 的图才产出；纯查询入口不产图。命令内部的读取步骤照常出现在图里——"只关注命令流程"不等于"命令里没有读"。
6. **边全部来自分析器。** 模型里没有 `endpoints.*.operation`，也没有 `operations.*.calls`：一个入口可能先查若干次再发命令，这条链只有代码知道。模型只提供端点的契约标识（`operationId`），按路径给入口节点贴标签。

## 2. C6 之前的现状（历史）

以下是 C6 之前的实现形态，只作为改动依据保留；现已按 §4 全部落地——`.mmd` 产物、`renderMermaid()` 与 drawing board 生成器都已删除。

| 生成器 | 输入 | 输出 | 性质 |
|---|---|---|---|
| flow | `analysisGraph`（编译器插件产出的调用图） | 每入口 `.mmd` + `.json`，加 `index.json` | 真图 |
| drawing board | `drawingBoard` / `aggregateStructure`（来自注解） | per-tag `drawing_board_*.json` | 清单，不是图 |

两者都在 ANALYSIS lane，都依赖 `pipeline.source.ir-analysis`。flow 的 Mermaid 文本由 `FlowGraphSupport.renderMermaid()` 在 Kotlin 里手拼字符串，模板只有一行 `{{ mermaidText | raw }}`。

## 3. 保留什么

flow 里真正有价值的是**语义规则**，不是渲染：

- 入口检测：Spring HTTP 方法、MVC/RPC 绑定、入站集成事件、`@Scheduled`；
- 入口检测与"这张图回答什么问题"的语义；
- 环保留；
- 每入口一张图 + 索引。

**路径收缩要改性质，不是原样保留。** 现在的 `Hidden: Command Handler / Domain Event Handler / Entity Method` 是**写死的隐藏**——之所以这么写，是因为当时的渲染器（Kotlin 手拼 Mermaid）画不下完整图，只能删信息换可读性。

渲染交给能分层的工具之后，同一件事可以换个做法：**折叠而不是删除**。主干图上一个"细节"节点，点进去是第二层图。信息还在，只是下沉了一层。收缩规则也从生成器硬编码变成视图配置——不同读者可以选择下钻深度。

## 4. 改什么

| 项 | 现状 | 之后 |
|---|---|---|
| drawing board | 独立生成器 | 删除，职责并回模型与图 |
| 图数据 | 只作为渲染的中间值 | 落成 `flow.json`，typed、确定性 |
| 渲染 | Kotlin 拼 Mermaid 字符串 | 数据 → candidate JSON → archify 出 HTML；`renderMermaid()` 删除 |
| 路径收缩 | 硬编码隐藏 handler | 分层折叠 + 下钻 |
| 输出位置 | 项目根 `flows/` | `build/keel/views/flows/` |
| 进入 git | 是 | **否** |

图不进 git 的理由：每次模型改动都会产生渲染差异，噪音大而信息量低。需要看的时候重新生成即可——它本来就是派生物（D-039）。

## 5. 数据契约

```json
{
  "entry": { "id": "…", "label": "DailyMerchantSettlementScheduler::settlePreviousBusinessDay" },
  "trigger": "temporal | http | rpc | event",
  "nodes": [{ "id": "…", "label": "…", "role": "trigger|command|domain_event|integration_event" }],
  "edges": [{ "from": "…", "to": "…", "kind": "temporalTriggerMethodToCommand|…" }],
  "details": [{ "id": "…", "label": "处理细节", "nodes": [], "edges": [] }],
  "digest": "sha256:…"
}
```

`details` 是折叠点展开后的子图。主干图只引用 id，子图按需单独落文件（`flows/detail/<id>.json`），这样主干保持小、下钻才有内容。

确定性要求：节点与边排序、id 稳定生成、无时间戳。同一份调用图必须产出字节相同的数据——否则它会污染 diff，也会让缓存失效。

`digest` 用于判断"这张图变了没有"，不需要内容比对。

**边全部来自代码，模型不参与。**

- 每个 hop 都来自分析器的调用图，是代码的实际调用关系。
- 模型里既没有 `operations.*.calls`，也没有 endpoint → operation 绑定：一个入口可能先多次查询、再发一个命令，单值字段必然说谎，列表又等于在模型里重建调用边。
- 模型只做标签：按路径匹配 `endpoints`，用 `operationId` 给入口节点起业务名；匹配不到就用 `方法 路径`。
- 因此图反映的是**代码实际怎么调**，不是模型希望它怎么调。模型与代码不一致时，是结构核验要报的漂移，不是图要去补的边。

## 6. 节点标签从哪来

删掉注解后，调用图节点只有 `类名::方法名`。标签来源改成**模型优先，类名兜底**：

1. 节点类名在模型里能匹配到聚合 / 操作 / endpoint → 用模型的业务名；
2. 匹配不到 → 用类名。

注意这是"按名字匹配"，不是"从代码读身份"——模型仍是唯一来源，匹配失败只是标签退化，不构成漂移。

## 7. 与 archify 的分工

**渲染整体交给 archify，Keel 不碰。**

| 层 | 谁做 | 产物 |
|---|---|---|
| 图数据 | Keel | `flow.json`（确定性，唯一契约） |
| candidate 映射 | Keel | archify 的 `*.architecture.json` |
| 校验 + 渲染 | archify `finalize` | `*.html`（validate / deliver / check / browser-check 四道门） |

连"二开"都不一定要：archify 的输入就是 candidate JSON，Keel 直接写这个文件即可，它是纯输入输出，不需要嵌它的内部渲染器。只有需要定制主题或新增图类型时才考虑 fork（Apache-2.0，允许）。

这么分之后，"折叠 → 下钻"用的正是 archify 的跨图导航：节点带 `drilldowns` 指向子图 HTML，一个子图显示角标、多个子图走 Passport 列表。**收缩规则的数据化正好落在它的能力上。**

archify 还有一处将来会用到：**PR review 模式**（three-dot diff、merged superset + change markers）。

但**本阶段不做**：验收目前以读代码为准，图的变更高亮不是刚需。数据契约里已经留了位置，将来只需在 Base/Theirs 两份 `flow.json` 上做集合差。

## 8. 非目标（本阶段）

- **变更图**（Base/Theirs 差异高亮）：后置。
- **查询用例的独立图**：不产。查询没有"经手了哪些命令"这条链，画出来只有一层。
- **无 Mermaid 兜底。** 想看渲染结果就装 Node 跑 archify；不装就只能看 `flow.json`。当前只有一个使用者，不为此多维护一条渲染路径。
- **从模型补调用边**：不做。模型没有 `calls`，调用关系只信分析器。
- 自研渲染器：布局、主题、导出交给专业工具。

## 9. 验证用例

1. 一个 `@Scheduled` 入口 → 产出 1 个 `flow.json` + `index.json` + 1 个 candidate JSON。
2. 索引里的条目与实际文件一致。
3. 同一输入连续生成两次 → 字节相同。
4. 没有 `analysisGraph` → 不产图、不报错、记一条跳过原因。
5. 图产物不出现在 git 状态里（被 ignore 覆盖）。
6. 入口是纯查询（`kind: query`）→ 不产图，记一条跳过原因（`not-a-command-entry`）。
7. 入口是定时任务（`@Scheduled`）而不是 HTTP/RPC → 仍出图，第一跳是 `schedule → command`，不要求 endpoint 绑定。

## 10. 不做

- 不做变更高亮（本阶段）。
- 不把图放进源码目录。
- 不用图替代代码 review。

