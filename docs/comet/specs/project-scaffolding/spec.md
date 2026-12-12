# 工程脚手架合同

## 目标

`keel new` 是 Keel 的冷启动入口：从一个随发行版发布的 archetype，在空目录生成可直接编译的多模块 Spring Web 工程。`cap4k-template` 仓库不再存在，模板不再作为独立产品维护。

## 产品边界

- 只生成骨架、构建脚本、`keel.yaml` 与初始模型切片，不生成业务代码。
- archetype 与 CLI 同版本发布，不再有独立的模板仓或模板版本线。
- 生成工程只使用 `com.only4.keel` 坐标；生成物若引用 only-engine 的运行时常量，该依赖同时写入基线。
- 依赖基线取最小可编译集：生成物直接引用的模块 + Spring Boot Web/JPA + 测试基线。security、openapi、actuator、observability 不在基线内。

## 命令

```text
keel new --project <dir> [--group <g>] [--artifact <a>] [--package <p>] [--name <n>]
```

## 行为要求

- **R1** 目标目录不存在时创建；存在且非空时失败，不覆盖任何既有文件。
- **R2** 生成 `settings.gradle.kts`、gradle wrapper、根 `build.gradle.kts`、`contract` / `domain` / `application` / `adapter` / `start` 五个模块、`keel.yaml`、`model/_shared.model.yaml`。
- **R3** 生成的 `keel.yaml` 不含 `sources`，`model.dir` 指向 `model`。
- **R4** 生成完成后 `./gradlew build` 通过，不需要人工补依赖。
- **R5** 坐标与包名默认由目录名派生，可被参数覆盖；派生结果必须是小写 kebab 或点分形式。
- **R6** 与 `render` / `update` / `accept` 共用同一配置加载器，不引入第二套配置解析。
- **R7** gradle wrapper 的版本与 cap4k 仓库保持一致，使用同一个 `distributionUrl`。
- **R8** 生成的 `model/_shared.model.yaml` 只含 `project` 与空 `contexts`，不含聚合定义。

## 失败语义

- 目录非空、坐标非法、目标不可写：退出 2，消息含目标路径。
- 生成中途失败：已写文件保留，消息列出失败步骤；不留下半截 `keel.yaml`。

## 与其他合同的关系

- `keel.yaml` 语义沿用集群配置合同。
- 生成产物进入 `keel render` 或 `keel update` 的既有链路，不新增旁路。
