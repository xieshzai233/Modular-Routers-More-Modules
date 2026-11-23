# Router Logistics

给 [Modular Routers](https://modrinth.com/mod/modular-routers) 补上物流控制、多目标分配，以及可选的 Mekanism 化学品运输。

如果你已经在用模块化路由器，这个附属不会改变它的玩法：新增的模块、拓展和升级都走原有的安装、过滤、绑定和红石机制，只是把「一次只能搬一个目标」扩展成更细的控制。

## 环境要求

| 项目 | 要求 |
|---|---|
| Minecraft | 1.21.1 |
| NeoForge | 21.1.248 或更高 |
| Modular Routers | 13.2.7（必需） |
| Mekanism | 10.7.19 或更高（可选） |
| Patchouli | 可选，只影响游戏内说明书 |

Mekanism 不装时，普通物品、流体、能量和控制功能照常可用，化学品模块及其配方不会出现。使用化学品前请保持客户端与服务端的 Mekanism 安装状态一致。

## 安装

1. 把 `routerlogistics-*.jar` 放进 `mods` 文件夹，同时安装 Modular Routers。
2. 单人游戏直接进入；服务器需要客户端也装同样的版本。
3. 想读游戏内说明就再装 Patchouli，不装不影响任何功能。

从更早的 Alpha 版本升级前，请先在旧版把化学品排空并备份存档——旧版把化学品存在隐藏缓存里，新版本改为存在你放进路由器缓存的储罐物品上，两者不迁移。

## 新增物品

### 模块

| 物品 | 作用 |
|---|---|
| 化学品模块 Mk1 | 对路由器相邻的一面收发化学品 |
| 化学品模块 Mk2 | 同维度、距离受限的单一绑定目标 |
| 化学品模块 Mk3 | 单一绑定目标，可跨维度 |
| 化学品分配模块 | 向多个绑定目标输出，可选轮询、权重、按可接收量 |
| 流体模块 Mk3 | 普通流体，跨维度单目标，双向 |
| 流体分配模块 | 把缓存容器里的流体分给多个目标 |
| 精细能量调度模块 | 按优先级、配额把 FE 分给多个接收端 |
| 远端库存条件模块 | 读取一个库存并按阈值判断，自身不搬运 |
| 计时控制模块 | 按延迟/冷却输出红石信号，可选带库存条件 |

### 拓展（装在模块上）

| 拓展 | 作用 |
|---|---|
| 远端库存条件拓展 | 用绑定目标的库存读数决定宿主是否执行 |
| 双阈值拓展 | 低于下限开启、达到上限停止，中间保持状态 |
| 计时拓展 | 宿主成功执行后进入冷却 |
| 化学品传输拓展 | 提高化学模块单次批量 |

### 升级（装在路由器上）

| 升级 | 作用 |
|---|---|
| 化学品传输升级 | 为该路由器所有化学品模块提供一份共享额度 |

## 快速上手

### 化学品（需要 Mekanism）

1. 把**一个**兼容的化学品储罐放进路由器缓存槽。
2. 装上化学品模块 Mk1/Mk2/Mk3 或化学品分配模块。
3. Mk2/Mk3/分配需要先潜行右击目标罐，绑定它的某一面。
4. 手持模块右键打开界面，方向、阈值等都在这个界面里；`/routerlogistics set pull 1` 这类命令仍然可用，便于脚本和排错。
5. 想只搬某种化学品，就把装有该化学品的罐子放进模块的过滤格；放射性化学品一律拒绝。

### 流体

流体模块 Mk3 使用本体流体模块的界面和过滤，绑定一个储罐后即可双向传输；跨维度时两端维度都要放行，且目标区块必须已经加载——附属不会替你加载区块。

### 多目标分配

分配类模块先用潜行右击逐个绑定目标，再用手持模块执行：

```
/routerlogistics targets                 查看目标编号
/routerlogistics set strategy 0          0 轮询 / 1 权重 / 2 按可接收量
/routerlogistics target 2 weight 3       设置第 2 个目标的权重
```

### 条件与计时

```
/routerlogistics set threshold 64        阈值：少于/达到 64
/routerlogistics set below 1             1 = 低于阈值时通过，0 = 达到阈值时通过
/routerlogistics set measure_fluid 1     按流体（mB）统计，0 按物品件数
/routerlogistics set low_threshold 16    双阈值：低于 16 开始
/routerlogistics set high_threshold 64   双阈值：达到 64 停止
```

## 命令一览

| 命令 | 说明 |
|---|---|
| `/routerlogistics` | 列出手持模块可配置的选项 |
| `/routerlogistics set <选项> <值>` | 修改手持模块的设置 |
| `/routerlogistics targets` | 列出已绑定目标及编号 |
| `/routerlogistics target <编号> <选项> <值>` | 修改单个目标的设置 |
| `/routerlogistics unlock` | 立即清除模块的暂停/重试状态 |

## 游戏内说明书

装了 Patchouli 后，Modular Routers 原有的说明书里会直接出现本附属的条目：每个模块、拓展、升级都有用途、操作和合成说明，化学品相关内容只在装了 Mekanism 时显示。不需要额外的书。

## 常见问题

**装不上拓展？** 拓展只支持流体模块 Mk3、四种化学品模块和流体分配模块，原版模块上装不了。

**模块突然不工作了？** 如果上次传输结果不明（例如第三方容器写入后抛错），模块会先短暂暂停，再按 5 秒、20 秒、1 分钟…… 的间隔自动重试，避免在不确定状态下反复写入。想立刻恢复就手持它执行 `/routerlogistics unlock`。

**化学品模块没反应？** 确认缓存槽里是**单件**兼容储罐、过滤格里的样本罐装有目标化学品、目标区块已加载，并且没有装反拉取/推出方向。

**跨维度不传输？** 两个维度都不能在 Modular Routers 的维度黑名单里，目标区块必须已加载。

## 许可与致谢

本项目以 MIT 许可发布。

- [Modular Routers](https://github.com/desht/ModularRouters)（Des Herriott，MIT）：底板与运行期资源引用。
- [Mekanism](https://github.com/mekanism/Mekanism)（MIT，纹理作者 CyanideX）：化学品储罐外观。

第三方许可全文随 jar 附带在 `META-INF/THIRD-PARTY-LICENSES/`。

---

## English summary

Router Logistics extends [Modular Routers](https://modrinth.com/mod/modular-routers) with Mekanism-style chemical transport, multi-target distribution for fluids and FE, and per-target condition and timing augments.

- Requires Minecraft 1.21.1, NeoForge 21.1.248+, Modular Routers 13.2.7.
- Mekanism 10.7.19+ is optional and only enables the chemical items; Patchouli is optional and only adds in-game documentation.
- Chemicals live in a single compatible tank placed in the router buffer — there is no hidden chemical cache.
- `/routerlogistics` configures the held module; `/routerlogistics unlock` clears a module locked by an ambiguous transfer.

Licensed MIT. Includes assets from Modular Routers (Des Herriott) and Mekanism (CyanideX), both MIT.
