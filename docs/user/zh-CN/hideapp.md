# 隐藏应用

打开**设置 → 应用隐藏方式**。配置其中一种方式后，再[选择要隐藏的应用](#选择应用)。

## 我应该选择哪种模式？

| 方式 | 适用情况 | 设备重启后 |
| --- | --- | --- |
| [Root](#root模式) | 设备已 Root。 | 无需重新激活。 |
| [Dhizuku](#dhizuku模式) | 设备未 Root，可以配置设备所有者。 | 仍然有效。 |
| [Shizuku](#shizuku模式) | 设备未 Root，希望配置简单。 | 需要重新启动 Shizuku。 |

## Root模式

Amarok 通过 `su` 命令隐藏应用，需要设备已 Root。

1. 在 Amarok 的「应用隐藏方式」中选择 **Root**。
2. 在 Root 管理器（如 [Magisk](https://github.com/topjohnwu/Magisk)）中授予 Amarok Root 权限。

## Dhizuku模式

[Dhizuku](https://github.com/iamr0s/Dhizuku) 可以向其他应用共享设备所有者权限，无需 Root，重启后仍然有效。

1. 安装 [Dhizuku](https://github.com/iamr0s/Dhizuku/releases)。
2. 参考 [Dhizuku 激活教程](https://github.com/iamr0s/Dhizuku/discussions/19) 完成激活。你可能需要一台已安装 [ADB](https://www.xda-developers.com/install-adb-windows-macos-linux/) 的电脑，并需要退出设备上的所有账号。
3. 在 Amarok 的「应用隐藏方式」中选择 **Dhizuku**。
4. 根据提示允许 Amarok 使用 Dhizuku。

## Shizuku模式

[Shizuku](https://shizuku.rikka.app/) 可以向其他应用共享 ADB 权限。每次重启设备后都需要重新激活。

1. 安装 [Shizuku](https://shizuku.rikka.app/download/)。
2. 参考 [Shizuku 设置指南](https://shizuku.rikka.app/guide/setup/) 激活 Shizuku。
3. 在 Amarok 的「应用隐藏方式」中选择 **Shizuku**。
4. 根据提示允许 Amarok 使用 Shizuku。

## 选择应用

:::warning
隐藏系统应用可能导致设备无法启动。隐藏 Root 管理器可能导致你失去 Root 权限。
:::

1. 打开「应用」页，点按铅笔图标。
2. 选择要管理的应用，返回「应用」页。
3. 点按**隐藏**，查看桌面上的图标是否消失。点按**取消隐藏**即可恢复。

如果应用没有恢复，请先查看[恢复步骤](faq.md#恢复隐藏应用)，不要急着重装 Amarok。

## 常见错误

### Root 模式

如果 Amarok 无法获取 Root 权限，请在 Root 管理器中检查授权设置。

### Shizuku 模式

- **无法连接**：确认 Shizuku 或 Sui 正在运行。设备重启后，请重新启动 Shizuku。
- **版本过低**：请将 Shizuku 更新至版本 11 或更高版本。
- **权限请求被拒绝**：请允许 Amarok 使用 Shizuku。
- **无法访问 IPackageManager**：请在 [GitHub 上反馈问题](https://github.com/deltazefiro/Amarok-Hider/issues)，注明设备型号和 Android 版本。

### Dhizuku 模式

- **无法连接**：确认已安装并激活 Dhizuku，且版本不低于 5。
- **权限请求被拒绝**：请允许 Amarok 使用 Dhizuku。
- **无法授予软件包访问权限（DELEGATION_PACKAGE_ACCESS）**：请尝试重新激活 Dhizuku。
- **Amarok 启动时崩溃**：如果使用的是 v0.10.0-beta1 之前的版本，请[更新 Amarok](download.md)。
