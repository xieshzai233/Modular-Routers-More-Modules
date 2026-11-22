# 可行性补充：通用物流／控制扩展

本文件补充 `FEASIBILITY.md`，与化学品线同等优先。依据 Modular Routers **v13.2.7** 源码（commit `1df4d085a76c763d8eb2cefd8baeda5f4a4188ed`）与 RouterUpgradeCore 1.0.0 NeoForge JAR。范围 1.21.1 NeoForge，1.20.1 Forge 延期。私有仓库 `xieshzai233/modular-routers-chemical-logistics` 仍为空，CLI 权限 ADMIN；未创建分支、未推送，项目许可证未选。

| 方向 | 本体判定及可核验依据 | 附属核查与实施边界 |
|---|---|---|
| 远端库存条件和分支 | **部分已有。** `logic/compiled/CompiledDetectorModule#execute` 读 Router 缓冲并使用原过滤。`logic/ModuleTarget` 提供远端物品、流体能力；`block/tile/ModularRouterBlockEntity#runAllModules` 已按模块顺序处理 `ModuleTermination.RAN/NOT_RAN`，可停止本次后续模块，但不是任意跳转。`core/ModItems` 注册清单未见远端阈值或通用分支物品。 | 本次定向检索未发现等效的同平台附属，不作不存在声明。用本体目标能力与终止机制做远端阈值门控；物品以个数、流体以 mB 比较。区块未加载、能力缺失、无权访问不等于零，也不触发真/假分支。完整双路分支另需限定控制域，见下文。 |
| 延迟／计时 | **部分已有。** `ModularRouterBlockEntity#serverTick`、`#getTickRate` 和 `#runAllModules` 证明已有 Router 全局周期、红石门控和按序执行；`SyncUpgrade` 配合编译时相位校准；`PickupDelayAugment` 不等于通用模块间等待。已注册模块中未见可保存继续位置的定时模块。 | 本次未发现同平台等效附属。定时间隔、冷却、模块间等待使用服务端游戏刻；不重复全局速度/相位控制，也不使用墙钟或强加载。 |
| 精细能量调度 | **部分已有。** `CompiledEnergyDistributorModule#sendEnergy/#pullEnergy` 已多目标均分初始预算；`CompiledEnergyOutputModule` 提供基础输出。分配循环未见每目标优先级、配额、保底或可配置需求水位。 | 核查到的 `Modern Industrial Routers` 是将能量模块用于 Modern Industrialization EU 的附属，不是该多目标策略的证据。建议仅添加精细策略；复用原 Router FE 缓冲、传输限额和目标能力，不重写普通 Energy Distributor。 |
| 多目标流体均衡／分配 | **本体缺失该差异、其他附属部分已有。** `CompiledFluidModule#execute` 仅解析单个 `getTarget()`，已具备基础双向、过滤、Regulator；物品 Distributor 多目标不能视作本体流体能力。 | FluidRouterUpgrade **1.0.0 NeoForge** `STPbyq4N` JAR 确有 `executeDistribute`/`executeBalanced`，公开 0.1.1 NeoForge commit 有轮询与 Balancer 代码，未把它当作 1.0.0 同源。公开快照 MIT，版权 `2026 yuuhamu`；可以依法选择性移植（保留版权与完整许可，逐文件确认），建议独立实现分配计划，复用模式与目标适配，不导入整套升级、GUI 或素材。公开快照在减容时直接截断储量，不能照搬。配置权重／按剩余接收能力等差异继续纳入。 |

## 实施路线与需要明确的边界

- **路由器原生门控与完整分支不同。** 第一种使用原模块终止规则阻止后续模块。完整双路及等待需要定义继续位置。现有 Core `ModuleKind` 只有 Puller/Sender/Distributor/Void；它没有通用模块链控制钩子。本体 `runAllModules` 是私有循环；按模块触发的事件也不覆盖所有模块（发布前需逐类核对），不能把它假定成通用调度扩展点。建议优先设计一个独立控制模块，自带有限的分支/计时配置并调用项目自己的受控操作，不启动任意原生模块、不绕过 MR 的红石和权限。如果要求跳转任意已装的原生模块或在其槽位间恢复执行，应先批准一个隔离的最小集成钩子，再评估 Mixin；不得静默引入。待定时任务保存剩余游戏刻和配置版本，重载或替换配置后不继续旧程序。
- **精细 FE 与多目标流体：** 多目标模块复用本体 `ModuleItem`/`CompiledModule` 和 `ModuleTarget`，用该版本实际 API 接入。配置采用有界整数；FE 先按优先级满足可用的保底，再按优先级与同级轮询分配剩余预算，单目标不超过配额、能力可接收量和需求上限。流体仅在同一流体与组件身份下分配；轮询、权重、剩余接收容量均不得突破真实 `EXECUTE` 接受量，不能把读到的空余罐容直接当作允许插入量。禁止复制基础单目标模块。若要沿用流体附属的现成 provider，先决定与化学模式的并存及升级冲突；不能默认两标记同 Router 都生效。
- **物品草案（未注册）：** 化学模式升级（带视窗的储罐外形）、远端条件模块（探头与分叉）、计时模块（刻度环与指针）、精细能量模块（闪电与双输出端）、多目标流体模块或原模块扩展物品（三口歧管）。先审阅这一资产清单再批量绘制；逐项补齐原创 grid/PNG、模型、语言、注册与配方。容量升级／化学平衡 augment 仍未明确列为必需的新物品，不能把参考附属的注册清单自动搬入。
- **验证清单：** 加入缺失能力不当零、刚好达到阈值、远端卸载/安全限制、真/假门控和定时重载、换配置、优先级饥饿与预算不足、单目标配额、模拟和实际不一致、权重误差、目标拒收与跨维度限制；与四种历史类别的化学品回归一起进入阶段 C。此前不本地编译、测试或打包，也不推送。

## 证据定位

- [Modular Routers v13.2.7 固定源码](https://github.com/desht/ModularRouters/tree/1df4d085a76c763d8eb2cefd8baeda5f4a4188ed/src/main/java/me/desht/modularrouters)：`core/ModItems.java`、`logic/ModuleTarget.java`、`logic/compiled/CompiledDetectorModule.java`、`CompiledFluidModule.java`、`CompiledEnergyDistributorModule.java`、`block/tile/ModularRouterBlockEntity.java`。
- [FluidRouterUpgrade 1.0.0 文件记录](https://api.modrinth.com/v2/version/STPbyq4N)；[NeoForge 公开源码和 LICENSE](https://github.com/yuhhamu/FluidRouterUpgrade/tree/7702c0e897f3857f7487aaa23117b8c0657b5bf4)。
- [Modern Industrial Routers 作者项目](https://github.com/MatyrobbrtMods/ModernIndustrialRouters)。本次查找未发现的所有能力均保留「暂未发现」而非断言没有其他实现。
