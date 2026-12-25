# 森罗物语：玩偶 · Minecraft Fabric 移植版

Kaleidoscope Doll（森罗物语：玩偶）的 **Minecraft Java 版非官方 Fabric 移植**。支持服务端同步自定义玩偶包、抽奖机批量投币和玩偶功能合成。

**[GitHub Releases](https://github.com/WM-wuming/KaleidoscopeDoll-Refabricated-Fabric/releases)** · **[Modrinth](https://modrinth.com/mod/kaleidoscopedoll-refabricated-fabri/)** · [玩偶包配置](docs/sponsored-doll-config.md)

## 下载与安装

1. 在启动器中选择 Minecraft 版本和下表对应的 Java，安装 [Fabric Loader](https://fabricmc.net/use/installer/) `0.20.1` 或更高版本。
2. 下载适用于同一 Minecraft 版本的模组 JAR，以及 **Fabric** 版的 [Fabric API](https://modrinth.com/mod/fabric-api)、[GeckoLib](https://modrinth.com/mod/geckolib) 和 [Forge Config API Port](https://modrinth.com/mod/forge-config-api-port)。
3. 把 JAR 放入游戏实例的 `mods/` 目录。联机时，服务端和客户端都需要安装本模组及其必需依赖；升级时先移除旧版 JAR。

GitHub Release 中的文件名格式为 `kaleidoscopedoll-<Minecraft 版本>-fabric-<模组版本>.jar`。请按 **Minecraft 版本**选择，别把源码 ZIP 或其他游戏版本的 JAR 放进 `mods/`。

| 支持的 Minecraft 版本 | Java |
| --- | --- |
| 1.20.1、1.20.2、1.20.4 | 17+ |
| 1.20.6、1.21、1.21.1、1.21.4、1.21.5、1.21.8、1.21.10、1.21.11 | 21+ |
| 26.1、26.1.2、26.2、26.3、26.4、26.4.1 | 25+ |

[JEI](https://modrinth.com/mod/jei) 是可选依赖。1.21.4、1.21.5 和 1.21.8 的构建不含本模组的 JEI 配方集成；1.20.1、1.20.2 和 1.20.4 不含风弹玩偶功能。

## 玩法与服务器配置

- **批量抽奖**：手持代币右键抽奖机投入 1 枚；按住 Shift 右键投入手中整组代币，每枚代币仍抽取 1 个盲盒。
- **功能玩偶**：普通玩偶可与末影珍珠、风弹或不死图腾等物品合成，保留物品功能并换上玩偶外观。在铁砧左槽放头盔、右槽放玩偶，可把玩偶外观附到头盔上。
- **自定义玩偶包**：把文件夹或 ZIP 放入服务端 `config/kaleidoscope_doll/custom/`，重启服务端或执行 `/kaleidoscope_doll reload`。包需要 `doll_pack.json` 和 Bedrock 格式的模型，也支持自定义掉落。客户端缓存按服务器隔离、默认加密，离服后停用。
- **玩偶包管理**：用 `/kaleidoscope_doll packs list` 查看列表，`/kaleidoscope_doll packs info <包 ID>` 查看详情；管理员可用同一命令下的 `enable` 和 `disable` 切换启用状态。包格式和完整命令见[玩偶包配置](docs/sponsored-doll-config.md)。

## 本地构建与测试

安装 **JDK 25** 供 Fabric Loom 的 Gradle 后台进程使用，再按上表安装目标 JDK。源码编译与游戏测试使用目标 JDK（17、21 或 25）。如果 Gradle 未找到某个 JDK，可用 `-Porg.gradle.java.installations.paths=<JDK 安装目录>` 指定。

```sh
./gradlew build
./gradlew -PminecraftTarget=1.21.11 build
```

Windows 下将 `./gradlew` 换成 `.\gradlew.bat`。默认目标由 [`gradle.properties`](gradle.properties) 中的 `minecraft_version` 指定，目前是 `26.4.1`，JAR 输出到 `build/libs/`。其他目标的 JAR 输出到 `build/minecraft-<版本>/libs/`，Gradle 项目缓存也会按目标分开。

| 用途 | 命令示例 |
| --- | --- |
| 仅运行无界面世界测试（`build` 已包含此项） | `./gradlew -PminecraftTarget=26.4.1 runGameTest` |
| 运行客户端冒烟测试（验证主菜单、资源加载和玩偶缓存，完成后自动退出） | `./gradlew -PminecraftTarget=26.4.1 -PclientSmoke runClient` |

`-PminecraftRuntimeJava=<版本>` 可覆盖游戏测试的运行 JDK，不影响编译 JDK。

<details>
<summary>查看各目标的构建依赖版本</summary>

下表记录当前分支的构建依赖，不是玩家安装时的最低要求。实际构建配置见 [`build.gradle`](build.gradle) 和 [`gradle.properties`](gradle.properties)。

| Minecraft | Fabric API | GeckoLib | Forge Config API Port |
| --- | --- | --- | --- |
| 1.20.1 | `0.92.12+1.20.1` | `4.8.6` | `8.0.3` |
| 1.20.2 | `0.91.6+1.20.2` | `4.3.1` | `20.2.6` |
| 1.20.4 | `0.97.3+1.20.4` | `4.4.4` | `20.4.3` |
| 1.20.6 | `0.100.8+1.20.6` | `4.5.4` | `20.6.1` |
| 1.21 | `0.102.0+1.21` | `4.5.8` | `21.0.8` |
| 1.21.1 | `0.116.18+1.21.1` | `4.9.5` | `21.1.6` |
| 1.21.4 | `0.119.4+1.21.4` | `4.8.5` | `21.4.3` |
| 1.21.5 | `0.128.2+1.21.5` | `5.1.0` | `21.5.3` |
| 1.21.8 | `0.136.1+1.21.8` | `5.2.2` | `21.8.2` |
| 1.21.10 | `0.138.4+1.21.10` | `5.3-alpha-3` | `21.10.1` |
| 1.21.11 | `0.141.6+1.21.11` | `5.4.6` | `21.11.1` |
| 26.1 | `0.145.1+26.1` | `5.5` | `26.1.0.2` |
| 26.1.2 | `0.155.3+26.1.2` | `5.5.3` | `26.1.5` |
| 26.2 | `0.161.0+26.2` | `5.5.7` | `26.2.1` |
| 26.3 | `0.166.2+26.3` | `5.5.7` | `26.3.1` |
| 26.4、26.4.1 | `0.170.0+26.4.1` | `5.6` | `26.4.2` |

</details>

<details>
<summary>验证实际联机同步</summary>

```sh
./gradlew -PclientSmoke -PserverSyncSmoke=127.0.0.1:25591 runClient
```

在本机启动与默认构建目标一致的测试服，给测试账号 `DollPackSmoke` 管理员权限，并加载名为 `sync-smoke` 的文件夹包。包内应提供 `geometry.sync_smoke` 模型、同名 PNG 和英文名称 `Synced Doll`。测试会验证进服加载、在线启停和离服卸载。

</details>

## 持续集成与发布

[GitHub Actions](https://github.com/WM-wuming/KaleidoscopeDoll-Refabricated-Fabric/actions/workflows/build.yml) 为所有目标构建、运行世界测试和客户端冒烟测试。每个目标的 JAR 可在对应运行的 **Artifacts** 中下载。

推送到 `fabric` 或在该分支手动运行工作流，且全部目标通过测试后，会根据 `mod_version` 创建 GitHub Release，并在配置后按 Minecraft 版本同步到 Modrinth。PR 只构建和测试，不发布；发布新版本前请更新 `mod_version`，已有 Release 不会覆盖。维护者可参阅 [Modrinth 发布配置](docs/modrinth-release.md)。

## 许可证与致谢

原作者为 **ysbb** 和 **tartaric_acid**，Fabric 移植由 **WMwuming** 维护。本仓库基于 [KaleidoscopeMods/KaleidoscopeDoll `1.20-forge` 的 `62303aa5` 提交](https://github.com/KaleidoscopeMods/KaleidoscopeDoll/commit/62303aa58bbd5ee52498f3ad0fbf4a0c7d04c183)，保留上游 Git 历史和原版赞助者玩偶署名，不代表上游官方发布。

代码沿用原项目的 [BSD 3-Clause 许可证](LICENSE)。模型、贴图及其他美术资源不适用代码许可证，仍为 **All Rights Reserved**，相关权利归原作者及权利人。仓库上传许可不构成对第三方的再分发授权。
