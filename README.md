# YSM VR Tracking Addon (ysmvr)

把 Vivecraft 的 VR 全身追踪数据实时驱动到 Yes Steve Model 的玩家模型骨骼上，
并提供客户端调试指令手动验证骨骼写入路径。

## 当前版本

**v0.3.99-dev（测试版）**

游戏内跟随 Minecraft 当前语言。桌面模拟器通过窗口左上角的语言菜单切换，选择会单独记住。现支持简体中文、繁體中文、English、日本語、한국어、Русский、Deutsch、Français、Español、文言（華夏）、LOLCAT 和 Pirate Speak。见[语言设置](docs/languages.md)。

无需头显即可打开[桌面全身追踪模拟器](docs/desktop-simulator.md)。从 Release 下载桌面 JAR 并用 Java 17 运行，或在游戏里输入 `/ysmvr sim gui`。两个入口共用模拟输入和回放文件，均不改动模式 5 的正式追踪逻辑。

模拟器可读取本机 OpenYSM 默认女生模型。左侧显示输入和联动，右侧显示四肢 IK 结果。试试第 3 页的「41 右脚掉线」，按「下一处」定位到第 73 帧。共 42 个预设动作，可用 K 组合关键帧，也能在「人体实验」里改变身材和肩、背、重心的动作。详见[异常定位和关键帧操作](docs/desktop-simulator.md)。

游戏内「总设置 → 界面」新增「校准向导与追踪状态」和「模型配置管理」。模拟器顶部的向导演示只读取模拟输入。戴上头显后在游戏中用 `/ysmvrrec 20` 录制 20 秒 Vivecraft 房间姿态，`/ysmvrrec stop` 提前保存。回放文件只保存在本机。

本项目当前是兼容 Vivecraft + Yes Steve Model 的客户端追踪适配测试版，
核心功能仍在实机迭代中，接口与行为可能随版本变化。

| 适配组件 | 测试版本 |
|---|---|
| Minecraft | 1.20.1 |
| Forge | 1.20.1-47.4.3 |
| Vivecraft | 1.20.1 1.3.x（开发期参考 1.3.15） |
| 官方 Yes Steve Model | 旧 3.0-dev 接口实验，公开 3.0 快照需独立适配 |
| ModernYSM / OpenYSM | 2.6.x 社区重实现 |

- 客户端 mod，仅驱动本地玩家 YSM 模型姿态；
- 支持 Vivecraft 全身追踪（腰、脚、膝、肘、手）；
- 新增模式 5 `全身（T字校准实验）`：通过 T 字校准让完整身体跟随玩家，
  包含躺下 / 趴下 Root 适配，目前仍属实验功能。

## 运行平台

| 平台 | modId | 说明 |
|---|---|---|
| 官方 YSM 3.0 | `ysm` | 源码保留早期 3.0-dev 桥接。此发布版的运行目标是 OpenYSM |
| ModernYSM 2.6.x | `yes_steve_model` | 社区重实现（OpenYSM），替代官方混淆 2.6.5 |

运行时按已加载 mod 自动选择桥接（[ActiveBridge.java](src/main/java/com/elfmcys/ysmvr/ActiveBridge.java)）。
注意：ModernYSM 的类名与官方混淆 2.6.5 jar 不互通，必须安装 ModernYSM 构建产物。

## 工作原理

- `VivecraftPoseTracker`（Vivecraft `Tracker`，PER_FRAME）每帧读取 `VRClientAPI.getWorldRenderPose()`，
  把追踪数据写入本地玩家的 `PoseOverrideStore`。
- 各平台的 pose controller（`VrPoseController` / `ModernVrPoseController`）实现 YSM 的
  `IAnimationController`，把覆盖值作为骨骼变换队列提交给 `AnimationProcessor`。
  挂载时机晚于 YSM 内建 controller，队列提交顺序靠后，因此覆盖 coded controller 的结果；
  清除覆盖后由 processor 的尾过渡在 ~3 tick 内平滑回到默认姿态。
- 调试指令直接向 `PoseOverrideStore` 写入，绕过 Vivecraft，用于先验证骨骼驱动路径本身。

## 构建前置依赖

构建本模组前，需要准备以下环境与本地依赖：

### 1. 基础环境

- JDK 17（Gradle Java toolchain 使用 17；
  `build.gradle` 的 Minecraft artifact 任务默认尝试 Java 22，可通过 `JAVA_HOME` 覆盖）；
- Minecraft 1.20.1 Forge 开发环境（由 `legacyForge` / NeoForge ModDevGradle 自动下载）；
- Gradle Wrapper（仓库自带 `gradlew` / `gradlew.bat`）。

### 2. 平台依赖 dev jar（编译需准备两份）

| 依赖 | 说明 | 默认路径属性 |
|---|---|---|
| 官方 YSM 3.0 dev jar | 源码构建：`./gradlew build -x test -x verifyBuiltinModelIndex -x generateBuiltinModelIndex -x generateBuiltinDefaultContract` | `ysm_dev_libs` + `ysm_dev_jar_name` |
| ModernYSM / OpenYSM forge dev jar | `cd ModernYSM-1.20.1-forge && ./gradlew :forge:build` | `moderysm_dev_libs` + `moderysm_dev_jar_name` |

在 `gradle.properties` 中把这两个目录指向你自己的本地构建产物：

```properties
ysm_dev_libs=../extracted/dev-1.20/YesSteveModel-dev-1.20/build/libs
ysm_dev_jar_name=ysm-3.0-dev-forge+mc1.20.1.jar

moderysm_dev_libs=../extracted/moderysm/ModernYSM-1.20.1-forge/forge/build/libs
moderysm_dev_jar_name=openysm-forge-2.6.6.6-dev-shadow.jar
```

### 3. 编译

```powershell
.\gradlew.bat build --offline
```

- `src/stubs` 是编译期 Vivecraft API 桩，只参与编译，不会打进最终 jar；
- 运行时需要安装真实的 Vivecraft 本体与 YSM / ModernYSM。

## 运行验证（游戏内）

mods 目录需要（二选一平台）：

- **ModernYSM 路线（当前验证目标）**：`openysm-forge-*.jar`（forge 构建产物）+
  Vivecraft Mod 1.20.1  1.3.0 + 本模组 jar + Forge 1.20.1
- **官方公开 3.0 快照**：请使用对应的联调版本。

## 调试指令（客户端）

| 指令 | 说明 |
|---|---|
| `/ysmvr bone <name> rot <rx> <ry> <rz>` | 设置骨骼旋转（度，模型空间） |
| `/ysmvr bone <name> pos <x> <y> <z>` | 设置骨骼位置（模型单位，1 格 = 16） |
| `/ysmvr bone <name> scale <x> <y> <z>` | 设置骨骼缩放 |
| `/ysmvr bones` | 列出当前模型骨骼（带 `[覆盖中]` 标记） |
| `/ysmvr clear [<name>]` | 清除全部/指定骨骼覆盖 |
| `/ysmvr head <pitch> <yaw>` | 快捷设置 Head 骨骼（度） |
| `/ysmvr vr on\|off` | Vivecraft 追踪开关 |
| `/ysmvr status` | 桥接平台/模型/控制器/VR 状态 |

验证顺序建议：先在非 VR 环境用 `bone`/`head`/`clear` 确认手动驱动生效，再开 VR 看追踪映射。

## 当前限制

- 模式 5 `全身（T字校准实验）` 仍在实机调试，躺下 / 趴下 / 坐姿可能继续调整；
- 追踪姿态只作用于本地客户端，不含跨端同步；
- 不包含 Minecraft / Forge / Vivecraft / YSM / OpenYSM 本体或美术资源；
- 使用前请确认所安装的各个 mod 版本与上表兼容。

## 许可证

本项目采用 **GNU Lesser General Public License v3.0 (LGPL-3.0)**。

- 完整许可证见 [LICENSE](LICENSE)；
- 第三方组件与归属见 [THIRD-PARTY.md](THIRD-PARTY.md)；
- 本仓库不包含 Minecraft / Forge / Vivecraft / YSM / OpenYSM 本体或美术资源。
