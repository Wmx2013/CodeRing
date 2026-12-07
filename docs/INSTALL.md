# 安装、权限与排错

## 0. 前置条件

- 手机：Android 8.0（API 26）以上，装有**小米运动健康**（`com.mi.health`），且已成功连接手环。
- 手环：小米手环 10 NFC（Vela，212×520）。小米手环 9 理论上可装，版式会等比缩小。
- 两端必须用**同一套签名**构建出的 APK 与 RPK，混用别的包名的产物一定不通。

## 1. 手机端

1. 安装 `app-release.apk`（允许「安装未知来源应用」）。
2. 打开「码环」，按下面顺序授权：
   - **通知权限**：跳系统「通知使用权」设置，找到「码环」打开。这是抓取件码的主通道（菜鸟、丰巢、美团、大麦等都是发通知）。
   - **允许读短信**：授权 `RECEIVE_SMS`，驿站/快递柜短信也能抓。不给也能用，只是少一路来源。
   - **通知权限弹窗**：允许应用发通知（用于状态提示，可不给）。
3. 省电设置（小米 / HyperOS 必做）：对「码环」和「小米运动健康」都开启 **允许自启动**、省电策略设为 **无限制**。否则息屏一段时间后进程被冻结，手环收不到更新。

> 手机端所有数据都在本机 SharedPreferences 里，不联网、不上传；卸载即清空。

## 2. 手环端

### 方式 A：小米运动健康（系统入口）

我的 → 关于 → **Debug** → 第三方应用 → 输入任意包名字符 → **Install third app** → 选择本地 `.rpk`。

（不同系统版本菜单位置略有差异，有的在「设备 → 应用/小程序」里。）

### 方式 B：AstroBox（推荐，更好用）

1. 手机装 [AstroBox](https://astrobox.online)，登录小米账号并同步设备，连接手环（手环上点允许配对）。
2. 「资源 → 队列 → 加号 → 快应用」选 `com.codering.pickup.release.x.y.z.rpk` 安装。
3. 装完在手环应用列表能看到「码环」。

升级：新包 `versionCode` 更大即可覆盖安装，不需要先卸载。

> 给手环装第三方快应用属于非官方玩法，可能影响保修或系统稳定性，风险自担。

## 3. 首次跑通

1. 手机打开「码环」，头部状态应为「已连接：小米手环…」。若显示「未找到手环」，先回小米运动健康确认连接正常，再点「立即同步」。
2. 第一次推送会触发权限申请：手环屏幕弹授权，点允许。也可以主动点手机端「手环授权」按钮。
3. 点「打开手环」，手环上拉起「码环」页面；随后收到新码时手环会自动刷新并短震。

## 4. 排错表

| 现象 | 可能原因 | 处理 |
| --- | --- | --- |
| 手机端显示「未找到已连接的手环」 | 小米运动健康没连上，或手环休眠 | 打开小米运动健康确认连接；手环点亮后再点「立即同步」 |
| 显示「等待手环授权」 | 权限未授予 | 点「手环授权」，手环上点允许；若手环无弹窗，先在小米运动健康里重连一次 |
| 手机显示「已发送，等待手环回执」但手环不变 | ① 两端包名/签名不一致 ② 手环页面没在前台 ③ 手环端崩溃 | 核对签名指纹是否一致；重新构建两端；看手环能否正常打开应用 |
| 手环应用打开就闪退 | 快应用与系统 API 不匹配 | 检查 `manifest.json` 的 `minAPILevel`（本项目为 2）；确认 `designWidth: 212` |
| 详情页二维码是空白 | 系统不支持 `<qrcode>`（API 2） | 大字码仍可用；把 `index.ux` 里的 `<qrcode>` 换成 `<barcode>` 或直接删掉该节点 |
| 抓不到码 | 未授权通知读取 / 短信；或通知文案里没有关键词 | 检查红绿点是否为绿；用「+」手动添加兜底；把原始通知文案反馈到 issue |
| 抓到的是手机号或订单号 | 规则边界情况 | 提 issue 附文案（脱敏），补 `plausible()` 规则 |
| 息屏久了不同步 | 后台被系统冻结 | 两个 App 都设「无限制」+ 允许自启动；关闭「省电模式」 |
| 装 RPK 报签名错误 | 与已装旧包签名不同 | 先卸载旧包再装；或始终用同一套 `scripts/gen-signing.sh` 产出的证书 |

## 5. 从源码自建时的检查清单

```bash
# 1) 签名（两端共用，必须）
bash scripts/gen-signing.sh
openssl x509 -in app/signing/certificate.pem -outform der | sha256sum

# 2) 官方 SDK 放进 app/libs/（见 README「依赖」）
ls app/libs/xms-wearable-lib_1.4_release.aar

# 3) 手机端
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:testDebugUnitTest :app:assembleRelease

# 4) 手环端
cd band-app && npm install && node node_modules/aiot-toolkit/lib/bin.js release
unzip -l dist/*.rpk | head
```

两个签名指纹必须相同：APK 用 `apksigner verify --print-certs` 查，RPK 用 `openssl x509 -in band-app/sign/release/certificate.pem -outform der | sha256sum` 查——只要它们是同一份 `certificate.pem` 导出的，就必然一致。
