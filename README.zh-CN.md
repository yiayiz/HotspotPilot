# 热点哨兵 HotspotPilot

[![release](https://img.shields.io/github/v/release/yiayiz/HotspotPilot?label=release)](https://github.com/yiayiz/HotspotPilot/releases) [![license](https://img.shields.io/github/license/yiayiz/HotspotPilot?label=license)](LICENSE) [![downloads](https://img.shields.io/github/downloads/yiayiz/HotspotPilot/total?label=downloads)](https://github.com/yiayiz/HotspotPilot/releases) ![platform](https://img.shields.io/badge/platform-Android-green) ![language](https://img.shields.io/badge/language-Kotlin%2099.8%25-blue) [![code size](https://img.shields.io/github/languages/code-size/yiayiz/HotspotPilot?label=code%20size)](https://github.com/yiayiz/HotspotPilot) [![last commit](https://img.shields.io/github/last-commit/yiayiz/HotspotPilot?label=last%20commit)](https://github.com/yiayiz/HotspotPilot/commits/main)

**中文** | [English](README.md)

Android 应用（包名 `com.fang.hotspotpilot`），按可配置规则自动开关手机热点。适配 vivo X Fold 5（V2436A，Android 17 / OriginOS 17.0），不限于该机型。

<img src="icon-final-preview.png" width="240" alt="热点哨兵图标" />

## 功能特性

- 规则条件：已连接 WiFi（从扫描列表选择）、附近有 WiFi（可多选 + 信号门槛）、蓝牙设备（已连接 / 未连接指定设备，从已配对列表选择或手动输入名称）、地理围栏（多个点，公里半径）、时间段（每天/工作日/节假日/周末/自定义星期/自定义日期，支持跨零点）。
- 多条条件为“且”关系；同一时刻只有一条规则生效：按优先级数字从大到小（相同优先级按列表顺序）取第一条全部条件满足的规则，其余跳过；没有任何规则命中时保持当前热点状态不变。生效的规则在列表卡片上显示“当前生效”标签。
- 只在“命中的规则发生变化”时切换热点：系统或手动关闭热点后不会被强行重开。
- 每条规则可设“命中后评估间隔”（分钟，0 = 用默认频率）：该规则生效期间，自动评估/扫描/定位改为每 N 分钟一次，例如连上蓝牙耳机后 30 分钟一次、在家连上 SS.6 后 60 分钟一次。
- 事件唤醒：即使处于长间隔，WiFi 开关/连接变化、蓝牙开关/设备连接变化、解锁手机时会自动提前评估一次并刷新定位与扫描，规则切换无需手动点“立即评估”。
- 静默时段（可配置，如 00:00–07:00，支持跨零点）：时段内不评估、不扫描 WiFi、不定位，只在静默结束时恢复；手动“立即评估”仍执行。
- 命中规则变化时立即执行（不再有防抖等待），两次热点切换至少间隔 60 秒。
- 后台常驻前台服务 + 开机自启 + 15 分钟看门狗；标准/省电/最省电三档频率（30s/60s/300s 评估，60s/120s/360s 扫描与定位）。
- 日志最多保留 200 条；切换热点、Shizuku 断开时发通知。
- 所有规则、围栏、设置与日志只保存在本机，不上传任何数据。

## 下载安装

前往 [Releases](../../releases/latest) 下载最新版 `HotspotPilot-v1.2.0.apk`（minSdk 26 / Android 8.0+，targetSdk 35，debug 证书签名，可直接安装）。

- 当前版本：v1.2.0（versionCode 7）
- 历史版本与改动见 [CHANGELOG.md](CHANGELOG.md)

## 使用前准备

### 1. 安装并激活 Shizuku

热点开关通过 Shizuku 的 UserService（shell 身份，UID 2000）调用系统 `ITetheringConnector.startTethering/stopTethering` 和 `IWifiManager.getWifiApEnabledState`，不需要配置热点名称或密码，直接切换系统热点开关（沿用系统已保存的热点配置）。

1. 安装 Shizuku（应用商店或 GitHub 搜索 Shizuku / `moe.shizuku.privileged.api`，本机已安装 v13.6.0）。
2. 启动 Shizuku 服务，两种方式：
   - 无线调试（无需电脑）：开发者选项中开启“无线调试”，打开 Shizuku →“通过无线调试启动”，按提示配对。
   - 电脑 USB（本机已验证）：`adb shell /data/app/~~xxx/moe.shizuku.privileged.api-xxx/lib/arm64/libshizuku.so`（路径可用 `adb shell dumpsys package moe.shizuku.privileged.api | grep codePath` 查到，13.6.0 起启动脚本改为 native 库 `libshizuku.so`）。
3. 打开热点哨兵 →「状态」页 → 点击“Shizuku 授权”，允许后显示“已连接”。
4. 手机重启后 Shizuku 会停止，需要重新激活（无线调试或电脑 USB）；本应用会检测并在通知/日志中提醒。

### 2. 权限

在「状态」页的“权限检查”里逐项点击授予：

- 定位权限（前台）：地理围栏需要；后台定位建议选“始终允许”。
- 通知权限：常驻运行通知与切换提醒。
- 电池优化白名单：点击“电池优化白名单”并允许（同时 Shizuku 连接后会自动执行 `cmd deviceidle whitelist +com.fang.hotspotpilot`）。
- 无障碍兜底（可选，默认关闭）：开启后需在系统设置中启用“热点哨兵 · 热点开关兜底”无障碍服务；仅在 Shizuku 切换失败时，通过快捷设置面板点击“热点”磁贴兜底。

### 3. vivo / OriginOS 保活建议

1. 设置 → 电池 → 后台耗电管理 → 热点哨兵：选择“允许后台高耗电”。
2. 设置 → 电池 → 更多设置 → 睡眠模式：关闭或把本应用加入白名单。
3. 最近任务卡片下拉，点击“锁定”本应用。
4. 设置 → 应用与权限 → 权限管理 → 自启动：允许热点哨兵自启动。

## 界面说明

- **规则**：规则列表（按优先级从高到低展示，同优先级保持创建顺序）。卡片显示规则名、启用开关、条件标签与操作标签；当前生效的规则带“当前生效”标签；设置了独立评估间隔的规则额外显示“命中后每 N 分钟评估”标签。点击卡片编辑，右侧开关启用/停用，长按或编辑页内删除。新建/编辑规则时可添加：已连接的 WiFi、附近有 WiFi、蓝牙设备、地理围栏、时间段；并可设置“命中后评估间隔（分钟，0 = 使用默认频率）”。
- **围栏**：新建/编辑地理围栏（名称、WGS-84 经纬度、半径公里）。点击“在地图上选点”打开地图（默认高德瓦片，自动做 WGS-84 ↔ GCJ-02 转换；可在设置切换 OpenStreetMap），点击地图选点、拖动/缩放，圆圈预览半径。
- **状态**：运行状态（服务、Shizuku、热点、WiFi、蓝牙、位置、命中规则、上次切换、上次评估、下次评估、错误）、快捷操作（启动/停止监控、立即评估、重置规则状态、测试热点开关、Shizuku 授权、电池优化白名单、无障碍设置、应用详情；按钮文字均单行显示）、权限检查、最近日志。
- **日志**：最多 200 条，可清空。
- **设置**：频率模式（标准 30 秒评估 / 60 秒扫描定位、省电 60 秒 / 120 秒、最省电 300 秒 / 360 秒）、静默时段（开关 + 起止时间，默认关闭，默认 00:00–07:00）、地图源、无障碍兜底、节假日编辑（2026/2027 官方 + 2028 推算，可修改并覆盖内置数据）、使用说明。所有设置即时生效；修改频率模式、静默时段、规则或启停规则后，服务会立即按新配置重新评估一次并重排下次时间。

## 规则语义细节

- **已连接的 WiFi**：WiFi 关闭或未连接该 SSID 时不成立。
- **附近有 WiFi**：WiFi 关闭时不成立；扫描结果中任一所选 SSID 的信号强度 ≥ 门槛（默认 -100 dBm 即不限）即成立；当前已连接的 SSID 视为存在。
- **蓝牙设备**：“已连接该设备”= 当前有蓝牙连接设备的名称包含该设备（不区分大小写）；“未连接该设备”= 该设备当前未连接（蓝牙关闭时也算未连接）；未授予“附近的设备”权限或设备不支持时不成立。设备可从已配对列表选择，也可手动输入名称。
- **地理围栏**：“位于围栏内”= 位于所选任一围栏内；“位于围栏外”= 不在所选任何围栏内；没有定位或围栏已被删除时不成立。
- **时间段**：开始时间含、结束时间不含；跨零点（如 22:00–06:00）按开始那天判断日期类型；支持“全天”。
- **工作日/节假日**：工作日 = 周一至周五且不在节假日，或调休上班日；节假日/休息日 = 非工作日；周末 = 周六/周日（按字面，不因调休改变）。
- **切换策略**：每轮评估取最高优先级命中规则（同一时刻只有一条规则生效），首次命中即确认执行；确认结果与上次已执行的规则不同才动作；若热点已是目标状态则只记录不切换；距离上次切换不足 60 秒时暂不切换，并在下一轮（按运行频率的短间隔）重试，不会等长间隔。
- **独立评估间隔**：规则的 `命中后评估间隔` 大于 0 且该规则为当前生效规则时，下一轮自动评估/扫描/定位推迟到该间隔后（上限 1440 分钟）；没有生效规则或生效规则间隔为 0 时按“设置 → 运行频率”执行。
- **事件唤醒**：服务监听 WiFi 开关与连接变化、蓝牙开关与设备连接/断开、解锁手机（`USER_PRESENT`）广播；收到后立即评估一次并刷新定位与 WiFi 扫描（解锁只在长间隔规则生效时才强制刷新），因此规则切换不会因为长间隔而延迟；静默时段内仍然跳过。
- **静默时段**：自动评估在静默时段内直接跳过（不调用 Shizuku、不扫描、不定位），并把下次评估排到静默结束；手动“立即评估”不受限制。
- **手动操作**：
  - “立即评估”：强制按当前命中规则执行一次（忽略冷却和“规则未变化”的限制），并强制刷新定位与扫描。手动关闭热点后想按规则重新打开，点它即可。
  - “重置规则状态”：清空“上次命中规则”记录并立即按当前命中规则执行。
  - 周期性自动评估仍只在命中规则发生变化时动作，所以手动或系统关闭热点后不会被自动重开。

## 节假日数据

- 2026、2027：国务院办公厅官方放假安排（2027 年为国办发明电〔2026〕10号）。
- 2028：官方安排通常要到 2027 年 11 月才公布，内置为按现行原则推算的估计值（元旦 1/1–1/3、春节 1/25–2/1、清明 4/4、劳动节 5/1、端午 5/28、国庆 10/1–10/7，无调休上班日），可在「设置 → 节假日」中修改。

## 已知限制与排查

- 热点开关依赖 Shizuku UserService 反射调用系统隐藏接口。不同系统版本类名/方法签名可能有差异，代码已做多候选兼容（`TetheringManager$TetheringRequest$Builder` / `TetheringRequest$Builder`、`getWifiApEnabledState` / `getWifiApState`、`dumpsys tethering` / `dumpsys wifi` 兜底）。若「状态 → 测试热点开关」失败，日志会记录具体错误；可开启无障碍兜底。
- 附近 WiFi 扫描使用 `cmd wifi start-scan` + `cmd wifi list-scan-results`（shell 身份），部分系统可能限制扫描频率或返回格式不同，解析器已做容错。
- 高德瓦片为 GCJ-02 坐标，应用内部统一存 WGS-84，地图选点自动换算；高德瓦片接口为公开网页瓦片，若失效可在设置切换 OSM。
- OriginOS 桌面会把第三方自适应图标统一裁成正圆，图标按圆形观感设计；下拉通知中心的图标缓存如未刷新，切换一次深色模式或重启手机即可更新。
- 已在 vivo X Fold 5（V2436A，Android 17 / OriginOS 17.0）上实测：Shizuku 13.6.0 UserService 连接正常；热点状态通过 `IWifiManager.getWifiApEnabledState()` 读取（11 关 / 13 开）；开关热点通过 `ITetheringConnector.startTethering/stopTethering`（请求禁用运营商开通界面并豁免 entitlement 检查）实现，单次开关约 1.5 秒；“测试热点开关”与规则“公司开热点”均验证通过。
- 热点开关的回调（IIntResultListener）在该机型上未回调，已改为调用后轮询热点状态确认，实测可靠。
- 后台保活（OriginOS 的“后台高耗电”“自启动”“睡眠模式白名单”）无法通过 adb 设置，需按上面“vivo / OriginOS 保活建议”手动设置。

## 版本记录

| 版本 | 日期 | 主要改动 |
| --- | --- | --- |
| [v1.2.0](../../releases/tag/v1.2.0) | 2026-12-30 | 长间隔规则事件唤醒（WiFi/蓝牙/解锁广播立即评估并重排下次时间）；新增“最省电”档（300 秒评估 / 360 秒扫描定位）；去掉“切换控制（防抖/冷却）”与“保存设置”，设置即时生效，状态页去掉“待确认”；新图标“午夜霓虹”与通知小图标 |
| [v1.1.0](../../releases/tag/v1.1.0) | 2026-12-29 | 边到边适配；蓝牙设备条件（已配对列表选择 + 已连接/未连接）；每规则评估间隔；静默时段；规则卡片“当前生效”标签；快捷按钮单行；改规则/设置后服务立即重估 |
| [v1.0.0](../../releases/tag/v1.0.0) | 2026-12-29 | 首个版本：规则引擎（已连接 WiFi / 附近 WiFi / 地理围栏 / 时间段与节假日）、优先级、防抖与冷却、Shizuku 开关热点、无障碍兜底、前台服务与看门狗、地图选点、日志、设置 |

完整改动见 [CHANGELOG.md](CHANGELOG.md)。

## 构建

```bash
./gradlew assembleDebug        # 调试包
./gradlew assembleRelease      # 发布包（debug 证书签名）
./gradlew testDebugUnitTest    # 单元测试（36 项）
```

工具链：JDK 17、Android SDK 35、Gradle 8.9、AGP 8.7.3、Kotlin 2.0.21。需在 `local.properties` 中写 `sdk.dir=<Android SDK 路径>`。

## 技术栈与致谢

- 语言：Kotlin（另有 1 个 AIDL 接口文件 `IHotspotService.aidl`）
- [AndroidX](https://developer.android.com/jetpack/androidx) / [Material Components](https://github.com/material-components/material-components-android)（Apache-2.0）
- [osmdroid](https://github.com/osmdroid/osmdroid)（Apache-2.0）：地图选点
- [Shizuku](https://github.com/RikkaApps/Shizuku-API)（Apache-2.0）：热点开关
- [HiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass)（Apache-2.0）
- 高德地图瓦片、OpenStreetMap 地图数据

## 许可证

[MIT](LICENSE)
