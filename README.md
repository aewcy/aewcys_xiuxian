# Aewcy's Xiuxian (`aewcys_xiuxian`)

Minecraft **1.21.1** · NeoForge **21.1.267** · Java **21** 模块化修仙模组生态源码仓库。

各核心系统按独立子目录组织、零编译期硬依赖解耦，通过 `ModList` + NeoForge `EventBus` 协同联动：

| 目录 | 模组 ID | 说明 |
| :--- | :--- | :--- |
| [`aewcys_immortality/`](aewcys_immortality/README.md) | `aewcys_immortality` | **太初修身** · 修仙核心主体（灵根、资质、境界破境、打坐吐纳、寿元轮回、丹毒/心境/悟性、御剑与高速遁光、四格法宝槽及跨模组 API） |
| `aewcys_alchemy/` | `aewcys_alchemy` | **太上丹经** · 炼丹配套模组（待合入） |

## 单独构建指定子模组

进入对应模组目录后使用 JDK 21 构建（示例：`aewcys_immortality/`）：

```powershell
cd aewcys_immortality
.\gradlew.bat build
```
