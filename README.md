# Modular Routers Chemical Logistics

目标：Minecraft 1.21.1、NeoForge 21.1.248、Java 21。运行前置为 Modular Routers 13.2.7 和 Mekanism 10.7.19.85；罐式重构分支不内嵌或依赖 RouterUpgradeCore。许可证：MIT。1.20.1 Forge 不支持。

从 Alpha 2 升级前，**先在旧版把隐藏罐中的化学品排到外部罐并备份存档**。旧隐藏库存、旧模式升级及旧过滤命令不迁移。新版本在路由器原有缓存槽放入兼容化学品罐，随后安装化学品 Mk1/Mk2/Mk3 或化学品分配模块。普通流体模块和化学品模块的接口不同。

设置与验证清单见 [罐式物流说明](docs/TANK-TRANSPORT.md)。旧版阶段文档保留作 Alpha 2 历史参考。构建和自动测试仅在 GitHub Actions 运行。云端编译成功不替代游戏联调。
