# 验证记录

本分支的验证范围。实机部分都在哈趣 Q1（HQQ1 / PPR2.180905.006.A1 dev-keys，Android 9，无 root）上完成；
未列出的项目不代表已通过，逐项状态以 [设备档案](docs/device-profiles/haqu-q1.json) 的 `capabilities` 为准。

## 实机验证

| 项目 | 结果 |
| --- | --- |
| 桌面启动与渲染 | 通过：顶栏胶囊、图标行、壁纸正常 |
| 玻璃网络面板 | 通过：半透明毛玻璃，VPN 开启与关闭两种状态均正确 |
| VPN 后台静默开关 | 通过：关闭后隧道 1 秒内消失，开启后 1 秒内建立；连续 14 次焦点采样全部停在桌面，Clash 界面未出现 |
| 顶栏 VPN 徽标 | 通过：仅在隧道存在时显示，关闭时胶囊只显示 Wi‑Fi 名称 |
| 应用库、简洁桌面设置 | 通过 |
| Release 构建产物 | 通过：R8 裁剪后的正式包用独立包名侧装实测，桌面、面板与开关均正常，测完已卸载 |
| 原厂桌面回拉 | 保留原厂桌面时实测通过 |

## 自动检查

| 检查 | 命令 | 结果 |
| --- | --- | --- |
| 公开文件清单 | `python scripts/check_public.py` | 374 个文件、11 个登记二进制，通过 |
| 安装／恢复工具 | `python -m unittest discover -s custom-tools -p 'test_*.py'` | 29 项通过 |
| Companion | `python -m unittest discover -s companion/tests` | 10 项通过 |
| 仓库测试 | `python -m unittest discover -s tests` | 7 项通过 |
| SmartTube 补丁 | `python scripts/check_smarttube_patch.py` | 中文 10 项、下载速率 15 项通过 |
| 桌面与 Companion 构建 | `sh launcher/gradlew -p launcher assembleRelease` 等 | 构建成功，签名有效，体积在预算内 |

GitHub Actions 的 `source` 与 `android` 两个 job 在每次推送后均跑通。

## 未验证

实体遥控器的方向键单步与三连 Home、待机唤醒、冷启动、完整回退流程、长期稳定性；
其他机型或固件一律从"未验证"开始。详见 [已知限制](docs/KNOWN-LIMITATIONS.md)。

## 可选模块

SmartTube 观看 YouTube 与个人网络配置迁移属于可选模块。相关补丁、转换工具及其检查脚本随仓库保留，
但**没有在哈趣 Q1 上复验**，需要时自行验证，见 [可选扩展](docs/OPTIONAL-MODULES.md)。
