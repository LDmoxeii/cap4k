# Gradle Plugin

pipeline plugin id：

```kotlin
plugins {
    id("io.github.ldmoxeii.keel.pipeline")
}
```

如果项目通过 version catalog 管理 plugin，也可以用别名；公开合同仍是 plugin id `io.github.ldmoxeii.keel.pipeline`。

<!-- CAPABILITY_CONTRACT:PUBLIC_TASKS -->
## 公开任务

| Task | Mutation boundary | Live external input | 主要输入 | 主要输出 |
| --- | --- | --- | --- | --- |
| `keelAgentSnapshot` | `build_evidence_only` | `false` | 已解析 Gradle configuration、本地 inputs 与既有 evidence | `build/keel/agent/` manifest-first snapshot |
| `keelPlan` | `build_evidence_only` | `true` | `model/` 下的模型切片、enum manifest、value-object manifest、keelPipeline 扩展 jar | `build/keel/plan.json` |
| `keelGenerate` | `managed_outputs` | `true` | source-generation plan | 写出 source-generation plan 中的文件 |
| `keelGenerateSources` | `managed_outputs` | `true` | generated source/resource task config | `<module>/build/generated/keel/main/kotlin` 与 `<module>/build/generated/keel/main/resources` |
| `keelUpdate` | `managed_outputs` | `true` | `keel.lock`、模型切片、当前与历史生成器 | 重写 `SHARED` 产物（三方合并），校验 `OWNED` 产物，冲突以标记保留 |
| `keelAccept` | `managed_outputs` | `true` | `keel.lock` 与已解决冲突的产物 | 推进 `keel.lock` 到当前模型 commit 与生成器版本 |
| `keelAnalysisPlan` | `build_evidence_only` | `false` | `analysis.inputDirs` | `build/keel/analysis-plan.json` |
| `keelAnalysisGenerate` | `managed_outputs` | `false` | analysis plan | 导出固定根下的 Flow JSON、archify candidates 与 detail 子图 |
<!-- /CAPABILITY_CONTRACT:PUBLIC_TASKS -->

`build/keel/*` 是 `build/` 下的本地 generated evidence，不是 committed source truth。

## 最小 Source Generation 入口

构建脚本只声明 plugin，配置全部来自项目根的 `keel.yaml`：

```kotlin
plugins {
    id("io.github.ldmoxeii.keel.pipeline")
}
```

```yaml
project:
  basePackage: com.acme.demo
  layout: multi-module
modules:
  domain: demo-domain
  application: demo-application
  adapter: demo-adapter
types:
  enumManifests: [design/enums.json]
  valueObjectManifests: [design/value-objects.json]
model:
  dir: model
  include: ["*.model.yaml"]
analysis:
  inputDirs: [build/cap4k-code-analysis]
regeneration:
  lockFile: keel.lock
```

`sources` 已从 `keel.yaml` 移除：模型是唯一生成输入，写 `sources` 会得到 `CONFIG` 错误。

同一份 `keel.yaml` 也是 CLI `keel render` 的输入。构建期扩展 jar 通过 `keelPipeline` 配置声明：

```kotlin
dependencies {
    keelPipeline(files("codegen/plugins/enum-translation.jar"))
}
```

`keel.yaml` 的完整键集见 [keel.yaml reference](keel-yaml.md)。

## 任务边界

| Boundary | 说明 |
| --- | --- |
| `keelAgentSnapshot` | read-only project/capability inspection；默认不连接 live external source。 |
| `keelPlan` / `keelGenerate` | ordinary source generation，读取模型切片和 type manifests。 |
| `keelGenerateSources` | 输出 `GENERATED_SOURCE` 与 `GENERATED_RESOURCE`，roots 分别在 `<module>/build/generated/keel/main/kotlin` 与 `<module>/build/generated/keel/main/resources`。 |
| `keelUpdate` / `keelAccept` | 再生成与显式确认：按 lock 重渲染后三方合并 `SHARED` 产物、校验 `OWNED` 产物，冲突解决后由 `keelAccept` 推进 lock。 |
| `keelAnalysisPlan` / `keelAnalysisGenerate` | analysis/observation path，使用 source id `ir-analysis` 和 generator id `flow`；输出固定在 `build/keel/views/flows/`。 |

新项目结构由官方 GitHub Template 或团队自己的模板/人工流程建立；pipeline plugin 不提供项目初始化 task。
