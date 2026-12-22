# 森罗物语：玩偶 · Minecraft Fabric 移植版

这是 Kaleidoscope Doll（森罗物语：玩偶）面向 Minecraft Java Edition 的**非官方 Fabric 移植版**，默认目标为 26.4.1，其他支持版本见下表。[原版代码](https://github.com/KaleidoscopeMods/KaleidoscopeDoll/commit/62303aa58bbd5ee52498f3ad0fbf4a0c7d04c183)由 KaleidoscopeMods 维护，原作者为 ysbb 和 tartaric_acid；本仓库不代表上游官方发布。

## 移植出处

Fabric 移植版作者：**WMwuming**。

移植提交直接接在 [KaleidoscopeMods/KaleidoscopeDoll `1.20-forge` 的 `62303aa5` 提交](https://github.com/KaleidoscopeMods/KaleidoscopeDoll/commit/62303aa58bbd5ee52498f3ad0fbf4a0c7d04c183)之后，保留该提交及其上游 Git 历史。赞助者玩偶署名也来自该版本。

## 本移植版新增与适配

- **服务端自定义玩偶同步**：将玩偶包文件夹或 ZIP 放入服务端 `config/kaleidoscope_doll/custom/`，重启或执行 `/kaleidoscope_doll reload`。缓存按服务器隔离、默认加密，离服后停用。
- **自定义玩偶配置**：每个玩偶包根目录必须有 `doll_pack.json` 简介文件。模型使用标准 Bedrock 格式，可用同名 `loot_table` 自定义掉落。见[配置文档](docs/sponsored-doll-config.md)。
- **游戏内管理玩偶包**：用 `/kaleidoscope_doll packs list` 查看包列表，`packs info` 查看简介；管理员可用 `packs enable` 和 `packs disable` 随时切换。
- **抽奖机批量投币**：普通右键投入 1 枚代币；按住 Shift 右键投入当前手里整组代币，每枚仍抽 1 个盲盒，动画会略微延长。
- **玩偶的新功能**：玩偶可与末影珍珠、风弹或不死图腾合成，在铁砧中可以把头盔放在前面玩偶放在后面像附魔书一样给他们加在一起然后就可以在带着头盔的情况下带着玩偶

## 环境与构建

### 前置依赖与下载

请选择下表中的 Minecraft Java Edition 版本，安装对应的 Java 和 Fabric：

- [Fabric Loader 安装器](https://fabricmc.net/use/installer/)
- [Fabric API（Modrinth）](https://modrinth.com/mod/fabric-api)
- [GeckoLib（Modrinth）](https://modrinth.com/mod/geckolib)
- [Forge Config API Port（Modrinth）](https://modrinth.com/mod/forge-config-api-port)

配方查看器为可选项：[Just Enough Items / JEI（Modrinth）](https://modrinth.com/mod/jei)。

使用 Fabric Loader `0.20.1` 或更高版本。下载其他依赖时，请在对应页面选择相同的 Minecraft 版本和 **Fabric**；客户端和服务端都应安装本模组及其必需依赖。不同 Minecraft 版本的模组 JAR 不可混用。

| Minecraft | Java | Fabric API（构建版本） | GeckoLib（构建版本） | Forge Config API Port（构建版本） |
| --------- | ---- | ---------------------- | -------------------- | --------------------------------- |
| 1.20.1    | 17+  | `0.92.12+1.20.1`       | `4.8.6`              | `8.0.3`                           |
| 1.20.2    | 17+  | `0.91.6+1.20.2`        | `4.3.1`              | `20.2.6`                          |
| 1.20.4    | 17+  | `0.97.3+1.20.4`        | `4.4.4`              | `20.4.3`                          |
| 1.20.6    | 21+  | `0.100.8+1.20.6`       | `4.5.4`              | `20.6.1`                          |
| 1.21      | 21+  | `0.102.0+1.21`         | `4.5.8`              | `21.0.8`                          |
| 1.21.1    | 21+  | `0.116.18+1.21.1`      | `4.9.5`              | `21.1.6`                          |
| 1.21.4    | 21+  | `0.119.4+1.21.4`       | `4.8.5`              | `21.4.3`                          |
| 1.21.5    | 21+  | `0.128.2+1.21.5`       | `5.1.0`              | `21.5.3`                          |
| 1.21.8    | 21+  | `0.136.1+1.21.8`       | `5.2.2`              | `21.8.2`                          |
| 1.21.10   | 21+  | `0.138.4+1.21.10`      | `5.3-alpha-3`        | `21.10.1`                         |
| 1.21.11   | 21+  | `0.141.6+1.21.11`      | `5.4.6`              | `21.11.1`                         |
| 26.1      | 25+  | `0.145.1+26.1`         | `5.5`                | `26.1.0.2`                        |
| 26.1.2    | 25+  | `0.155.3+26.1.2`       | `5.5.3`              | `26.1.5`                          |
| 26.2      | 25+  | `0.161.0+26.2`         | `5.5.7`              | `26.2.1`                          |
| 26.3      | 25+  | `0.166.2+26.3`         | `5.5.7`              | `26.3.1`                          |
| 26.4      | 25+  | `0.170.0+26.4.1`       | `5.6`                | `26.4.2`                          |
| 26.4.1    | 25+  | `0.170.0+26.4.1`       | `5.6`                | `26.4.2`                          |

1.20.1、1.20.2 和 1.20.4 不包含风弹玩偶功能。1.21.4、1.21.5 和 1.21.8 不包含本模组的 JEI 配方集成。

本地和 GitHub Actions 都由 Gradle 自动选择 JDK 25 运行 Loom 后台进程。编译和游戏测试使用对应的 JDK：`1.20.1`、`1.20.2`、`1.20.4` 用 JDK 17，`1.20.6` 和 `1.21.x` 用 JDK 21，`26.x` 用 JDK 25。本地安装 JDK 25 和所需的目标 JDK 后，可用任一已安装的目标 JDK 启动 Wrapper；若 Gradle 未找到安装目录，可传入 `-Porg.gradle.java.installations.paths=<JDK 安装目录>`。

```sh
./gradlew build
./gradlew '-PminecraftTarget=26.4' build
./gradlew '-PminecraftTarget=26.1.2' build
```

Windows 将 `./gradlew` 换成 `.\gradlew.bat`。默认构建 26.4.1，产物位于 `build/libs/`；其他目标可传 `-PminecraftTarget`，产物位于对应的 `build/minecraft-<版本>/libs/`，例如 `build/minecraft-26.4/libs/`。

`-PminecraftTarget` 同时隔离各目标的 Gradle 项目缓存和构建输出，无需手动指定缓存目录。

`build` 已包含无界面世界测试；只运行测试可用 `./gradlew '-PminecraftTarget=26.1.2' runGameTest`。仅在需要用其他 JDK 测试游戏时，才传入 `-PminecraftRuntimeJava=<版本>`；这不会改变编译 JDK。

使用 `./gradlew '-PminecraftTarget=26.1.2' -PclientSmoke runClient` 可运行客户端检查，验证主菜单、模组资源加载和加密资源包缓存。测试结束后客户端会自动退出，运行目录与平时的 `runClient` 分开。

在 26.4.1 上可用 `./gradlew -PclientSmoke '-PserverSyncSmoke=127.0.0.1:25591' runClient` 验证实际联机同步。测试服仅在本机监听，给测试账号 `DollPackSmoke` 管理员权限，并加载名为 `sync-smoke` 的文件夹包：提供 `geometry.sync_smoke` 模型、同名 PNG，以及英文名称 `Synced Doll`。测试验证进服加载、在线启停和离服卸载。

推送到 `fabric` 或向该分支提交拉取请求时，GitHub Actions 会为所有支持版本构建模组并运行世界测试和客户端检查，也可在 **Actions → Build** 手动运行。成功后可从该次运行的 **Artifacts** 下载对应版本的模组 JAR。

推送到 `fabric` 分支或在该分支手动运行工作流时，全部版本构建和测试通过后，会按 `gradle.properties` 的 `mod_version` 创建 GitHub Release。标题是模组版本号，标签为 `v<版本号>`；各 Minecraft 版本的 JAR 都会附在同一个 Release 中。相同版本不会重复发布或替换；发布下一版时请先更新 `mod_version`。PR 构建不会发布。

## 许可证与致谢

代码沿用原项目的 [BSD 3-Clause 许可证](LICENSE)。模型、贴图及其他美术资源不适用代码许可证，仍为 **All Rights Reserved**，相关权利归原作者及权利人。仓库上传许可不构成对第三方的再分发授权。
