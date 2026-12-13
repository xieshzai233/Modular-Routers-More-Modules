# Changelog / 更新日志

## [0.6.5](https://github.com/xieshzai233/Modular-Routers-More-Modules/releases/tag/v0.6.5)

- 修复精确样本过滤中相同耐久会误触发组件“任一”匹配的问题。
- 补全流体和化学品传输故障日志中的请求、抽取、送达与退回信息。
- 预编译样本组件列表，正常传输时省去构建来源诊断 NBT 的开销。
- 重绘组件过滤器与玩家供电 Mk1、Mk2 界面，支持直接切换过滤页签，显示绑定玩家和供电范围。

- Fix damage alone satisfying ANY component matching on worn samples.
- Include settlement details in fluid and chemical transfer fault logs.
- Cache sample component keys and defer origin NBT creation until a transfer fails.
- Restyle the component filter and Player Power Mk1/Mk2 screens with Modular Routers textures, direct tabs, owner and range details.

## [0.6.4](https://github.com/xieshzai233/Modular-Routers-More-Modules/releases/tag/v0.6.4)

- 修复精确样本过滤崩溃、样本槽位映射和模式互斥问题。
- Fix exact-sample filter crashes, sample slot mapping and mode exclusivity.

## [0.6.3](https://github.com/xieshzai233/Modular-Routers-More-Modules/releases/tag/v0.6.3)

- 新增样本精确匹配与组件 AND/OR 模式，支持默认数据组件。
- Add exact sample matching, AND/OR component modes and default item component selection.

## [0.6.2](https://github.com/xieshzai233/Modular-Routers-More-Modules/releases/tag/v0.6.2)

- 修复流体余量编码、供电故障隔离、计时编辑冲突同步及调节取整。
- Fix fluid remainder encoding, player charging fault isolation, timing edit resync and regulation rounding.

## [0.6.1](https://github.com/xieshzai233/Modular-Routers-More-Modules/releases/tag/v0.6.1)

- 修复编辑器渲染与样本选择器提示，移除辐射防护拓展。
- Fix editor rendering and sample picker tooltips; remove the radiation safety augment.

[Earlier releases / 更早版本](https://github.com/xieshzai233/Modular-Routers-More-Modules/releases)
