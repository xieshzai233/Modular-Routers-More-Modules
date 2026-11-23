# Router Logistics — Agent 接手与交接指南

> **历史快照（2026-11-23）：** 本文描述的是实现前的交接状态。当前代码、发布版本与遗留项以 `docs/IMPLEMENTATION-STATUS.md` 为准；文中“没有新增实现”“先不要动代码”等表述已经过时。

**交接快照：2026-11-23（CST）**
**项目：** `routerlogistics`，Modular Routers 的物流／自动化扩展
**文档目的：** 让下一位 Agent 能准确恢复当前工作区，区分已实现功能与未来想法，按负责人指示安全继续。本文不是发布说明，也不授权新增实现、构建、推送或发布。

---

## 0. 最高优先级：先保全，不要覆盖

本轮工作区有多项**未提交改动**。接手同一工作区时，不要应用旧 Alpha 4 补丁，不要重置、checkout 覆盖、清理或自动格式化。第一步只做只读盘点：

```sh
git status -sb
git rev-parse HEAD
git diff --stat
git diff --check
```

本交接编写时的基线：

- 仓库：`/workspace/modular-routers-chemical-logistics`
- 分支：`feature/tank-based-transport`
- HEAD：`8216427373c14e6082890070d605fa5e5b1419da`
- 远程为负责人私有仓库 `origin`；远程写权限和登录状态不能假定。不要索取、输出或保存令牌。
- 代码、资源、美术源稿、文档与配方均有本地未提交改动；另有新建的 `docs/FEATURE-REQUESTS.md` 和第三方许可文件。需要保留全部，不要只 cherry-pick 部分文件。
- `art/item-contact-sheet.png` 被 `.gitignore` 忽略；它是本地审阅图，不属于可追溯源稿。不要把它当作新的正式纹理。

`git diff --check` 在交接检查时通过。交接后如有其他人编辑，先再次检查，不要用这里的状态覆盖他们的新改动。

---

## 1. 项目与固定技术边界

项目在 **Minecraft 1.21.1、NeoForge 21.1.248、Java 21、Modular Routers 13.2.7** 上开发。Mekanism **10.7.19.85** 是可选集成（模组元数据版本 10.7.19）；编译侧 `compileOnly`。不支持 Minecraft 1.20.1 Forge。不要自行升级版本、改 modid、包名、许可证或发布策略。

当前主开发路线是罐式化学品运输，不依赖或内嵌 RouterUpgradeCore。Mekanism 化学品必须走 Mekanism Chemical API / `ChemicalStack`，不可伪装成 `FluidStack`。Mekanism 不存在时普通物品、流体、能量和控制功能仍应可用，化学模块及其配方不注册。化学品模块存档在移除 Mekanism 前必须备份；联机双方的 Mekanism 状态应一致。

项目历史许可为 MIT。直接纳入第三方素材/代码时必须核对许可证和来源，保留所需署名与许可文本。本轮化学品罐像素采用 Mekanism 的素材，工作区已有 `src/main/resources/META-INF/THIRD-PARTY-LICENSES/Mekanism.txt`，不要移除。

**本地禁止 Gradle/Maven 构建、编译、测试或打包。** 按项目约束，这些验证只能在获准的 GitHub Actions 云端完成。静态审查、文本检查、Git diff 检查和 `mc-asset` 资源校验不等于 Java 构建或游戏验收。

---

## 2. 已有实现地图

Java 根包：`io.github.xieshzai233.routerlogistics`。

| 文件/区域 | 当前职责 |
|---|---|
| `RouterLogistics.java`、`integration/MekanismIntegration.java`、`ChemicalModuleOptions.java` | Mekanism 可选检测与化学模块注册/选项。 |
| `integration/ChemicalModule.java`、`ChemicalTankSlot.java`、`ChemicalTargets.java`、`TankChemicalTransfer.java` | 化学 Mk1 相邻、Mk2 同维度限距、Mk3 单目标跨维度，以及化学分配。化学品通过路由器缓存槽中的单件兼容罐读写，罐内容跟随罐物品，不用隐藏化学品缓存；过滤器用罐中样本。默认拒绝放射性。 |
| `integration/FluidModule3.java` | 普通流体跨维度单目标双向传输，复用 MR 本体流体菜单、过滤和共享流体额度；固定执行时解析的远端带侧 handler，避免跨维度错误回退到本地同坐标。 |
| `integration/LogisticsModule.java`、`LogisticsCommands.java`、`RemoteInventory.java` | 现有远端库存条件模块、计时模块、精细能量模块、普通流体分配模块以及 `/routerlogistics` 聊天命令配置。未知远端库存不当作零。目标配置按维度、坐标和面绑定。它不是独立 GUI。 |
| `integration/EnergyDispatch.java`、`FluidDistribution.java` | FE 调度及普通流体多目标分配策略。 |
| `logic/Allocation.java`、`FluidPass.java`、`TransferProbe.java`、`ControlSequence.java`、`InventoryCondition.java` | 分配、额度、能力探测与计时/条件逻辑；测试源码在 `src/test/java`。单元测试不能代替真实 handler/游戏集成测试。 |
| `mode/ModeRegistry.java`、`RouterModes.java` | 使用 MR `ExecuteModuleEvent` 的小型内部实验性模式入口；没有注册新模式，不是 RouterUpgradeCore 的等价替代。新增专用模块不经过它。不要恢复 Core 依赖或隐藏库存旧路线。 |

传输审查重点：拒绝接收与部分接收、模拟/执行不一致、写入后抛异常、跨维度目标未加载/能力失效、化学罐取出与存读档。对不遵守 handler 契约的第三方实现不承诺事务原子性；未知写入不能盲目自动重试，以免复制物品。

---

## 3. 当前工作区未提交内容

接手时应保留以下类别的所有改动（不要按“只是美术”而清理）：

1. **9 件物品贴图及源稿**：`art/*.grid`、`art/*.mcpx` 与 `src/main/resources/assets/routerlogistics/textures/item/*.png` 已有本轮重绘。`.grid`/`.mcpx`/PNG 应成套维护。
2. **化学品罐分级图标**：Mk1 是 Mekanism Basic（绿阀）；Mk2 是 Advanced（红阀）；化学分配是 Elite（青蓝阀）；Mk3 是 Ultimate（紫阀）。罐身正面采用 Mekanism 原始 UV 像素，不缩放、不改色；四款沿用同一罐身，只换对应原版阀颜色并保留功能标记。负责人最近一次修正是“分配=精英”，已落实。后续若改，先问负责人，不要把 Mk1 或其他罐级重新着色。
3. **Fluid Mk3 模型**：`fluid_module_mk3.json` 的 `layer2` 指向 MR 原版 `fluid_module_2` 桶贴图，原创跨维度徽记单独作为 `layer3`。设计意图是保留原版桶的每个像素，不把 MR 桶 PNG 复制进本模组。游戏中实际 layer3 显示尚未验证。
4. **配方改动**：`chemical_module_mk3.json` 中下界之星改成末影珍珠；配方其余数量、输出及 Mekanism 条件保留。这是已有未提交差异，不要擅自还原或扩大改动。
5. **资源说明与许可**：`docs/ASSETS.md` 更新了贴图来源/名单；新增 Mekanism MIT 许可副本。
6. **需求文档**：`docs/FEATURE-REQUESTS.md` 汇总本轮负责人提出的下一阶段构想。它不是实现记录，也不等于已经授权编码。
7. 原先 `docs/HANDOFF.md` 的内容已经过时。本文件用于替换它的交接说明；不要把旧 Alpha 4 附带的恢复步骤误用于当前工作树。

此前用 mc-asset 对纹理做过 Minecraft 1.21.1 `minecraft:item` 静态校验、分析和源稿回渲一致性检查；当前化学分级各纹理静态校验通过。模型资源曾以 MR 依赖静态解析通过，但覆盖检查不等于实际游戏渲染。**本轮纹理、recipe 差异都没有进入 Alpha 4 的历史 CI，也没有游戏内验收。**

---

## 4. 已验证与未验证：不要夸大

上一份历史交接记录了 Alpha 4 私有 Draft、GitHub Actions run `#45004368087` 成功（22/22）以及该历史构建产物哈希。这些只是**基线提交 `8216427` 上的历史证据**，不涵盖当前未提交的贴图、模型、配方或后续需求。交接时没有新的 CI run、Java 构建或实机测试证据。

还没有记录以下验收通过：

- Mekanism 有/无两种干净客户端/服务端的启动与注册矩阵；
- 四类化学品（Gas、Infuse Type、Pigment、Slurry）真实双向传输；
- 部分接受、异常 handler、取出罐、区块卸载、跨维度同坐标、存档/读档和多人同步；
- 所有本轮贴图/模型在游戏创意栏、手持、配方界面中的显示；
- 新需求中的任何拓展、升级、区域效果模块。

按 `docs/TANK-TRANSPORT.md` 的人工验收清单逐项报告通过/失败/未测，不要用静态检查或 22 个单测代替游戏验收。Alpha 4 不要当成当前这些工作区差异的构建。

---

## 5. 本轮对话已确定的方向

完整逐条记录见 `docs/FEATURE-REQUESTS.md`。以下是便于接手的摘要：

### 5.1 远端条件、双阈值与计时

- **远端库存条件拓展：方向已决定。** 安装到运输宿主上，只门控宿主执行；收发模块检查同一绑定目标，分配模块建议逐目标检查。未知/未加载/能力异常 fail-closed；物品按件、流体按 mB、化学品用 Mek API 单位。
- **双阈值拓展：依赖关系已决定。** 作为远端库存条件拓展的后置拓展；低阈值开、高阈值关、中间保持状态。建议 `low < high`，配置变更时重置为关闭；首次观察值在两阈值间时不触发补货。
- **计时功能：方向已决定改成拓展，不新增独立计时模块。** 它只管宿主延迟/间隔/冷却，不判断库存、不分支、不输出红石。建议以游戏刻计时，只有宿主成功执行后启动冷却；失败/无货不消耗冷却。原版 Detector 继续负责自身红石功能。
- 当前代码仍保留独立远端条件模块和独立计时模块；未获准实际重构前保持原状。具体技术验证入口见 `FEATURE-REQUESTS.md`，不再把已选方向写成待批准。

### 5.2 流体、化学品吞吐和拓展

- **高压流体传输升级及其拓展已废弃。** 物品、配方、注册、贴图和额度代码已删除；不再纳入开发。
- **化学品传输升级：方向已决定使用独立 Router 级共享预算。** 化学 Mk1/Mk2/Mk3/分配共用额度，不按目标数复制。无升级保持当前行为；新增额度的单位和周期须由 Mek API/Router 执行节奏核实后确定。
- **化学品传输拓展：** 只提高化学宿主模块单次 request/batch 上限，仍受共享额度硬封顶；组合上限按 MR 拓展规则实现并测试。

### 5.3 区域效果模块（核心几何已决定）

- 已决定方向是**区域效果模块**，不是药水转移模块。
- 以路由器方块坐标为立方体中心，半径 5，边界计入，XYZ 各向 ±5，共 **11×11×11** 方块。
- 每个范围升级拓展半径 +1；每个范围降级拓展半径 -1。建议允许同时安装并净额相抵，计算 `r = clamp(5 + up - down, 0, 8)`。半径 8 是首轮硬上限测试值，不是最终平衡承诺；半径 5 覆盖 1,331 格，半径 8 覆盖 4,913 格。
- 建议首版用路由器缓存药水作为效果来源，只施加药水实际包含的效果，默认目标为玩家；仅有目标确实需要时才消耗。服务端按间隔查询已加载实体，不强制加载区块；建议每批最多 16 个目标并公平轮转，效果即将结束才刷新，不覆盖同等或更强效果。
- 消耗批量、FE、目标是否可配置和刷新周期用原型/压力测试确定；核心几何不再作为未定项。详细性能与建议参数见 `FEATURE-REQUESTS.md`。

### 5.4 其他想法取舍

- **Distributor 目标数拓展已舍弃**：保留当前 8 个目标上限，不再进入待办。
- **安全联锁拓展**：只在可复用简单 fail-closed 守卫且风险低时做；多层分支/复杂状态组合直接取消。
- **能量感知**只做智能休眠，不做优先级。建议空闲/能量不足时降低昂贵探测频率，有工作/能量恢复时恢复；无可靠事件唤醒则采用有界低频重查，不能改变 MR 执行、红石或冷却语义。
- **化学品安全**：保留现有放射性默认拒绝；首版不增加重复安全模块或放行开关，优先提供拒绝原因诊断；未知能力/类型一律拒绝。


---

## 6. 下一位 Agent 的明确操作顺序

### 第一步：保护现有工作树

只读核对 git 状态与 HEAD，确认仍在 `feature/tank-based-transport` / `8216427...`。不要 rebase、reset、stash、强制覆盖或重复应用旧 patch。先保留全部 dirty/untracked 文件；如需做风险操作，先另做独立备份并向负责人说明。

### 第二步：阅读当前权威资料

按顺序读：

1. 本文；
2. `docs/FEATURE-REQUESTS.md`（本轮需求的详版）；
3. `docs/TANK-TRANSPORT.md`（当前罐式路线及实机清单）；
4. `docs/ASSETS.md`（资产来源与当前模型结构）；
5. `docs/FEASIBILITY-EXTENSIONS.md`、`docs/FEASIBILITY.md` 只作早期调研证据，里面有已过时的“独立计时模块”等提案；与负责人后续决定冲突时以后续决定为准；
6. 根目录 `AGENT_PROJECT_BRIEF.md` 是早期项目简报，发生冲突时先采用后续交接与需求记录，并向负责人澄清重大差异。

### 第三步：按已整理的规格进入只读技术验证

无需再次向负责人询问“是否继续补充想法”或重问已经决定的方向。先按 `docs/FEATURE-REQUESTS.md` 的建议默认方案，针对 **MR 13.2.7 / NeoForge 21.1.248** 完成只读 API 核查与风险清单：拓展兼容钩子、共享流体 allowance、化学品配额可行性、计时宿主门控、区域 AABB 查询/药水效果与实体扫描上限。核查结果应列证据、保留/调整/无法支持的具体建议。

若负责人要求进入编码，聚焦指定的功能和本文建议默认方案；只有涉及改变已明确决策（例如 11×11×11 几何、弃舍 Distributor 拓展、计时拓展而非独立计时模块）时才回问。具体平衡值先按需求文档候选值做测试，不要把候选值标成发布定案。项目级构建、推送、Release 仍遵守下文安全门槛。


### 第四步：安全交付

- 不在本地跑 Gradle/Maven 构建、编译、测试或发布包任务。
- 不静默提交、推送或发 Draft；先确认远程/分支/授权。不得要求或暴露 token。
- 历史 Alpha 4 Draft 与当前未提交工作树严格区分。正式 Release 或仓库可见性更改必须取得负责人明确确认。
- 回报必须分清：已实现、静态验证、云端 CI、真实游戏验证、尚未验证；测试数量不能代替场景覆盖。

---

## 7. 环境中短暂文件与重现注意事项

`/tmp/rl-art`、`/tmp/rl-opt`、`/tmp/rl-mek`、`/tmp/rl-mek-tiers` 等目录是本轮临时下载、预览、备份与分析空间，不是项目交付物，换环境后可能消失。不要依赖这些目录作为唯一源文件；正式图稿以仓库内 `art/*.grid`/`.mcpx` 为准。当前系统上曾使用 `mc-asset` 0.6.0；如果新环境没有对应工具，按 skills 安装说明使用已配置 MCP 工具，不要擅自替换为通用绘图或本地构建。

Mekanism 素材来源说明与 MIT 文本已经放入工作树；若下游决定保留相关贴图，务必保留许可文件和出处说明。MR 桶是运行时依赖资源引用，不应复制进本项目。

**本交接完成时：没有新增 Java 实现，没有本地 Gradle/Maven 构建、编译或测试，没有推送、没有发布。**
