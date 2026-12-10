# A11 Archify Finalize 回执（keel-diagram-view）

本目录保存 A11 要求的手工 archify `finalize` 回执，仅作交付证据，不进入 CI。

## 输入

候选文件由真实生成产物直接复制，未做任何手工修改：

- 来源 fixture：`generator/keel-generator-gradle-plugin/src/test/resources/functional/flow-causal-chain-sample`
- 生成任务：`cap4kAnalysisPlan` + `cap4kAnalysisGenerate`（功能测试 `cap4kAnalysisGenerate keeps the complete inbound causal chain in one flow`）
- 生成位置：功能测试临时工程下的 `build/keel/views/flows/`
- 入口：`MediaProcessingCompletedIntegrationEvent`（integration event），主干含 3 个 `role=detail` 折叠节点

## 命令

```powershell
node C:\Users\LD_moxeii\.agents\skills\archify\bin\archify.mjs finalize architecture `
  <candidate>.architecture.json <candidate>.html --quality standard --json
```

4 个候选依次执行：先渲染 3 个 detail 候选，最后渲染入口候选，使入口 `drilldowns[].href` 指向的 HTML 与入口 HTML 位于同一目录。

## 结果

全部 `status=pass`，`validate` / `deliver` / `check` / `browser-check` 四道门禁均为 `pass`，`diagnostics` 为空。

| 候选 | specification sha256 | artifact sha256 |
|---|---|---|
| `mediaprocessingcompletedintegrationevent.architecture.json` | `53d1eb96c225f205664cfaa0da93524bf5c3dece8725bf9f1733e1b8d326d9b0` | `bcaf2e04c4f5db0f7ec3f3948a0be28ac780d0fc63281e8ddc9baf278c71ef9d` |
| `1c296fd88424.architecture.json` | `24f501c96a7bc570fd2fee0e3c6f784565ab3f9c80122b26990408396e3f7ade` | `1ebeb1d730eda172ed9ef7653f83afe4970cce90db5c92b64a651fdd07cccc0a` |
| `2d7047ccf3fb.architecture.json` | `380a1bc5b60ae9ff16d2a66ac43a25b9b7622289c0352a6eb3e53aa054d779ce` | `4442fbb75413cd630d127d4af57114e282215b476ebd1945f677b5ee55deb2d8` |
| `39204a1edb4c.architecture.json` | `d66556dbc6d6b603a8a2038d4ed8c4a388f24a1bc097bcb6d39445a539ad4777` | `ecb7740d4564175130b2b40cbfec3f7dc31884e20720430e45a43b4108d5f226` |

逐份回执见同目录 `*.finalize-summary.json`。

## 与 brief 的契约取舍

1. **`layout`**：archify 的布局校验在缺少 `layout.mode` 时按“自由摆放”处理，要求每个组件带 `pos`。因此 candidate 写 `"layout": {"mode": "auto"}`，不写 `pos`/`size`；这是 archify 文档中“交给渲染器自动布局”的表达方式。
2. **`components[].id`**：archify schema 约束 `^[a-zA-Z][a-zA-Z0-9_-]*$`，分析器节点 id（如 `demo.CatalogSchedule::refresh`）不合法。candidate 使用确定性安全编码并追加原始 id 的 SHA-256 前 8 位；flow 契约（`flow.json` / `detail/*.json`）保留原始 id 不变。
3. **`drilldowns[].href` 与 detail `meta.output`**：archify 要求 drilldown 目标必须是同一目录下的 `filename.html`，不允许 `/`、`../` 或 scheme。因此 detail 候选的 `output` 与入口 `href` 均为 `<detailId>.html`，渲染时与入口 HTML 同目录；JSON 产物仍按 brief 落在 `detail/<detailId>.json` 与 `detail/<detailId>.architecture.json`。
