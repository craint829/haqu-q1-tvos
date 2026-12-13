# 桌面如何在后台开关 Clash，不显示 Clash 界面

网络面板的 VPN 开关直接启停 Clash 的隧道服务，全程不打开 Clash 页面，也不使用无障碍点击。
这需要两个一起安装的 APK：补丁版 Clash 与 VPN 桥接应用。

## 为什么不能直接启动服务

Clash for Android 2.5.9 的隧道运行在 `com.github.kr328.clash.service.TunService` 中，
反编译 `dex` 得到的真实后台开关与它的快捷设置磁贴是同一套调用：

| 方向 | 实际调用 |
| --- | --- |
| 开启 | `startForegroundService(TunService)`，不需要任何 extras |
| 关闭 | 广播 `com.github.kr328.clash.intent.action.CLASH_REQUEST_STOP` |

两条路都被权限挡住：

1. `TunService` 声明 `android:exported="false"`，外部应用无法启动；
2. 它带 `android:permission="android.permission.BIND_VPN_SERVICE"`，该权限保护级别是 `signature`，
   `pm grant` 也无法授予。

而且**不能把权限改掉**：Clash 运行时会自校验，缺少 `BIND_VPN_SERVICE` 就拒绝建隧道，
日志为 `does not require android.permission.BIND_VPN_SERVICE`。
只把 `exported` 改成 `true` 之后，外部启动仍会报 `Requires permission ... BIND_VPN_SERVICE`。

所以只能让调用方与 Clash 处于同一 UID：`android:sharedUserId` 相同 + 签名相同。
签名级权限对同 UID 应用自动放行。

## 两个 APK 的分工

| APK | 包名 | 作用 |
| --- | --- | --- |
| 补丁版 Clash | `com.github.kr328.clash` | `TunService` 改为 `exported=true`，清单加入 `android:sharedUserId="com.gathin.tvhome.shared"` |
| VPN 桥接应用 | `com.gathin.tvhome.vpnbridge` | 声明相同 `sharedUserId`，导出一个 `ToggleReceiver`，执行上面的开启/关闭调用 |

两者都用 `tvbridge.jks` 签名。桌面自身保持原有签名与全部设置，不参与共享 UID。

桌面侧代码在 `launcher/app/src/main/java/com/gathin/tvhome/VpnProfileControl.java`：
向桥接应用发显式广播（带 `FLAG_INCLUDE_STOPPED_PACKAGES`，因为桥接应用从未被手动打开过），
然后每 300 ms 读一次网络状态，最多约 12 秒。

## 状态判定不看文案

是否切换成功由 `ConnectivityManager` 的 `TRANSPORT_VPN` 判定，
不使用任何界面文字，因此与 Clash 的语言无关。顶栏胶囊的 VPN 徽标同样只在隧道存在时显示。

## 清单补丁的一个坑

该设备（哈趣 Q1 / HQQ1，Android 9）只认 `<manifest>` 元素的**第一个属性**为 `sharedUserId`。
把它追加在属性末尾、或只把属性名按资源 ID 顺序插入字符串池而属性仍排在末尾，系统都会忽略它，
分配独立 UID —— 尽管 `aapt2 dump xmltree` 能正确读回该属性。
补丁脚本把新属性放在 `<manifest>` 首位，这也是 aapt2 自己的写法。

## 重新打包

Clash 升级后需要重新打补丁并重装（会清空 Clash 的配置，需要重新导入订阅）：

```text
ANDROID_SDK_ROOT=/path/to/sdk integrations/clash-vpn/rebuild.sh ~/Downloads/clash-for-android.apk
```

脚本依次执行：

1. `patch_manifest.py`：原位把 `TunService` 的 `exported` 改为 true，保留 `BIND_VPN_SERVICE`；
2. `add_shared_uid.py`：重建二进制清单，加入 `sharedUserId`；
3. `zipalign` + `apksigner` 用 `dist/tvbridge.jks` 签名（密钥不在仓库里，首次运行自动生成）；
4. `javac` + `d8` + `aapt2` 构建桥接应用，签名后输出到 `dist/`。

产物在 `integrations/clash-vpn/dist/`：

| 文件 | 说明 |
| --- | --- |
| `clash-tvbridge.apk` | 补丁版 Clash |
| `vpnbridge.apk` | 桥接应用 |
| `tvbridge.jks` | 签名密钥，本地保管，不要提交 |

安装顺序：先卸载原版 Clash，再装补丁版，最后 `adb install -r vpnbridge.apk`。

验证：

```text
adb shell dumpsys package com.github.kr328.clash   | grep -E 'userId|sharedUser'
adb shell dumpsys package com.gathin.tvhome.vpnbridge | grep -E 'userId|sharedUser'
```

两者的 `userId` 与 `SharedUserSetting` 必须一致。

## 一次性前置步骤

补丁版重装后需要各做一次：

1. 重新导入订阅配置并激活；
2. 在 Clash 界面点一次系统 VPN 授权对话框的"确定"。这一步必须手动完成，
   之后桌面开关就不再需要任何授权弹窗。

## 风险说明

补丁版 Clash 由本机自签名密钥重新签名，**不是官方签名**，应用内无法再校验官方来源。
补丁不改动任何业务代码，只改清单中的两个属性，但请自行确认下载来源的 APK 可信。
