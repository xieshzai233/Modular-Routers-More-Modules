# Modular Routers:More Modules

给 [Modular Routers](https://modrinth.com/mod/modular-routers) 给模块化路由器补充了流体Mk3模块及分配模块，添加了与Mekanism的联动(补充了运输Mek的化学品部分)。

如果你已经在用模块化路由器，这个附属不会改变它的玩法：新增的模块、拓展和升级都走原有的安装、过滤、绑定和红石机制，只是把「一次只能搬一个目标」扩展成更细的控制。

## 环境要求

| 项目 | 要求 |
|---|---|
| Minecraft | 1.21.1 |
| NeoForge | 21.1.248 或更高 |
| Modular Routers | 13.2.7（必需） |
| Mekanism | 10.7.19 或更高（可选） |
| Patchouli | 可选，只影响游戏内说明书 |

Mekanism 不装时，普通流体和计时控制功能照常可用，化学品模块及其配方不会出现。使用化学品前请保持客户端与服务端的 Mekanism 安装状态一致。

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
| 化学品分配模块 | 向多个绑定目标输出或从目标拉回，可选轮询、权重、按可接收量 |
| 流体模块 Mk3 | 普通流体，跨维度单目标，双向 |
| 流体分配模块 | 把缓存容器里的流体分给多个目标，也可反向拉回 |
| 计时控制模块 | 按延迟/冷却输出红石信号，可选带库存条件 |

### 拓展（装在模块上）

| 拓展 | 作用 |
|---|---|
| 计时拓展 | 宿主成功执行后进入冷却 |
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
4. 右键模块打开界面，可以在右侧调方向和冷却。化学品没有手填单次上限；基础批量由路由器速度和化学品传输拓展决定，化学品传输升级额外提速。
5. 想只搬某种化学品，就把装有该化学品的罐子放进模块的过滤格；放射性化学品一律拒绝；空白名单拒绝所有化学品，空黑名单允许合规化学品。

### 流体

流体模块 Mk3 使用附属的模块界面，提供方向与计时冷却，并沿用流体过滤。绑定一个支持流体能力的储罐后即可双向传输；界面不提供本体的最大传输量、调节单位或放置世界流体选项。跨维度时两端维度都要放行，且目标区块必须已经加载——附属不会替你加载区块。

### 多目标分配

分配类模块先用潜行右击逐个绑定目标，再装入路由器。

推出时可选轮询、权重或按可接收量；逐目标权重页按序号、坐标和绑定面区分目标。拉取固定轮询，每轮只尝试从一个可用目标取得流体或化学品成功，推出策略与权重在拉取界面隐藏。化学分配会在可传输的源罐之间轮换。

流体分配模块每槽只装一件；已开始推出的模块不可堆叠。推出时只按当轮分配方案抽取流体。若执行时目标少收，物品提示会显示等待退回的流体和数量。在路由器缓存槽放入一个能接收该流体且有空间的容器，并让路由器执行模块，即可退回；无需重新绑定目标，也不受推出/拉取或过滤设置影响。退回结果不明的部分不会再次退回。

从 `0.4.2` 或更早版本升级时，旧版暂存会原样保留在模块上并标记「仅供核对」。旧余额可能已随拆栈复制，因此即使物品现在只有一件，也不会自动发送或退款。请勿把不同模块上显示的旧余额直接相加。

### 条件与计时

计时模块可选按物品或流体测量目标库存；流体模式可用水桶等装有流体的物品作过滤样本。未配置时，条件阈值为 1。单次上限属于流体分配设置，不是化学品设置。

## 游戏内说明书

装了 Patchouli 后，Modular Routers 原有的说明书里会直接出现本附属的条目：每个模块、拓展、升级都有用途、操作和合成说明，化学品相关内容只在装了 Mekanism 时显示。不需要额外的书。

## 常见问题

**装不上拓展？** 拓展只支持流体模块 Mk3、四种化学品模块和流体分配模块，原版模块上装不了。

**模块突然不工作了？** 第三方容器的执行结果不可信时，模块或目标会按 100、400、1200 刻等间隔退避。待对账记录随模块存档，不计作库存，既不会补发也不会自动退款。在传输模块最后一页点「待对账」，悬停看当笔详情；核对两端库存并更换或修复故障容器后，点「归档」再点「确认归档」。累计 32 笔未处理记录时会暂时停止新搬运，归档可腾出位置；故障退避仍按原定时间结束。最近 32 笔归档可在「归档历史」中查看，服务端日志记录完整归档。旧版条目不会补造缺失的来源信息；归档不会移动或恢复任何物料。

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

Router Logistics extends [Modular Routers](https://modrinth.com/mod/modular-routers) with optional Mekanism chemical transport, multi-target distribution for fluids and chemicals, a cross-dimensional fluid module, a timer module, and timing augments.

- Requires Minecraft 1.21.1, NeoForge 21.1.248+, Modular Routers 13.2.7.
- Mekanism 10.7.19+ is optional and only enables the chemical items; Patchouli is optional and only adds in-game documentation.
- Chemicals live in a single compatible tank placed in the router buffer — there is no usable hidden chemical cache. Unresolved transfers are recorded for manual reconciliation and never replayed.
- The module journal lets you review and acknowledge pending transfers without moving stock. Pulling is round-robin; strategy and weights are push-only. There are no commands.

Licensed MIT. Includes assets from Modular Routers (Des Herriott) and Mekanism (CyanideX), both MIT.
