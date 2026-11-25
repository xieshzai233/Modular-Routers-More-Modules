# Modular Routers:More Module

给 [Modular Routers](https://modrinth.com/mod/modular-routers) 给模块化路由器补充了流体Mk3模块及分配模块，添加了与Mekanism的联动(补充了运输Mek的化学品部分)。
后续补充：添加了新生魔艺联动（魔源模块）、组件过滤器、玩家供电模块及模块拓展。

## 环境要求

| 项目 | 要求 |
|---|---|
| Minecraft | 1.21.1 |
| NeoForge | 21.1.248 或更高 |
| Modular Routers | 13.2.7（必需） |
| Mekanism | 10.7.19 或更高（可选） |
| Ars Nouveau（新生魔艺） | 5.10.3 至 5.x（可选，用于魔源模块） |
| Curios | 9.5.1 或更高的 9.x（可选，用于饰品栏充能） |
| JEI | 可选，可将化学品拖入过滤格 |
| Patchouli | 可选，用于游戏内说明书 |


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
| 魔源模块 | 在同维度的绑定魔源罐与路由器缓存罐之间双向传输，默认范围 64 格 |

组件过滤器用于普通物品模块，支持检查组件是否存在、完整值是否相等，或用片段匹配 `minecraft:custom_data`。详见[魔源与组件过滤器](docs/SOURCE-AND-COMPONENT-FILTER.md)。

流体、化学品和魔源界面的输入／输出按钮用两侧模型标示传输端点。切换方向时箭头翻转，模型位置不变。

### 拓展（装在模块上）

| 拓展 | 作用 |
|---|---|
| 计时拓展 | 在宿主界面设置首次延迟和成功传输后的冷却，默认 0／20 游戏刻 |
| 化学品传输拓展 | 提高化学模块单次批量 |
| 放射性安全拓展 | 化学品模块每个限装一件；允许传输放射性化学品并将其用作过滤样本 |

用 1 个化学品传输拓展和 2 个铅锭无序合成放射性安全拓展。装在需要放行的化学品模块上，不改变速率或辐射机制；缓存容器和目标仍须各自支持该化学品。开启辐射时，Mekanism 的普通化学品储罐物品仍会拒收。

从旧版升级前请备份存档，并让客户端和服务端一起换版。新版 `modId` 为 `mr_more_modules`，为旧物品和数据组件注册了 `routerlogistics` 兼容别名；自定义数据包、资源包与 KubeJS 脚本应改用新命名空间。

### 升级（装在路由器上）

| 升级 | 作用 |
|---|---|
| 化学品传输升级 | 每件为该路由器增加 100 单位/刻的共享化学品额外额度，不降低任何模块的基础批量 |

## 游戏内说明书

装了 Patchouli 后，Modular Routers 原有的说明书里会直接出现本附属的条目。化学品和魔源联动条目只在装有对应依赖时显示。

## 许可与致谢

本项目以 MIT 许可发布。

- [Modular Routers](https://github.com/desht/ModularRouters)（Des Herriott，MIT）：底板与运行期资源引用。
- [Mekanism](https://github.com/mekanism/Mekanism)（MIT，纹理作者 CyanideX）：化学品储罐外观。

第三方许可全文随 jar 附带在 `META-INF/THIRD-PARTY-LICENSES/`。

---

## English summary

Modular Routers:More Module extends [Modular Routers](https://modrinth.com/mod/modular-routers) with optional Mekanism chemical transport, multi-target distribution for fluids and chemicals, a cross-dimensional fluid module with bucket-style world interactions, and a timing augment with configurable startup delay and cooldown. It also adds optional Ars Nouveau Source routing and a data component filter for items.

- Requires Minecraft 1.21.1, NeoForge 21.1.248+, Modular Routers 13.2.7.
- Mekanism 10.7.19+ is optional and only enables the chemical items; Patchouli is optional and only adds in-game documentation.
- Chemicals live in a single compatible tank placed in the router buffer — there is no usable hidden chemical cache. Radioactive chemicals require a Radiation Safety Augment on the host and compatible tanks; the augment does not override tank restrictions. Unresolved transfers are recorded for manual reconciliation and never replayed.
- Modules use the corresponding Modular Routers controls without pages or an audit screen. Timing fields appear only when the host has a Timing Augment. Distributor strategies apply to both directions; ambiguous writes are logged without replay. Back up and remove legacy timer modules before upgrading.

Licensed MIT. Includes assets from Modular Routers (Des Herriott) and Mekanism (CyanideX), both MIT.
