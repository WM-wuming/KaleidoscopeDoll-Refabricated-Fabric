# 自定义玩偶

服务端和客户端都需要安装同一新版模组。每个玩偶包使用单独的文件夹或 `.zip`，直接放入服务端的 `config/kaleidoscope_doll/custom/`，重启或执行 `/kaleidoscope_doll reload`。单人游戏放到本机同名目录。

```text
config/kaleidoscope_doll/
├── kaleidoscope_doll-common.toml
└── custom/
    └── 海螺玩偶包/
        ├── doll_pack.json
        ├── models/geometry.hailuo.json
        ├── textures/geometry.hailuo.png
        ├── lang/zh_cn.json
        └── lang/en_us.json
```

- `doll_pack.json`：包简介，必须放在包根目录。使用 UTF-8 JSON，`name`（包名称）和 `description`（简介）都必须是非空字符串。不符合要求的包会被跳过。
- `models/`：每个 JSON 文件保存一个 Bedrock `minecraft:geometry` 模型。`description.identifier` 必须和文件名（不含 `.json`）一致，例如 `geometry.hailuo`。`geometry.` 后只能使用小写英文字母、数字、下划线、连字符和点。不同玩偶应使用不同的 ID。
- `textures/`：放同名 PNG，例如 `geometry.hailuo.png`。
- `lang/`：按语言分别放 UTF-8 JSON，以模型 ID 为键。当前语言没有名称时回退到 `en_us`；仍没有则显示模型 ID。

例如，`doll_pack.json`：

```json
{
  "name": "海螺玩偶包",
  "description": "包含海螺玩偶及其中英文名称。"
}
```

例如，`lang/zh_cn.json`：

```json
{
  "geometry.hailuo": "海螺玩偶"
}
```

使用 ZIP 时，可以压缩包内文件，也可以把整个 `海螺玩偶包/` 文件夹压进去。一个 ZIP 只放一个包，最多保留一层包名目录；`models/`、`textures/` 和 `lang/` 始终与 `doll_pack.json` 同级。

有效的自定义方块玩偶可以和一颗黏液球无序合成可部署的玩偶实体，合成结果保留原模型 ID。

## 原版赞助者玩偶包

`scripts/export-sponsored-doll-pack.py` 从原项目本地 Git 历史导出 634 个赞助者玩偶，保留原编号（例如 `geometry.doll_154`）、原模型署名及语言中的赞助者署名。它把 Java 方块模型转换为本页的 Bedrock 格式，合并多张贴图，并保留 `doll_154` 的原贴图动画（由可选的 `kaleidoscope_doll:texture_animation` 模型字段描述）。

使用已安装 Pillow 的 Python 运行 `python scripts/export-sponsored-doll-pack.py`，输出默认是 `doll-packs/KaleidoscopeDoll-Sponsored-Dolls.zip`。把 ZIP 直接放进 `config/kaleidoscope_doll/custom/`，不需要解压。该包不会加入幻翼生成池。

导出器默认读取原版提交 `62303aa5`，不会下载资源或改写原项目。上游美术资产保留各自的版权，生成的 ZIP 不纳入模组 JAR 或源码仓库；对外发布前应取得相应授权。

## 游戏内管理

| 指令                                      | 用途                                            | 权限     |
| ----------------------------------------- | ----------------------------------------------- | -------- |
| `/kaleidoscope_doll packs list`           | 列出有效包的名称、ID 和启停状态，包含已停用的包 | 所有玩家 |
| `/kaleidoscope_doll packs info <包ID>`    | 查看指定包的简介和当前状态                      | 所有玩家 |
| `/kaleidoscope_doll packs disable <包ID>` | 停用指定包                                      | 管理员   |
| `/kaleidoscope_doll packs enable <包ID>`  | 启用指定包                                      | 管理员   |

包 ID 是文件夹名或带 `.zip` 扩展名的完整文件名，不是 `doll_pack.json` 里的显示名称。支持 Tab 补全。含空格的 ID 不需要加引号，例如 `/kaleidoscope_doll packs info 海螺 玩偶包.zip`。

启停无需重启或手动重载，在线客户端会收到更新；新放入的包仍需执行 `/kaleidoscope_doll reload` 才能识别。停用不会删除包文件或世界中已有的玩偶物品、方块和实体，但该包不再提供模型、兑换选项或自定义掉落。状态保存在 `config/kaleidoscope_doll/custom-doll-pack-state.json`，重载和重启后保留。

## 掉落表

可选的 `loot_table/` 与 `models/` 同级，掉落表使用与模型相同的文件名。同名有效掉落表会替换原玩偶掉落；没有表则掉落原玩偶。空表不掉落原玩偶，也不产生替代物品。损坏的表会记录日志并保留原掉落，玩偶实体手持的其他物品仍按原规则掉落。

例如，`loot_table/geometry.hailuo.json`：

```json
{
  "pools": [
    {
      "rolls": 1,
      "bonus_rolls": 0,
      "entries": [{ "type": "minecraft:item", "name": "minecraft:diamond" }]
    }
  ]
}
```

## 服务端同步设置

只读取 `config/kaleidoscope_doll/kaleidoscope_doll-common.toml`，不会读取或迁移旧模组的配置文件。以下是默认值：

```toml
[serverDollSync]
EncryptServerDollPacks = true
MaxPackCount = 8
MaxTotalMiB = 16
```

两个上限的可配置范围都是 `0` 到 `64`，任一为 `0` 时关闭同步。`MaxTotalMiB` 按全部包压缩后、加密前的合计大小计算。修改设置后重启服务器。

客户端连接后通过模组网络通道同步模型、贴图和语言；掉落表只在服务端使用。同步不走原版服务器资源包下载、不写入 `resourcepacks/`，也不受游戏内「服务器资源包」开关影响。

默认开启加密时，客户端磁盘只保留按服务器地址隔离的 `.zip.enc`，进服后使用该服密钥在内存解密，离服后卸载。同一服务器的内容没变时复用缓存。服务端密钥位于 `config/kaleidoscope_doll/server-doll-sync.key`，不要在不同服务器之间共用。此功能保护的是离线缓存；已经进服的客户端仍能访问解密后的资源，第三方登录插件的 `/login` 不参与同步。
