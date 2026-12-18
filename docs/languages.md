# YSMVR 语言设置

**Minecraft**　在选项中切换游戏语言，等资源重新加载后再打开 YSMVR。用 `/ysmvr quick` 可以直接检查快速设置。按 Esc 退出即可保留当前设置。没有匹配的语言包时，默认显示英语。

**独立模拟器**　运行 Release 中的桌面 JAR，用左上角的语言菜单选择语言。首次启动按系统语言选择，此后优先使用你选过的语言。偏好文件位于 `%USERPROFILE%\YSMVR\desktop-language.txt`，与 Minecraft 的语言和玩家配置分开保存。

动作名称、按钮、提示以及向导文字跟随界面语言。既有回放的片段名、模型名、文件路径、指令、骨骼标识和开发日志保留原文。模拟器的校准演示不会修改游戏设置。

## 可选语言

| 语言 | 代码 |
|---|---|
| 简体中文 | `zh_cn` |
| 繁體中文（台灣） | `zh_tw` |
| 日本語 | `ja_jp` |
| English (US) | `en_us` |
| Русский | `ru_ru` |
| 한국어 | `ko_kr` |
| Deutsch | `de_de` |
| Français | `fr_fr` |
| Español | `es_es` |
| 文言（華夏） | `lzh` |
| LOLCAT（英文萌喵语） | `lol_us` |
| Pirate Speak（海盗英语） | `en_pt` |

## 维护与复核

语言文件位于 `src/main/resources/assets/ysmvr/lang/`。为保证数值精度，保留原有的 `{.1f}`、`{.2f}`、`{.3f}`、`%s`、换行与拼接空格。使用 `gradlew.bat LanguageChecks` 检查格式和切换。使用 `java -Djava.awt.headless=true -jar desktop/YSMVR-Desktop.jar --languages desktop/preview/languages` 重新生成预览。

如果发现翻译不自然、截字或缺字，记下所选语言、界面名称和原文，附截图即可。
