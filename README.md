# Modular Routers Chemical Logistics

目标：Minecraft 1.21.1、NeoForge 21.1.248、Java 21。必装前置是 Modular Routers 13.2.7。Mekanism 10.7.19.85 是可选前置，仅在加载时注册化学品模块并启用其配方；普通流体、能量和控制模块无需 Mekanism。联机请保持两端的 Mekanism 安装状态一致；已有化学模块的存档移除 Mekanism 后不会保留这些模块的注册项。不内嵌或依赖 RouterUpgradeCore。许可证：MIT。1.20.1 Forge 不支持。

从 Alpha 2 升级前，**先在旧版把隐藏罐中的化学品排到外部罐并备份存档**。旧隐藏库存、旧模式升级及旧过滤命令不迁移。新版本在路由器原有缓存槽放入兼容化学品罐，随后安装化学品 Mk1/Mk2/Mk3 或化学品分配模块。普通流体模块和化学品模块的接口不同。

设置与验证清单见 [罐式物流说明](docs/TANK-TRANSPORT.md)。旧版阶段文档保留作 Alpha 2 历史参考。构建和自动测试仅在 GitHub Actions 运行。云端编译成功不替代游戏联调。

## 游戏内说明书

安装适用于 Minecraft 1.21.1 / NeoForge 的 Patchouli 后，在 Modular Routers 原有说明书的「模块」「拓展」「升级」分类中查看本附属的物品。每件物品均有简体中文和英文的用途、操作与合成配方；其他语言回退到英文。六个化学品条目仅在 Mekanism 加载时显示。不需要另一本书；不安装 Patchouli 也不影响附属功能。
