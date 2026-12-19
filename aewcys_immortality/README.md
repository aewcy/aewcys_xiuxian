# 太初修身 · Aewcy's Immortality (`aewcys_immortality`)

Minecraft **1.21.1** · NeoForge **21.1.267** · Java **21** 模块化修仙核心模组。

## 核心玩法与特性

- **双开局模式**：可选「正常模式（自选先天灵根与资质）」或「真实修仙（隐去灵根，持 **测灵球** 验灵入道）」。
- **蒲团打坐吐纳**：6 个小麦合成 **草编蒲团**，放置后右键坐下即可盘膝吐纳涨修为与 `2.5x` 回灵（`[Shift]` 起身结束打坐）。
- **五行千分制灵根 & 寿元轮回**：真实 `0.5 游戏日 = 1 寿元年`，寿尽强制轮回重修，并与炼丹耐药数据自动联动清空。
- **渐进境界成长（0 凡人 → 7 渡劫真仙）**：
  - 按境界逐步开放 **御剑飞行**（筑基持剑或剑匣）、**短时御空/遁光**（金丹）、**凌虚踏空长行/极速化虹**（元婴+）；
  - `[F]` 切换遁光，飞行中滚轮无极调速，配齐多档音爆/破空风声、贝塞尔剑虹拖尾与 `Voxy / VSS` 超高速区块滞后优先加载。
- **内视面板 `[K]` & 修仙状态体系**：
  - 宣纸江湖风 UI、四格法宝/剑匣槽（`本命剑匣 / 护身法宝 / 辅修灵宝 / 遁法术诀`）、心境稳态、悟性体系、丹毒积郁与个人天劫护盾；
  - 对外暴露零编译依赖跨模组接口 [`CultivationAPI`](src/main/java/com/aewcys/immortality/api/CultivationAPI.java) 与 [`CultivationEvents`](src/main/java/com/aewcys/immortality/api/CultivationEvents.java)，支持与《太上丹经》（`aewcys_alchemy`）及未来法术、阵法模组联动。

## 本地构建与测试

需要 **JDK 21**，若系统默认 JDK 版本不同请先设置 `JAVA_HOME`：

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-21"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"

# 编译打包（产物位于 build/libs/）
.\gradlew.bat build

# 运行自动化玩法测试（GameTest）
.\gradlew.bat runGameTestServer --console=plain
```

> 若本地调试极速遁光区块加载，请将 `vss-0.3.8-neoforge-1.21.1.jar` 放入 `libs/` 目录再运行 `runClient`（仓库源码不含第三方 `.jar`）。
