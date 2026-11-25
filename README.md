# Modular Routers:More Modules

给 [Modular Routers](https://modrinth.com/mod/modular-routers) 给模块化路由器补充了流体Mk3模块及分配模块，添加了与Mekanism的联动(补充了运输Mek的化学品部分)。
后续补充:添加了与新生魔艺的联动(魔源模块),添加了其他功能模块及拓展
## 环境要求

| 项目 | 要求 |
|---|---|
| Minecraft | 1.21.1 |
| NeoForge | 21.1.248 或更高 |
| Modular Routers | 13.2.7（必需） |
| Mekanism | 10.7.19 或更高（可选） |
| Patchouli | 可选，只影响游戏内说明书 |


## 新增物品

### 模块

| 物品 | 作用 |
|---|---|
| 化学品模块 Mk1 | 对路由器相邻的一面收发化学品 |
| 化学品模块 Mk2 | 同维度、距离受限的单一绑定目标 |
| 化学品模块 Mk3 | 单一绑定目标，可跨维度 |
| 化学品分配模块 | 向多个绑定目标输出或从目标拉回，可选轮询、随机、最近优先、最远优先 |
| 流体模块 Mk3 | 普通流体，跨维度单目标，双向 |
| 流体分配模块 | 把缓存容器里的流体分给多个目标，也可反向拉回 |
| 玩家供电模块 Mk1 | 给绑定的在线玩家充能，同维度不限距离 |
| 玩家供电模块 Mk2 | 给绑定的在线玩家充能，跨维度不限距离 |

### 拓展（装在模块上）

| 拓展 | 作用 |
|---|---|
| 计时拓展 | 在宿主界面设置首次延迟和成功传输后的冷却，默认 0／20 游戏刻 |
| 化学品传输拓展 | 提高化学模块单次批量 |

### 升级（装在路由器上）

| 升级 | 作用 |
|---|---|
| 化学品传输升级 | 每件为该路由器增加 100 单位/刻的共享化学品额外额度，不降低任何模块的基础批量 |

## 游戏内说明书

装了 Patchouli 后，Modular Routers 原有的说明书里会直接出现本附属的条目：每个模块、拓展、升级都有用途、操作和合成说明，化学品相关内容只在装了 Mekanism 时显示。不需要额外的书。

## 许可与致谢

本项目以 MIT 许可发布。

- [Modular Routers](https://github.com/desht/ModularRouters)（Des Herriott，MIT）：底板与运行期资源引用。
- [Mekanism](https://github.com/mekanism/Mekanism)（MIT，纹理作者 CyanideX）：化学品储罐外观。

第三方许可全文随 jar 附带在 `META-INF/THIRD-PARTY-LICENSES/`。

---

## English summary

Router Logistics extends [Modular Routers](https://modrinth.com/mod/modular-routers) with optional Mekanism chemical transport, multi-target distribution for fluids and chemicals, a cross-dimensional fluid module with bucket-style world interactions, and a timing augment with configurable startup delay and cooldown.

- Requires Minecraft 1.21.1, NeoForge 21.1.248+, Modular Routers 13.2.7.
- Mekanism 10.7.19+ is optional and only enables the chemical items; Patchouli is optional and only adds in-game documentation.
- Chemicals live in a single compatible tank placed in the router buffer — there is no usable hidden chemical cache. Unresolved transfers are recorded for manual reconciliation and never replayed.
- Modules use the corresponding Modular Routers controls without pages or an audit screen. Timing fields appear only when the host has a Timing Augment. Distributor strategies apply to both directions; ambiguous writes are logged without replay. Back up and remove legacy timer modules before upgrading.

Licensed MIT. Includes assets from Modular Routers (Des Herriott) and Mekanism (CyanideX), both MIT.
