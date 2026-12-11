# 构建发布合同

## 目标

消除本地 functional 仓库的发布竞争，并让 CLI 版本号只有一个来源——发行版。

## 背景事实

`functional` 与 `functionalAlias` 两个 publication 使用同一 `groupId:artifactId`、不同版本（`0.6.0-dev` / `development`），写同一份 `maven-metadata.xml`；在干净仓库下偶发 `EOFException: input contained no data`，使 master 的 CI 失败。

## 行为要求

- **R1** `functionalAlias` 发布到独立仓库目录 `build/functional-repo-development`，`functional` 留在 `build/functional-repo`；两个仓库目录各自只有一份元数据写入者。TestKit 的仓库列表同时包含这两个目录，坐标保持不变。
- **R2** 干净 `build/functional-repo` 下连续两次 `./gradlew check` 通过。
- **R3** CLI 版本号只从发行版清单读取（jar manifest / 发行版元数据）。从 classes 目录运行时给出显式提示并以退出码 4 结束，不静默回退到历史版本查找。
- **R4** 文档与 skill 只写发行版入口，不写 `gradle run`。

## 失败语义

- 版本不可判定：退出 4，消息同时给出期望版本与查找路径。
