# Modular Routers:More Modules

给 [Modular Routers](https://modrinth.com/mod/modular-routers) 给模块化路由器补充了流体Mk3模块及分配模块，添加了与Mekanism的联动(补充了运输Mek的化学品部分)。

## 环境要求

| 项目 | 要求 |
|---|---|
| Minecraft | 1.21.1 |
| NeoForge | 21.1.248 或更高 |
| Modular Routers | 13.2.7（必需） |
| Mekanism | 10.7.19 或更高（可选） |
| Ars Nouveau（新生魔艺） | 5.10.3 至 5.x（可选，仅用于魔源模块） |
| Patchouli | 可选，只影响游戏内说明书 |
| JEI | 可选，支持把化学品拖入过滤槽 |
| Curios | 9.5.1 或更高的 9.x（可选，仅用于饰品栏充能） |

Mekanism 不装时，普通流体和计时拓展照常可用，化学品模块及其配方不会出现。使用化学品前请保持客户端与服务端的 Mekanism 安装状态一致。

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
| 魔源模块 | 双向传输普通魔源罐里的魔源，同维度默认 64 格（需新生魔艺） |

**组件过滤器**可放进普通物品模块的过滤槽，按组件存在、完整值相等或 `minecraft:custom_data` 包含片段筛选物品。详见[操作与实机验收](docs/SOURCE-AND-COMPONENT-FILTER.md)。

### 拓展（装在模块上）

| 拓展 | 作用 |
|---|---|
| 计时拓展 | 在宿主界面设置首次延迟和成功传输后的冷却，默认 0／20 游戏刻 |
| 化学品传输拓展 | 提高化学模块单次批量 |

### 升级（装在路由器上）

| 升级 | 作用 |
|---|---|
| 化学品传输升级 | 每件为该路由器增加 100 单位/刻的共享化学品额外额度，不降低任何模块的基础批量 |

## 快速上手

### 化学品（需要 Mekanism）

1. 把**一个**兼容的化学品储罐放进路由器缓存槽。
2. 装上化学品模块 Mk1/Mk2/Mk3 或化学品分配模块。
3. Mk2/Mk3/分配需要先潜行右击目标罐，绑定它的某一面。
4. 右键模块打开界面，可以在右侧切换输入／输出。化学品没有手填单次上限；基础批量由路由器速度和化学品传输拓展决定，化学品传输升级额外提速。
5. 用鼠标拿起装有化学品的容器，点击模块过滤格，或直接从 JEI 拖入化学品。过滤格显示对应的 Mekanism 虚拟滴管，不消耗容器或化学品；空鼠标点击可清除。放射性化学品一律拒绝；空白名单拒绝所有化学品，空黑名单允许合规化学品。

### 流体

流体 Mk3 沿用 Modular Routers 原版流体界面：方向、最大传输量、调节单位（mB／%）和强制排空。可绑定储罐、桶可拾取的流体源，或用于定位放液的方块面。放液优先使用可容纳流体的绑定位置，必要时尝试绑定面外侧；储罐拒收不会改为往世界倒液。世界取放按整桶（1000 mB）处理，且目标维度的蒸发、交互权限和领地保护事件适用。两端维度都必须放行，目标区块及实际放液位置必须已加载。

### 多目标分配

分配类模块先用潜行右击逐个绑定目标，再装入路由器。

分配模块使用原版分配器界面，仅提供方向和轮询、随机、最近优先、最远优先；推出和拉取均使用所选策略。旧版拉取／推出方向保留，旧版权重和容量策略回退为轮询。每轮最多向一个目标交付或从一个目标拉回。

流体分配模块每槽只装一件；已开始传输的流体模块不可堆叠。推出时只按当轮分配方案抽取流体。若执行时目标少收，物品提示会显示等待退回的流体和数量。在路由器缓存槽放入一个能接收该流体且有空间的容器，并让路由器执行模块，即可退回；无需重新绑定目标，也不受推出/拉取或过滤设置影响。退回结果不明的部分不会再次退回。

从 `0.4.2` 或更早版本升级时，旧版暂存会原样保留在模块上并标记「仅供核对」。旧余额可能已随拆栈复制，因此即使物品现在只有一件，也不会自动发送或退款。请勿把不同模块上显示的旧余额直接相加。

### 玩家供电

合成新模块时自动绑定自己；单独放入合成栏可解绑，手持 Shift＋右键可重新绑定自己。给路由器装上本体的**能量升级**并输入 FE。手持普通右键，或在路由器中指向模块按 **C**，可以开关快捷栏、装备栏（含副手）、背包和可选 Curios 饰品栏的充能。供电面板只有栏位开关，不按物品过滤。模块对可接收 FE 的物品轮询充电，不移动物品，不占用物品缓存，也不强制加载区块。每 3 个速度升级再增加一份基础供电额度，装满 9 个时每轮最多 4 倍，仍受实际存电和物品接收能力限制。详见 [玩家供电模块](docs/PLAYER-POWER-MODULE.md)。

### 设置计时拓展

给兼容模块装上计时拓展，模块界面即显示「延迟」与「冷却」数字输入框，单位都是游戏刻。延迟从路由器第一次调度到该模块时起算，只影响首次传输；之后每次确认传输成功才启动冷却，尝试失败不重计时。`0` 表示不增加这一段等待，仍受路由器自身运行周期约束。两项数值随宿主保存，不需要翻页。

### 从 0.4.x 升级

旧计时模块已废弃并删除，不会转换为计时拓展。升级前请备份存档、取下旧计时模块并检查其控制的红石线路。计时拓展仍可用，旧宿主的自定义冷却会继续使用；未配置时默认 20 游戏刻。

## 游戏内说明书

装了 Patchouli 后，Modular Routers 原有的说明书里会直接出现本附属的条目：每个模块、拓展、升级都有用途、操作和合成说明，化学品相关内容只在装了 Mekanism 时显示。不需要额外的书。

## 常见问题

**装不上拓展？** 拓展只支持流体模块 Mk3、四种化学品模块和流体分配模块，原版模块上装不了。

**模块突然不工作了？** 第三方容器的执行结果不可信时，模块或目标会按 100、400、1200 刻等间隔退避。写入结果不明确的批次不计作库存，既不会补发也不会自动退款。新版故障仅记服务端日志，不因条数而停机。旧诊断记录仍留在物品数据里，但不参与调度。退避到期后模块自动尝试新批次。

**化学品模块没反应？** 确认缓存槽里是**单件**兼容储罐、过滤格里的样本罐装有目标化学品、目标区块已加载，并且没有装反拉取/推出方向。

**重置或升阶没有合成结果？** 模块还有待退款余额、旧暂存证据或对账记录时，工作台不会重置它。化学品升阶仅接受未配置的单件模块，以免吞掉拓展、绑定或历史；请取下拓展并重置没有受保护状态的模块，或另用一件新模块。若数据包覆盖了 Modular Routers 的重置配方，请确认它同样保护这些状态。

**跨维度不传输？** 两个维度都不能在 Modular Routers 的维度黑名单里，目标区块必须已加载。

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
