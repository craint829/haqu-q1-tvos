# 哈趣 Q1 安装与使用说明

本分支把 CleanYourTV 客厅版桌面适配到 **哈趣 Q1（HQQ1）** 投影仪，并新增玻璃网络面板与后台 VPN 开关。

| 项目 | 实测值 |
| --- | --- |
| 型号 | HQQ1（哈趣 Q1） |
| 系统 | Android 9 / API 28，无 root |
| 架构 | armeabi-v7a |
| 显示 | 1920×1080，密度 240 |
| 内存 | 823 MB，zram 500 MB |

完整设备档案见 [haqu-q1.json](device-profiles/haqu-q1.json)。

## 整合包内容

| 文件 | 作用 |
| --- | --- |
| `CleanYourTV-HaquQ1.apk` | 桌面本体 |
| `clash-tvbridge.apk` | 补丁版 Clash for Android（非官方，已修改清单） |
| `vpnbridge.apk` | 与 Clash 同 UID 的桥接应用，执行后台启停 |
| `install.sh` / `install.bat` | 一键安装脚本（macOS / Linux / Windows） |
| `README.md` | 本说明的简版 |

## 安装前准备

1. 电视上打开「设置 → 关于 → 连续点击版本号」进入开发者模式，再打开 **USB 调试**（网络调试同理，需先连上同一个局域网）。
2. 电脑安装 adb（Android Platform Tools），命令行能执行 `adb devices`。
3. 第一次连接时电视会弹出授权框，勾选「始终允许」并确定。

## 一键安装

```text
unzip cleanyourtv-haqu-q1-*.zip
cd cleanyourtv-haqu-q1-*
sh install.sh          # macOS / Linux
install.bat            # Windows，双击即可
```

脚本依次执行：

1. 卸载设备上已有的 Clash（**会清空 Clash 配置**，包括已导入的订阅）；
2. 安装补丁版 Clash、桥接应用、桌面；
3. 把桌面设为默认 Home。

脚本结束后电视会自动回到新桌面。

## 首次配置（必须做一次）

1. 打开桌面上的 **Clash** 图标，导入**你自己的**订阅并激活配置。本项目不提供任何订阅或节点。
2. 在 Clash 界面点一次系统 VPN 授权对话框的「确定」。**这一步只能手动完成**；之后桌面的开关不再需要任何授权弹窗。

## 使用：网络面板与 VPN 开关

- 顶栏右侧胶囊显示当前 Wi‑Fi 名称；VPN 隧道存在时，胶囊上会多一个绿色 VPN 徽标。
- 打开面板：用遥控器把焦点移到顶栏的 Wi‑Fi 胶囊（在桌面上按两次「上」，再按「右」），按 **OK**。
- 面板第一行「无线网络」显示当前 Wi‑Fi，按 OK 进入系统网络设置。
- 面板第二行「VPN」是开关：按 OK 切换。开关会在后台启停隧道，**Clash 界面不会出现**。
- 切换结果由系统网络状态判定（`TRANSPORT_VPN`），与 Clash 的界面语言无关；约 12 秒内没到位会提示失败。

## 设为默认桌面

安装脚本已自动设置。若被系统改回：

```text
adb shell cmd package set-home-activity com.gathin.tvhome/.MainActivity
```

## 可选：释放内存

该设备无 root，zram 容量、swappiness 与低内存杀手阈值都不可调，因此只能通过停用常驻应用回收内存。
以下命令全部可逆（`pm enable <包名>` 即可恢复），不会卸载任何应用：

```text
adb shell pm disable-user --user 0 com.dangbei.leard.leradlauncher   # 原厂桌面，防止抢前台
adb shell pm disable-user --user 0 com.dangbei.lerad.rocky           # 当贝下载服务，约 10 MB
```

实测停用后 Free RAM 从约 56 MB 升到约 99 MB。**不要**停用搜狗输入法（`com.sohu.inputmethod.sogou.tv`），
它是设备上唯一的输入法，停用后无法输入 Wi‑Fi 密码；也**不要**停用 `com.dangbei.lerad.etna.haqu`、
`com.cvte.tv.api.impl`、`com.cvte.tv.globalui`，它们是系统常驻核心。

## 常见问题

| 现象 | 原因与处理 |
| --- | --- |
| VPN 开关提示失败 | 桥接应用未安装，或补丁版 Clash 不是本分支版本。用 `adb shell dumpsys package com.gathin.tvhome.vpnbridge` 确认已安装 |
| 首次开 VPN 弹授权框 | 正常，只需在 Clash 界面点一次「确定」 |
| 桌面没有 VPN 行 | 主题配置里 `vpn_app` 未指向 Clash，或 Clash 未安装 |
| 打开 Clash 闪退 | 补丁版与原版签名不同，不能覆盖安装；必须先卸载原版再装补丁版 |
| 升级 Clash 后开关失效 | 需按 [integrations/clash-vpn](../integrations/clash-vpn/README.md) 重新打补丁并重装 |

## 回退

```text
adb shell cmd package set-home-activity com.dangbei.leard.leradlauncher/com.dangbei.launcher.home.LauncherActivity
adb uninstall com.gathin.tvhome
adb uninstall com.gathin.tvhome.vpnbridge
adb uninstall com.github.kr328.clash
```

被停用的应用逐个 `pm enable` 恢复。

## 已知限制

- 无 root：无法扩大虚拟内存或调整内存回收策略。
- 厂商属性会让原厂桌面在重启后先启动，再被新桌面拉回。
- 实体遥控器的部分行为（方向键单步、三连 Home）仍需在真机上逐项验收，见设备档案的 `capabilities`。
- 补丁版 Clash 由自签名密钥签名，应用内无法校验官方来源；请自行确认下载来源可信。

## 声明

- 补丁版 Clash for Android **不是官方版本**，原作者为 Kr328，上游仓库已下线；本分支只修改清单中的两个属性，未改动业务代码，其许可以上游为准。
- 本项目与电视厂商、Google、Clash、SmartTube 等没有任何官方隶属关系。
- 仓库与整合包都不包含任何订阅、节点、账号或个人设备信息。
