# `keel new`

`keel new` 从发行版内置 archetype 创建一个可编译的 Keel 多模块工程。目标目录必须为空；命令不会覆盖已有文件。

## 获取 CLI

请使用包含 `keel new` 的发行包。如果已发布版本还没有该命令，可在 Keel 源码检出中用 Gradle Wrapper 执行 `:generator:keel-generator-cli:installDist`，然后运行 `generator/keel-generator-cli/build/install/keel/bin/keel`（Windows 为 `keel.bat`）。

## 用法

```text
keel new --project <dir> [--group <group>] [--artifact <artifact>] [--package <package>] [--name <name>]
```

默认值：

- `group`：`com.acme`
- `artifact`：目标目录名
- `package`：由 group 与 artifact 推导
- `name`：artifact 的人类可读名称

生成内容包括 `settings.gradle.kts`、根 `build.gradle.kts`、Gradle wrapper、`contract`、`domain`、`application`、`adapter`、`start` 五个模块、`keel.yaml` 与 `model/_shared.model.yaml`。生成的配置使用 `model.dir: model` 和 `regeneration.lockFile: keel.lock`，不再声明 `sources`。

## 退出码

| 码 | 含义 |
|---:|---|
| `0` | 工程创建成功 |
| `1` | 内部错误 |
| `2` | 参数错误或目标目录非空 |
| `3` | 不适用 |
| `4` | 当前启动位置不是发行版 |
| `5` | 不适用 |

`keel new` 只从发行版 `bin/keel` 启动；从 classes 目录直接运行会返回 `4`，并提示期望版本。
