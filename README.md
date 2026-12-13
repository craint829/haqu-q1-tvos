# CleanYourTV · 哈趣 Q1 版

![CleanYourTV 哈趣 Q1 版](docs/images/banner.svg)

**CleanYourTV 的清爽桌面，适配哈趣 Q1 投影仪，并加上玻璃网络面板与后台静默 VPN 开关。**

> 上游是 [CleanYourTV](https://github.com/Gathin23/cleanyourtv)（MIT）。本分支在它之上做哈趣 Q1 适配与新增功能，
> 主体代码采用 MIT，保留上游与第三方许可证；GitHub 自动检查覆盖公开文件清单、单元测试与 Android 构建。

| 项目 | 实测值 |
| --- | --- |
| 设备 | 哈趣 Q1（HQQ1）投影仪 |
| 系统 | Android 9 / API 28，无 root |
| 架构 / 显示 | armeabi-v7a，1920×1080，密度 240 |
| 内存 | 823 MB，zram 500 MB |

## 这个分支新增了什么

| 功能 | 说明 |
| --- | --- |
| **玻璃质感网络面板** | 从顶栏胶囊打开，半透明毛玻璃而非黑底，能透出后面的壁纸 |
| **VPN 后台静默启停** | 面板开关直接在后台启停 Clash 隧道，**全程不显示 Clash 界面**，不使用无障碍点击 |
| **VPN 徽标** | 胶囊只在隧道存在时显示 VPN 徽标，关闭时只显示 Wi‑Fi 名称 |
| **状态判定不看文案** | 用 `ConnectivityManager` 的 `TRANSPORT_VPN` 判定，与 Clash 的界面语言无关 |

VPN 后台开关的原理、权限阻塞点与清单补丁的坑见 [后台开关说明](docs/VPN-BACKGROUND.md)；
补丁脚本与桥接应用源码在 [integrations/clash-vpn](integrations/clash-vpn/README.md)。

![VPN 后台静默开关调用链](docs/images/vpn-flow.svg)

## 实机截图

以下都是哈趣 Q1（1920×1080）上的实拍画面。

**桌面主屏**——顶栏胶囊依次是输入源、Wi‑Fi / VPN、应用库与简洁桌面设置。

![桌面主屏](docs/images/screenshot-home.jpg)

**网络面板**——半透明毛玻璃，可透出后面的壁纸；VPN 关闭时胶囊只显示 Wi‑Fi 名称。

| VPN 开启 | VPN 关闭 |
| --- | --- |
| ![网络面板 VPN 开启](docs/images/screenshot-network-panel-vpn-on.jpg) | ![网络面板 VPN 关闭](docs/images/screenshot-network-panel-vpn-off.jpg) |

**应用库与桌面设置**

| 应用库 | 简洁桌面设置 |
| --- | --- |
| ![应用库](docs/images/screenshot-app-library.jpg) | ![简洁桌面设置](docs/images/screenshot-settings.jpg) |

## 哈趣 Q1 适配清单

这台投影仪的固件与标准 Android TV 差别很大，下列适配都落在代码或主题配置里：

| 适配项 | 做法 | 位置 |
| --- | --- | --- |
| **原厂桌面回拉** | 三连 Home 切换与回拉的目标改为当贝桌面 `com.dangbei.leard.leradlauncher`，也作为代码默认值 | `CleanHomeController`、`stock_home_redirect` |
| **设置入口** | 系统没有可用的标准设置页时，回退到当贝设置 `com.dangbei.haqusetting` | `settings_fallback_components`、`Config.settingsFallback` |
| **输入源 / HDMI** | 用 CVTE 的信号源面板打开输入源，而不是标准 TV 输入接口 | `source_panel_service`、`source_panel_action` |
| **Wi‑Fi 设置** | 面板的 Wi‑Fi 行走厂商深链 `haqu://setting:8080/...` | `wifi_settings_uri` |
| **网络面板 + VPN** | 见上表；桥接应用与补丁版 Clash 一起安装 | `NetworkPanelActivity`、`VpnProfileControl` |
| **应用大横幅** | 网易云音乐 TV 没有横幅资源，桌面用自带图标合成一张 | `app_banners`、`banner_netease_music.png` |
| **广告体检的屏保目标** | 体检页检查并可停用的是当贝屏保 `com.dangbei.lerad.screensaver` | `CleanState.SAVER`、`custom-tools/clean_tv.py` |
| **只有普通入口的应用** | 文件管理等只有 `LAUNCHER` 入口、没有 TV 入口的系统应用，可从「＋」应用库加入主屏并正常启动 | `AppLibraryDialog`、`MainActivity` |
| **壁纸与闲置时钟** | 静态壁纸、顺序轮换、闲置时钟共用一套图集；4K 视频背景为可选能力 | 主题配置 |

设备档案见 [haqu-q1.json](docs/device-profiles/haqu-q1.json)，主题配置见 [haqu-q1-inputs](themes/haqu-q1-inputs/config.json)，
逐项验证状态以设备档案的 `capabilities` 为准。

## 一键整合包

Release 的整合包内含桌面、补丁版 Clash、桥接应用与安装脚本，装完即可使用后台 VPN 开关：

1. 电视打开 USB 调试／网络调试，电脑装好 adb；
2. 解压后执行 `sh install.sh`（macOS / Linux）或双击 `install.bat`（Windows）；
3. 首次打开 Clash，导入**你自己的**订阅并点一次系统 VPN 授权的「确定」。

完整步骤、常见问题与回退见 [哈趣 Q1 安装与使用说明](docs/HAQU-Q1.md)。

## 从源码构建

```text
python -m unittest discover -s custom-tools -p test_*.py -v
python -m unittest discover -s companion/tests -v
python -m unittest discover -s tests -v
python scripts/check_public.py
sh launcher/gradlew -p launcher --no-daemon testReleaseUnitTest lintRelease assembleDebug assembleRelease
```

JDK 17 · Python 3.12 · Gradle 8.14.3 · Android SDK 36 / Build Tools 35.0.0 · Android 8+。
构建与签名细节见 [构建说明](docs/BUILD.md)。**仓库不放维护者密钥、个人配置或第三方 APK。**

## 可选模块

SmartTube 中文与网速补丁、个人网络配置迁移等扩展能力，入口见
[可选扩展](docs/OPTIONAL-MODULES.md) 与 [播放网络](docs/PLAYBACK-NETWORK.md)。
**这些模块没有在哈趣 Q1 上验收**，需要时自行验证。

## 边界

新桌面避开了原桌面推荐/促销布局，但**不代表去掉所有系统广告，也不处理视频 App 的片头、中插和画面植入**。
设备无 root：zram 容量、swappiness 与低内存回收阈值都不可调，虚拟内存无法扩大。
实体遥控器的方向键单步、三连 Home、待机唤醒、冷启动与完整回退仍需在真机上逐项验收，
见 [已知限制](docs/KNOWN-LIMITATIONS.md)。

## 上游与许可

- 上游：[CleanYourTV](https://github.com/Gathin23/cleanyourtv)（MIT）——简洁主页、应用库与排序、主题/壁纸轮换、闲置时钟等基础能力。
- Home 守护与恢复机制沿用 [Aerial](https://github.com/pengchujin/aerial-tv) 定制经验（MIT）。
- SmartTube 相关补丁来自 [yuliskov/SmartTube](https://github.com/yuliskov/SmartTube)。
- 保留 [CleanYourTV MIT](LICENSE)、[Aerial MIT](LICENSE-AERIAL)、[Outfit 字体 OFL](launcher/FONT-LICENSE-OFL.txt)；新增代码采用 MIT。
  详细来源见 [第三方说明](THIRD_PARTY_NOTICES.md)。

**关于整合包里的 Clash：** 补丁版 Clash for Android（原作者 Kr328，上游仓库已下线）**不是官方版本**，
由本分支用自签名密钥重新签名，只修改了清单中的两个属性（`TunService` 导出与 `android:sharedUserId`），未改动业务代码。
其许可以上游为准，本分支不把它改成 MIT，也不提供任何订阅或节点。仓库内只包含补丁脚本与桥接应用源码，二进制只在 Release 资产中提供。

公开包不含个人壁纸、第三方 APK、网络订阅、账号和设备备份。品牌属于各自权利人，
本项目与电视厂商、Google、Clash、SmartTube 等没有官方隶属关系。
