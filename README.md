# 码环 CodeRing

把手机上的**取件码 / 取餐码 / 演出票码**同步到**小米手环 10 NFC**（也兼容小米手环 9），抬腕就能看；点开某一条还能看到大字码和**二维码**，店员扫码时伸出手腕就行。

一套东西 = **1 个 Android APK + 1 个 Vela 快应用 RPK**。

```
手机收到取件/取餐/票务短信、菜鸟丰巢美团大麦通知
        │  NotificationListener + SMS Receiver
        ▼
   本地解析出码（纯本机，不联网）
        │  小米穿戴互传 SDK（xms-wearable 1.4）
        ▼
   小米运动健康（系统后台服务，真正在跑蓝牙）
        │  interconnect 通道
        ▼
   手环上的同名快应用：分类胶囊 → 列表 → 详情（码 + 二维码）
```

---

## 为什么是「APK + RPK」而不是两个 APK

小米手环 10 跑的是 **Vela 系统**，不是 Android。它只能装 `.rpk` 格式的「快应用」，装不了 APK。所以：

| 端 | 形态 | 作用 |
| --- | --- | --- |
| 手机端 | Android APK（Kotlin + Compose） | 抓码、存码、推码、管状态 |
| 手环端 | Vela 快应用 RPK（UX + JS） | 分类浏览、显示码与二维码、回传「已取」 |

两者**必须同包名（`com.codering.pickup`）+ 同签名证书**，否则官方通道认不出对方，消息发不过去。这是本项目的第一个坑，也是所有第三方手环应用的共同前提。

## 功能

**手机端**

- 自动抓码：监听通知 + 读短信，命中关键词后取附近的码；不猜、不乱取。
- 分类管理：快递 / 取餐 / 演出 / 其他，列表按分类色条区分，可筛选、可标记已取、可删。
- 手动兜底：右下角「+」直接输入码、选分类、填来源。
- 本地存储：SharedPreferences 存 JSON，最多 30 条，卸载即清空，不联网。

**手环端**

- 顶部胶囊分类：全部 / 快递 / 取餐 / 演出 / 其他，左右切换。
- 点一条进详情：大字码 + 二维码（Vela 内置 `<qrcode>` 现场生成）+ 来源 + 「标记已取」。
- 内容整体下移，避开屏幕左上/右上被圆角切掉的位置。
- 新码到达会短震一下提示。

## 界面

手环端（设计宽度 212，手环 10 为 212×520）：顶部胶囊分类，点一条进详情。

```
┌────────────────────────┐  ← 顶部 30px 留白，避开屏幕圆角
│ 码环              共 3 条│
│ (全部3)(快递1)(取餐1)   │  ← 胶囊标签，选中高亮蓝底
│ (演出1)(其他)           │
│ ┌────────────────────┐ │
│ │ 8-2-3021      快递 │ │
│ │ 菜鸟驿站 · 18:24    │ │
│ └────────────────────┘ │
│ ┌────────────────────┐ │
│ │ A16           取餐 │ │
│ │ 美团 · 12:05        │ │
│ └────────────────────┘ │
│ ┌────────────────────┐ │
│ │ 338291        演出 │ │
│ │ 大麦 · 昨天         │ │
│ └────────────────────┘ │
└────────────────────────┘
```

点开某条后的详情页：大字码 + 内置 `<qrcode>` 现场生成的二维码。

```
┌────────────────────────┐
│ ‹ 返回                 │
│      门票 / 演出        │
│        338291          │
│    ┌──────────────┐    │
│    │ ▓▓▒░▓▒▓░▒▓░  │    │  ← 白底圆角，保证扫码对比度
│    │ ▒▓░▓▒▓░▓▒░▓  │    │
│    └──────────────┘    │
│    大麦 · 12-01 20:11   │
│      ( 标记已取 )       │
└────────────────────────┘
```

手机端：蓝色渐变头部（连接状态 + 待取条数）、权限红绿点、常用操作卡、分类筛选、白色圆角卡片列表（左侧分类色条：快递蓝 / 取餐橙 / 演出紫 / 其他灰），右下角悬浮「+」手动添加。

## 快速开始

```
git clone https://github.com/Wmx2013/CodeRing.git
cd CodeRing
```

**一次性准备（必须做，否则两端对不上）**

```bash
bash scripts/gen-signing.sh
```

它会生成一套自签名证书，同时写进 `app/signing/`（Android keystore + 密码配置）和 `band-app/sign/{debug,release}/`（快应用用的私钥与证书）。**不要提交这些文件**，`.gitignore` 已经拦住了。

**构建手机端**

```bash
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/android-sdk     # 需要 platforms;android-37 与 build-tools;37.0.0
./gradlew :app:assembleRelease
# 产物：app/build/outputs/apk/release/app-release.apk
```

> 二进制文件不便走纯文本提交，仓库里没有 `gradle/wrapper/gradle-wrapper.jar`。用 Android Studio 打开工程会自动补齐；或者本机装好 Gradle 后执行一次 `gradle wrapper --gradle-version 9.8.1 --distribution-type bin`。

**构建手环端**

```bash
cd band-app
npm install
node node_modules/aiot-toolkit/lib/bin.js release
# 产物：band-app/dist/com.codering.pickup.release.1.1.0.rpk
```

**装到手环**：小米运动健康 → 我的 → 关于 → Debug → 第三方应用 → Install third app → 选 RPK；或者用 [AstroBox](https://astrobox.online)。详见 [docs/INSTALL.md](docs/INSTALL.md)。

## 仓库结构

```
CodeRing/
├── app/                         手机端（Android + Kotlin + Compose）
│   ├── src/main/java/com/codering/pickup/
│   │   ├── MainActivity.kt          界面：渐变头部 / 分类筛选 / 卡片列表 / 手动添加
│   │   ├── capture/CodeParser.kt    从文本里抠码（纯 Kotlin，可单测）
│   │   ├── capture/CodeNotificationListener.kt  通知监听
│   │   ├── capture/SmsReceiver.kt   短信兜底
│   │   ├── data/CodeStore.kt        本地存储（SharedPreferences + 自研 JSON）
│   │   ├── protocol/CodeProtocol.kt 手机↔手环协议
│   │   ├── protocol/Json.kt         零依赖 JSON 读写
│   │   ├── sync/SyncCore.kt         同步大脑：节点 → 权限 → 全量推送
│   │   └── transport/WearTransport.kt  官方 SDK 薄封装
│   ├── src/test/java/.../CodeParserTest.kt   解析规则单测
│   └── libs/                    放官方 SDK（见下方「依赖」）
├── band-app/                    手环端（Vela 快应用）
│   ├── src/app.ux               全局：interconnect 连接、收消息、回传
│   ├── src/pages/index/index.ux 单页：分类胶囊 + 列表 + 详情（qrcode）
│   └── src/manifest.json        包名 / 版本 / minAPILevel / designWidth 212
├── scripts/gen-signing.sh       一键生成双端通用签名
├── docs/ARCHITECTURE.md         架构、协议、解析算法详解
└── docs/INSTALL.md              安装、权限、排错
```

## 依赖（重要）

手机端通信依赖小米官方的 `xms-wearable-lib_1.4_release.aar`。**它没有随仓库分发**（官方示例包未声明开源许可，不适合再分发）。自行下载：

```bash
curl -O https://cdn.cnbj3-fusion.fds.api.mi-img.com/quickapp-vela/interconnect_dev_test_demo.zip
# 校验 MD5 应为 b0182aea9c900ec791cec350e8302e56
unzip interconnect_dev_test_demo.zip
cp interconnect_dev_test_demo/libs/xms-wearable-lib_1.4_release.aar app/libs/
# AAR 的 SHA-256 应为 9c40fd1c5409bb948523d503af71e2978ae522c35636afe7d64f474c0f6bc195
```

其余依赖：Kotlin + Compose BOM、AndroidX Activity/Lifecycle；手环端只有 `aiot-toolkit 2.0.5`（打包工具，不是运行时依赖）。

## 能识别什么

| 类别 | 覆盖 |
| --- | --- |
| 快递 | 菜鸟驿站（`8-2-3021` 这类带横杠的）、丰巢/快递柜数字码，京东、顺丰、中通、圆通、韵达、申通、极兔、邮政 |
| 取餐 | 美团、饿了么、麦当劳、肯德基、瑞幸、星巴克、喜茶、奈雪、蜜雪、霸王茶姬、华莱士、汉堡王、德克士、海底捞、老乡鸡、塔斯汀、库迪、古茗、茶百道；支持 `A16` 这种字母+数字 |
| 演出/门票 | 大麦、猫眼、秀动、纷玩岛、影城，以及「演唱会 / 音乐节 / 话剧 / 漫展 / 取票码 / 入场码 / 电子票」等关键词 |

规则不是正则一把梭：先找关键词，再在关键词后 **32 个字符**窗口里挑候选码；带横杠的优先；手机号（11 位、1 开头）和超长订单号会被排除；识别不到就返回空，**绝不猜**。

## 已知限制

- 二维码是**按码文本本地生成**的，扫出来就是那串码。需要官方动态码（几十秒一变）的演出票抓不到 — 那种只能走官方 App。
- `<qrcode>` 需要 Vela API 2（`manifest.json` 的 `minAPILevel: 2`）。小米手环 10 支持；个别版本若不渲染，详情页会只剩文字，可回退成条形码。
- 手环每类最多列 4 条（一屏高度所限），更多切分类或回手机看；手机端最多存 30 条，推给手环时取未取的最近 20 条。
- 手机端必须靠「小米运动健康」后台活着，这是官方通道，不是自制蓝牙协议；系统清理/省电策略会掐断推送，需要给两个 App 都开自启动与「无限制」。
- 版式按 212px 设计宽（手环 10 为 212×520）；手环 9 是 192×490，会等比缩小，不一定完美。

## 常见问题

**手环收不到码** — 先看手机端头部状态：显示「未找到手环」说明小米运动健康没连上；显示「等待手环授权」就点「手环授权」按钮，手环上点允许；显示「已发送，等待手环回执」但手环没变化，检查两端包名与签名是否一致。

**装不上 RPK** — 检查是否用了同一个包名的旧包（版本号更高才能覆盖），以及是否被系统「第三方应用」入口拒签。

**详情页二维码空白** — 见上方限制第二条，先确认手环系统版本是否支持 API 2。

更多排查见 [docs/INSTALL.md](docs/INSTALL.md)。

## 许可与致谢

本项目以 **MIT** 许可发布，见 [LICENSE](LICENSE)。

- 通道架构（手机 APK + Vela 快应用 + 官方 interconnect）参考了 [laizhixingxingdeli/MiNavigateRing](https://github.com/laizhixingxingdeli/MiNavigateRing)（MIT），它把高德导航推到手环 9 NFC；本项目的抓码、存储、协议、两端 UI 是重写的。
- 手环端「码上环」的形态也参考过 [mastermaiolo/QRWallet](https://github.com/mastermaiolo/QRWallet)（Band 9/10 显示二维码，但用的是预置静态 PNG）；本项目改用 Vela 内置 `<qrcode>` 动态生成。
- `xms-wearable-lib_1.4_release.aar` 版权归小米，来自官方 interconnect demo，未随仓库分发。

与小米、菜鸟、美团、大麦等公司均无关联。给手环装第三方快应用属于非官方玩法，可能影响保修，风险自担。
