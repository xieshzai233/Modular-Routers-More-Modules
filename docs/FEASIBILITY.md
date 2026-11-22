# 可行性报告：Modular Routers × Mekanism 化学品物流

状态：阶段 A 静态调研，待负责人批准。只面向 Minecraft 1.21.1 + NeoForge；1.20.1 Forge 延期，不做实现、架构适配或兼容声明。本报告中的版本是候选验证基线，不是已锁定或已实测兼容的组合。

## 仓库和验证状态

`/workspace` 不是 Git 仓库；在工作区、附件和挂载目录的初步盘点中未发现本项目仓库、用户锁定 JAR、构建文件、项目许可证或 CI。现有其他仓库未修改。`gh` 可执行文件存在，但目标远程、分支、写权限及 Actions 可用性未确认。公开源码/JAR 放在临时调研目录，仅做源码阅读、元数据提取和 `javap` 检查；未运行本地构建、测试或游戏，未推送、发布或添加模组代码。

## 版本与证据

| 对象 | 静态核验版本 | 证据与限制 |
|---|---|---|
| Minecraft / Java | 1.21.1 / Java 21 | RouterUpgradeCore 目标分支 `gradle.properties`；未运行目标工具链 |
| NeoForge | 21.1.248 候选 | [官方 Maven POM](https://maven.neoforged.net/releases/net/neoforged/neoforge/21.1.248/neoforge-21.1.248.pom) 可访问；本体 v13.2.7 源码声明运行下限 21.1.181，Mekanism JAR 声明 21.1.194，Core 1.0.0 声明 21.1.169；范围满足不保证运行兼容 |
| Modular Routers | 13.2.7 | [Modrinth 文件记录 6qMDJ0mn](https://api.modrinth.com/v2/version/6qMDJ0mn)；公开同版本号有多个文件记录，建议按文件 ID + SHA-512 锁定；所选 CDN JAR 未完整下载，不作为二进制证据。已读 [v13.2.7 源码](https://github.com/desht/ModularRouters/tree/1df4d085a76c763d8eb2cefd8baeda5f4a4188ed)（含 `logic/compiled/Compiled*Module`、`container/ModuleMenu`、`container/handler/BufferHandler`） |
| Mekanism | 10.7.19.85 | [文件记录 5KzzycBT](https://api.modrinth.com/v2/version/5KzzycBT)；运行 JAR 从 [ModMaven](https://modmaven.dev/mekanism/Mekanism/1.21.1-10.7.19.85/Mekanism-1.21.1-10.7.19.85.jar) 获取，SHA-512 与发布记录一致，另检查同版 API JAR |
| RouterUpgradeCore | 1.0.0 | [文件记录 xgqFH3rH](https://api.modrinth.com/v2/version/xgqFH3rH)；检查发布 JAR；[公开 NeoForge 分支快照](https://github.com/yuhhamu/RouterUpgradeCore/tree/131f90818fa0d75c45800e435c91973ce97664dc) 是 0.1.1，不能替代 1.0.0 的证据 |
| Mekanistic Routers | 1.1.1 发布 JAR | [文件记录 bcN1Ttet](https://api.modrinth.com/v2/version/bcN1Ttet)；[公开源码快照](https://github.com/MatyrobbrtMods/MekanisticRouters/tree/314e6c25b0170d817b304c3f5b603a67a9560f0e) 自报 1.2.0，编译依赖 MR 13.2.4 与 Mek 10.7.7.64；用 1.1.1 JAR 交叉检查关键行为，不把主分支功能一律归为 1.1.1 |
| ChemicalRouterUpgrade | **1.0.0 有 1.21.1 NeoForge 构建** | [文件记录 SkaOMg6n](https://api.modrinth.com/v2/version/SkaOMg6n)，2026-10-07 发布；JAR 声明依赖 Core ≥0.1、MR ≥13.0、Mek ≥10.7。简介中的 Forge 说明不是文件矩阵。作者链接的 GitHub 源码仓库在此次检查中返回 404；已检查发布 JAR 的元数据及关键字节码，不推断未检查行为 |

## API 与注册机制

Core 1.0.0 发布 JAR 下的包为 `com.yuuhamu.routerupgradecore.api`：

- `RouterUpgradeCore.registerMode(Item markerUpgradeItem, RouterModeProvider provider, int imageColor)`；以及 `getActiveProvider(ModularRouterBlockEntity)`、`getActiveCapability(ModularRouterBlockEntity, BlockCapability<T, Direction>, Direction)`。`ChemicalRouterUpgradeMod.commonSetup(FMLCommonSetupEvent)` 的发布字节码将注册放在 `event.enqueueWork(...)`；这是可核实的集成先例，不等同于文档规定的唯一时机。
- `RouterModeProvider.executeModuleLogic(ModularRouterBlockEntity, ModuleKind, CompiledModule): boolean`。`ModuleKind` 含 `PULLER`、`SENDER`、`DISTRIBUTOR`、`VOID`。`ModuleExecutionMixin` 对活跃模式直接返回 provider 的执行结果；**返回 false 不是回退到原物品执行逻辑**。Core 复用模块入口，不会自动把物品传输或过滤转换为化学品语义。
- `getCapability`、`relaxTargetValidation`、`onCompileUpgrades`、`onRemoved`、`load`/`saveAdditional`、`getUpdateTag`/`handleUpdateTag`，另有 GUI 缓存贴图、提示和缓冲槽交互扩展点；`ModuleTargeting` 可读目标、朝向、距离及 augment 数量。ChemicalRouterUpgrade 在 `RegisterCapabilitiesEvent` 注册方块能力，并将模式注册与其分开。
- Mek 10.7.19.85 的 `mekanism.api.chemical.IChemicalHandler` 使用统一的 `ChemicalStack`，有按槽 `getChemicalTanks`、`getChemicalInTank`、`insertChemical(int, ChemicalStack, Action)` 返回余量、`extractChemical(int, long, Action)` 返回实取。运行 JAR 的 `mekanism.common.capabilities.Capabilities.CHEMICAL` 是 `MultiTypeCapability<IChemicalHandler>`，但该类不在 API JAR 中；参考附属用同名 `mekanism:chemical_handler` NeoForge 能力。正式设计应锁定并记录能力接入方式，不能把内部类当作稳定 API，也不把 chemical 转成 `FluidStack`。四个历史类别在这个目标版本共用传输接口，仍应各用代表性化学品验收。

## 功能覆盖（静态证据，不是运行认证）

| 能力 | Mekanistic Routers | ChemicalRouterUpgrade 1.0.0 NeoForge |
|---|---|---|
| 类型 | 1.1.1 JAR 使用统一 `ChemicalStack`/`IChemicalHandler`，不是 Gas 专用 API；四类尚未实测 | 同样使用统一接口；发布简介覆盖四类，但目标构建尚未实测 |
| Pull / Push | 专用 Chemical Mk1/Mk2；另有 Refill | 通过标记升级切换既有 Puller / Sender，JAR 可见对应执行分支 |
| Distributor / Void | 未发现切换原 Distributor / Void 的入口；不要把放射性配置里的 void 描述当作原 Void 模块支持 | 既有 Distributor / Void，JAR 有独立分支，含 balanced 路径 |
| 过滤／缓存 | `ChemicalFilter` 对接 MR 过滤器，`FilterAccess` 为 Mixin；使用 Router 物品缓冲里的化学容器 | `ChemicalFilterSupport`、过滤 UI Mixin；provider 持独立单罐状态，强制单一化学身份的行为仍需运行验证 |
| GUI、配置和显示 | 化学模块/Refill 菜单；源码有可持久化、网络同步的 settings codec、服务端配置及 JEI；未确认 Jade | JAR 有配置、缓冲贴图与提示、过滤 UI、JEI、束效果网络类；发布简介提到 Jade，但未验证此 NeoForge JAR 的实际显示 |
| 放射性限制 | `radiationTransfer` 源码默认 false；1.1.1 JAR 中也存在对应配置。不能据此假定各条传输入口行为一致 | 未确认可靠的拒绝策略；不继承未证实的安全行为 |
| 多人／存档 | 有 settings 同步机制，缓冲复用本体；真实多人表现未验 | provider 有四个 NBT/更新回调及视觉同步代码；真实多人、读档和升级拆卸未验 |
| 跨维度与卸载 | Refill 源码检查维度黑名单；未核实一般传输的跨维度承诺 | 字节码可见维度黑名单、区块加载检查及跨维度 Sender 视觉路径；不等同于已验证跨维度物流 |

Mekanistic Routers 关键证据位于 `src/main/java/com/matyrobbrt/mekanisticrouters/`：`MekRouters.java`、`ChemicalFilter.java`、`MRConfig.java`、`item/ChemicalModule{1,2}.java`、`item/ChemicalRefillModule.java`。ChemicalRouterUpgrade JAR 关键证据位于 `com.yuuhamu.chemicalrouterupgrade` 的 `ChemicalRouterUpgradeMod` 与 `logic.ChemicalRouterModeProvider`。

## 最小实现提案和风险

1. 依赖 RouterUpgradeCore，而不要求用户安装任一同功能化学附属。先做一个化学模式升级，复用已有 Puller/Sender 的模块入口、目标绑定和必要配置；一个逻辑单罐处理统一化学品 API，外部容器按槽处理并按目标面取能力。模式下暂未支持的类别（如暂缓的 Distributor/Void）须明确不执行，不能静默回落。建议首轮验证四个历史类别的非放射性代表，不额外开发四套接口。新增物品也须配齐原创像素资产和游戏内验证，不提交占位贴图。
2. 先落实服务端权威、白/黑名单、缓存持久化、基础提示和默认拒绝放射性。不要无条件照搬参考转移函数：Mekanistic Routers 的 `tryChemicalTransfer` 对执行插入余量只缩减返回的已转移量，未见在该函数内归还余量。模拟不是事务；应明确兜底状态，能归还则归还，不能归还则由路由器安全保留、持久化且不重复结算。测试拒绝目标、部分执行、同一容器、空满、多罐、区块卸载及升级拆卸，避免丢失、复制或类型错配。
3. 首轮不默认增加 Refill、跨维度、Jade、扩展容量或平衡 augment；Distributor / Void 在 Pull/Push 行为和过滤稳定后补齐，或由负责人调整首版范围。Core 没有已核实的完整化学过滤编辑接口，两个参考项目都有过滤 Mixin 成分；先验证原生化学容器过滤能否通过公开入口和现有配置完成。若做不到，先提交限制与方案，不静默新增自有 Mixin 或另起 GUI。
4. 静态调研不能替代云端 CI 和游戏联机。计划在锁定版本的 GitHub Actions 做编译和传输边界测试，单列专用服务器/两客户端的存档、网络、配置和显示人工验证清单；未实测不宣称支持。只在明确指定并授权的私有远程工作，正式 Release 另需确认。

## 许可与审批

- Mekanistic Routers 公共快照 `LICENSE` 为 MIT，版权 `2024 Matyrobbrt`，发布 JAR 也声明 MIT。原则上可在满足 MIT 条件及逐文件权属审查后移植选定代码；保留原版权与完整许可，将修改、文件来源与 commit 写入第三方清单。优先选择性参考 API、过滤和设置的设计，不照搬重复模块、整个 GUI 或未经单独核验的素材。
- RouterUpgradeCore 公开分支有 MIT `LICENSE`；1.0.0 发布 JAR 元数据为 MIT。默认以依赖方式使用，不搬运框架实现。ChemicalRouterUpgrade 的作者发布页和 JAR 均标 MIT，作者页注明 `2026 yuuhamu`，但源码入口不可访问，未能审查源码许可证、逐文件权属或 1.0.0 对应提交；目前只参考公开行为/API，不从字节码搬运实现或复制素材。若获得可追溯源码和许可再复核。
- 请负责人提供目标仓库/目录与目标分支、锁定版本（若已有）、项目许可证（若未选则需确认），并批准首版范围、默认拒绝放射性方案和整合方式。未批准前不进入编码。本轮仍不启动 1.20.1 Forge 端口。
