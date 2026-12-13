# Clash 后台开关（补丁 + 桥接）

桌面网络面板的 VPN 开关需要在**不显示 Clash 界面**的前提下启停隧道。这需要两个一起安装的 APK：

| APK | 作用 |
| --- | --- |
| 补丁版 Clash | `TunService` 导出，并声明 `android:sharedUserId` |
| `vpnbridge.apk` | 与 Clash 同 UID、同签名，导出 `ToggleReceiver` 执行真正的启停 |

原理、权限阻塞点与清单补丁的坑见 [docs/VPN-BACKGROUND.md](../../docs/VPN-BACKGROUND.md)。

## 目录

| 路径 | 说明 |
| --- | --- |
| `patch_manifest.py` | 原位把 `TunService` 的 `android:exported` 改为 true，保留 `BIND_VPN_SERVICE` |
| `add_shared_uid.py` | 重建二进制清单，加入 `android:sharedUserId`（新属性必须是 `<manifest>` 首个属性） |
| `bridge/` | 桥接应用源码（一个 `BroadcastReceiver`） |
| `rebuild.sh` | 一条命令重打补丁并重建桥接 |

## 重新打包

Clash 升级后需要重新打补丁并重装（会清空 Clash 配置，需要重新导入订阅）：

```text
ANDROID_SDK_ROOT=/path/to/sdk ./rebuild.sh ~/Downloads/clash-for-android.apk
```

脚本首次运行会在 `dist/tvbridge.jks` 生成签名密钥。**密钥不在仓库里**，请自行保管：
丢失后无法为已安装的补丁版 Clash 覆盖升级，只能卸载重装。

安装顺序：卸载原版 Clash → 安装 `dist/clash-tvbridge.apk` → `adb install -r dist/vpnbridge.apk`。

## 验证

```text
adb shell dumpsys package com.github.kr328.clash        | grep -E 'userId|sharedUser'
adb shell dumpsys package com.gathin.tvhome.vpnbridge   | grep -E 'userId|sharedUser'
```

两者的 `userId` 与 `SharedUserSetting` 必须一致。

## 上游与声明

- Clash for Android 由 **Kr328** 开发，上游仓库已下线；本目录只包含**清单补丁脚本与桥接应用源码**，
  不包含 Clash 本体，也不包含任何订阅或节点信息。
- 发布包中的补丁版 Clash 属于**非官方修改版**，仅改清单中的两个属性，未改动业务代码。
