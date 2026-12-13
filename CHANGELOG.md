# 更新记录

本文件只记录本分支（哈趣 Q1 版）的改动；上游 CleanYourTV 的更新记录见其上游仓库。

## 3.0-living.1-haqu.1 · 首个发布 · 2026-12-13

把桌面适配到哈趣 Q1（HQQ1，Android 9，1920×1080，无 root），并新增网络面板与后台 VPN 开关。

- 玻璃质感网络面板：Wi‑Fi 入口 + VPN 开关，半透明毛玻璃，透出后面的壁纸。
- VPN 后台静默启停：面板开关直接启停 Clash 隧道服务，全程不显示 Clash 界面，不使用无障碍。
  实现为补丁版 Clash（`TunService` 导出 + `android:sharedUserId`）加同 UID 桥接应用，
  原理见 docs/VPN-BACKGROUND.md，脚本与桥接源码在 integrations/clash-vpn/。
- 顶栏胶囊：VPN 隧道存在时才显示 VPN 徽标，关闭时只显示 Wi‑Fi 名称。
- 状态判定改用 `ConnectivityManager` 的 `TRANSPORT_VPN`，与 Clash 界面语言无关。
- 新增哈趣 Q1 设备档案（docs/device-profiles/haqu-q1.json）与主题配置（themes/haqu-q1-inputs/）。
- 新增安装与使用说明 docs/HAQU-Q1.md；Release 附一键整合包（桌面 + 补丁版 Clash + 桥接 + 安装脚本）。
- README 增加实机截图与后台开关调用链示意图。

未验证：实体遥控器的方向键单步与三连 Home、长期稳定性、完整回退流程；详见设备档案的 capabilities。
