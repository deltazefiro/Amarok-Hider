# API

Amarok 提供隐藏控制 API。您可以采用意图广播 (Intent Broadcast) 来触发隐藏。

:::tip Intent API <Badge text="Since v0.8.7a2" />

- Package: [已安装的 Amarok 包名](#shell-adb)
- Class: `deltazero.amarok.receivers.ActionReceiver`
- Action:
    - `deltazero.amarok.HIDE` (hide)
    - `deltazero.amarok.UNHIDE` (unhide)
    - `deltazero.amarok.TOGGLE`（切换隐藏状态）
:::

:::warning
Amarok API 无法通过隐式意图（Implicit Intent）触发。请使用显式意图 (Explicit Intent) 广播，即您必须指定 Amarok 为此广播的接受者。详见 [Android 开发者文档](https://developer.android.com/guide/components/intents-filters#ExampleExplicit)。
:::

您可以使用 ADB 或如 MacroDroid 之类的自动化工具广播意图以触发隐藏。下面是一些示例。

## 访问设置

打开**设置 → 自动化 → Intent API**。该功能默认开启。关闭后，Amarok 会忽略外部广播，不影响自身的小部件或通知操作。

未开启**要求 API 密钥**时，任何应用都能发送请求。开启后，Amarok 会生成密钥。点击**复制密钥**，在信任的自动化应用中添加名为 `api_key` 的字符串参数，值为该密钥。使用 ADB 时，在下方示例末尾加上 `--es api_key 你的密钥`。从 Amarok 内复制的命令已包含密钥，请勿泄露。

**重置密钥**后，旧密钥立即失效，请更新自动化任务。关闭 Intent API 会保留密钥，关闭密钥验证则会删除密钥。

广播作用于所有受管理的项目。操作进行中，Amarok 会忽略新请求。切换时，只要有项目可见就会全部隐藏，否则会全部取消隐藏。若 Amarok 已锁定，取消隐藏前仍需解锁。外部请求只能触发单独允许外部广播的 Shell 命令。

## Shell (ADB)

运行 `adb shell pm list packages deltazero.amarok`，取已安装的 Amarok 包名，去掉 `package:` 前缀。正式版的包名为 `deltazero.amarok`、`deltazero.amarok.foss`（FOSS 版）或 `deltazero.amarok.app`（Play 商店版）。Alpha 版会在 `amarok` 后加上 `.alpha`，例如 `deltazero.amarok.alpha.foss`。

```bash
# 改为当前安装的包名
APP_ID=deltazero.amarok.foss
# 隐藏内容
adb shell am broadcast -a deltazero.amarok.HIDE -n ${APP_ID}/deltazero.amarok.receivers.ActionReceiver
# 取消隐藏
adb shell am broadcast -a deltazero.amarok.UNHIDE -n ${APP_ID}/deltazero.amarok.receivers.ActionReceiver
```

取消隐藏时可能需要解锁 Amarok。

## MacroDroid

选择发送意图（Send Intent），目标类型选广播接收器（Broadcast Receiver）。包名填写已安装的 Amarok 包名，类名填写 `deltazero.amarok.receivers.ActionReceiver`，操作填写上方列出的 `HIDE`、`UNHIDE` 或 `TOGGLE` 的完整操作名。

## Tasker

```json
{"target":"Broadcast Receiver","action":"deltazero.amarok.HIDE","package":"<APP_ID>","class":"deltazero.amarok.receivers.ActionReceiver"}
```
其中请把 `<APP_ID>` 替换为 Amarok 的包名。

请参考 [joaoapps.com](https://joaoapps.com/autoshare/intentbuilder/) 进行使用。

## Java

您可以在您的应用程序中使用以下 Java 代码来触发隐藏。

```java
Intent intent = new Intent("deltazero.amarok.HIDE");
intent.setClassName(amarokApplicationID, "deltazero.amarok.receivers.ActionReceiver");
sendBroadcast(intent);
```

其中 `amarokApplicationID` 是 Amarok 的包名。
