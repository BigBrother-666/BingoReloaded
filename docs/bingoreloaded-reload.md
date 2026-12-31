# BingoReloaded 配置重载与重启指南

适用于本仓库已修复重载逻辑的 Paper 版本。主配置文件位于 `plugins/BingoReloaded/config.yml`。

**只改了主配置时，在游戏内执行 `/bingo reload config`。** 同时修改了计分板、音效等资源时，执行 `/bingo reload`。这两条命令都会保留当前场次和世界。

## 命令与权限

管理员需要 `bingo.admin` 权限。Paper 默认授予 OP，且该权限通过 `bingo.host` 继承 `bingo.player`。请在**游戏内**执行 `/bingo reload`。`/bingoconfig` 也支持服务器控制台，控制台输入时省略开头的 `/`。

### /bingo reload [选项]

每次最多指定一个选项，使用下表中的小写名称。

| 命令 | 用途 |
| --- | --- |
| `/bingo reload`、`/bingo reload all` | **行为已变更。** 先加载主配置和所选语言，再加载占位符、计分板、数据和音效。不会自动执行 `worlds`。 |
| `/bingo reload config` | **新增。** 重读 `config.yml`，更新运行中的配置，刷新语言、调试日志开关、侧边栏和大厅人数判断。 |
| `/bingo reload language` | 重读当前选中的语言文件。若改了 `config.yml` 里的 `language`，请执行 `config` 或 `all`。部分已缓存的文本可能需要重启才能全部更新。 |
| `/bingo reload placeholders` | 重读 `placeholders.yml` 中的占位符。 |
| `/bingo reload scoreboards` | 重读 `scoreboards.yml` 并刷新侧边栏，保留已有的玩家订阅。 |
| `/bingo reload sounds` | 重读 `sounds.yml`，更新后续播放的音效。 |
| `/bingo reload data` | 重读卡片、任务列表、套装、预设、玩家、队伍、大厅和排行榜等数据。排行榜使用 `data/leaderboard`。 |
| `/bingo reload worlds` | **可能删除世界。** 使用当前内存配置重建游戏管理器和场次，不会重读 `config.yml`。请先看下方的世界重建说明。 |

### /bingoconfig <配置名> [新值]

只传配置名时查询**当前运行值**。传入新值时，插件会把可编辑的选项写入配置文件。配置名区分大小写。列表和复合配置（如 `defaultWorlds`、`voteList`、`hotswapMode`）请直接编辑 YAML。

例如，将最低开局人数改为 3，刷新现有大厅并查询结果。

```text
/bingoconfig minimumPlayerCount 3
/bingo reload config
/bingoconfig minimumPlayerCount
```

如果已经在文件中修改了 `minimumPlayerCount`，只执行后两条即可。先重载磁盘上的修改，再用 `/bingoconfig` 写入其他选项，避免旧的内存配置覆盖尚未加载的编辑。

## 必须重启服务器的 10 个配置项

当前版本会保留以下选项的运行值，直到服务器完整重启。即使执行 `/bingo reload worlds`，这些值也不会切换。下表说明各项影响的功能及当前实现延后应用的原因。

| 配置项 | 功能及重启原因 |
| --- | --- |
| `configuration` | 在 `SINGULAR`（使用现有世界）和 `MULTIPLE`（插件管理独立世界）之间切换。两种模式使用不同的游戏管理器和世界管理流程。 |
| `defaultWorldName` | 单世界模式用它绑定比赛世界及对应维度，多世界模式可用它作为返回位置。重启后统一使用新的世界绑定和返回目标。 |
| `disableCompanionMod` | 控制客户端模组支持。Paper 在插件启用时选择实际的通信管理器或禁用实现。 |
| `disableTeamPrefix` | 控制玩家名称旁的队伍前缀。场次创建时选定队伍显示组件，当前版本将此开关保留到重启。 |
| `enableTeamChat` | 控制队伍聊天。插件按此值注册 `/btc` 命令和聊天事件监听器。 |
| `disableAdvancements` | 禁用进度类任务及相应事件处理。游戏事件监听器在创建时保存此开关。 |
| `disableStatistics` | 禁用统计类任务及相应事件处理。游戏事件监听器在创建时保存此开关。 |
| `disableNether` | 控制是否使用下界。游戏管理器初始化时确定世界组是否包含下界。 |
| `disableTheEnd` | 控制是否使用末地。游戏管理器初始化时确定世界组是否包含末地。 |
| `customWorldGeneration` | 指定新世界使用的地形生成设置。管理器初始化时读取生成参数，重启不会改写已有区块的地形。 |

例如，修改文件中的 `enableTeamChat` 后执行 `/bingo reload config`，会看到 `Restart required for: enableTeamChat`。其他支持重载的修改仍会应用。使用 `/bingoconfig enableTeamChat false` 则会直接提示已保存、需重启。重启前查询该项仍显示旧值。

**内置资源包另有约束。** 默认文件中的 `useIncludedResourcepack` 对应代码中的 `useIncludedResourcePack`。当前实现锁定该选项并固定为 `false`，重启也无法开启，因此未计入上表。

## 其他配置何时生效

| 配置项 | 执行 `/bingo reload config` 后的行为 |
| --- | --- |
| `minimumPlayerCount` | 立即重新判断大厅人数。达到门槛时可启动倒计时，人数不足或设为 `0` 时停止自动倒计时。手动暂停的大厅保持暂停。 |
| `playerWaitTime` | 下一次启动等待倒计时时采用新时长。满足人数条件的现有倒计时继续运行，保留剩余时间。 |
| `pregameProtection.enabled` | 立即控制每个场次在等待、投票和传送后的开赛倒计时期间的保护。正式开赛时解除，原有的 `gracePeriod` 继续生效。 |
| `pregameProtection.protectPostGame` | 总开关开启时，控制赛后结算期间是否沿用这些保护。 |
| `pregameProtection.preventHostileSpawning`、`preventMobTargeting`、`preventPlayerDamage`、`preventMobGriefing` | 分别限制敌对生物生成、生物锁定玩家、玩家受伤和生物破坏地形。各项都在 `pregameProtection` 下，重载后立即生效。 |
| `pregameProtection.preventBlockInteractions` | 立即限制箱子、门、按钮、压力板等方块交互。玩家仍可使用 Bingo 菜单道具。动作栏提示可在 `languages/<语言>.yml` 的 `game.lobby.no_block_interaction` 中修改。 |
| `resetTimeOnGameStart` | 独立于保护开关。开赛倒计时结束时读取，开启时将本场主世界的时间设为 `0`。关闭时保持时间自然流逝，重载不会改变已开赛的世界时间。 |
| `enableDebugLogging`、`disableScoreboardSidebar` | 立即更新日志开关和侧边栏显示。 |
| `gameRestartTime`、`teleportToLobbyAfterGame.delay` | 下次安排赛后倒计时或传送时读取，单位为秒。 |
| `resetWorldsAfterGame` | 支持世界重置的 `MULTIPLE` 场次在下一次游戏结束时判断。已安排的重置不会因此取消。 |
| `singlePlayerTeams`、`showPlayerInScoreboard` | 创建新场次时应用。在原场次再开一局仍沿用已有的队伍管理器和显示设置。 |
| `defaultWorlds`、`clearDefaultWorlds` | 在 `MULTIPLE` 模式下，下次初始化游戏管理器时使用。普通重载不会立即增删世界。 |

## 世界重建与数据安全

> **仅在确实需要重建场次时执行 `/bingo reload worlds`。** 在 `MULTIPLE` 模式下，插件会尝试卸载并删除现有场次的世界及维度，再按 `defaultWorlds` 创建场次。即使 `clearDefaultWorlds: false`，销毁现有场次时仍会尝试删除对应世界。该开关只控制管理器初始化阶段的额外清理。

1. 备份需要保留的世界。若修改了 `defaultWorlds` 或 `clearDefaultWorlds`，先执行 `/bingo reload config` 并确认没有配置错误。
2. 等所有场次回到赛前大厅，确保赛后倒计时和世界重置均已结束。让所有玩家离开 Bingo 世界，并移除仍在队伍中的参与者，包括虚拟玩家。
3. 从 Bingo 世界外执行 `/bingo reload worlds`。任一场次未满足条件时，插件会拒绝整个操作并提示 `Worlds unchanged`。

在 `SINGULAR` 模式下，此命令会重新绑定现有比赛世界。若玩家无法离开该世界，请安排停服维护。

## 配置报错与旧键迁移

- 看到 `Cannot reload config.yml` 时，检查提示中的 YAML 位置或配置名。常见原因包括缩进错误、把整数写成字符串、无效枚举值或找不到语言文件。修正后重新执行 `/bingo reload config`，用 `/bingoconfig <配置名>` 核对运行值。
- 下表中的旧名称仍可用于 `/bingoconfig`。Paper 启动时会将旧键迁移到当前键。**如果同一份文件同时存在新旧键，旧键的值会覆盖当前键。** 升级前请确认需要保留的值，日常编辑只使用当前键。

| 旧键 | 当前 YAML 键 |
| --- | --- |
| `teleportAfterDeath` | `teleportBackAfterDeathMessage` |
| `teleportToLobbyAfterGame.delaySeconds` | `teleportToLobbyAfterGame.delay` |

表中的点表示 YAML 层级。例如，将赛后传送延迟设为 2.5 秒时，在已有的 `teleportToLobbyAfterGame` 节点下修改 `delay`。

```yaml
teleportToLobbyAfterGame:
  enabled: true
  delay: 2.5
  spread: 5
```
