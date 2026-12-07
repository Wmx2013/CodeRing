# 参与开发

欢迎改代码、提 issue。这个项目的边界很小，但有几条硬约束绕不过去，先读一遍能省很多时间。

## 开发环境

| 项 | 版本 |
| --- | --- |
| JDK | 17 |
| Gradle | 9.8.1（不要用 wrapper，仓库没带 jar） |
| Android SDK | compileSdk 37（需 `android-37.0` 软链成 `android-37`）、build-tools 37.0.0 |
| Node | 18+（打包 RPK 用 aiot-toolkit） |

手环端官方 SDK 不在仓库里（二进制太大）。按 README「依赖」一节从官方 CDN 下载 `interconnect_dev_test_demo.zip`，按里面的 SHA-256 校验后把 `.aar` 放进 `app/libs/`。

## 跑起来

```bash
bash scripts/gen-signing.sh                  # 两端共用一套签名，必须跑
./gradlew :app:testDebugUnitTest             # 解析器单测
./gradlew :app:assembleRelease
cd band-app && npm install && node node_modules/aiot-toolkit/lib/bin.js release
```

## 硬约束（改了会直接断）

1. 包名 `com.codering.pickup` 在 `app/build.gradle.kts` 的 `applicationId` 与 `band-app/src/manifest.json` 的 `package` 必须一致。
2. 两端签名证书必须同源，否则小米运动健康静默拒发。
3. 手环页面不要自己注册 `onmessage`，统一走 `app.ux` 的单例。
4. 手环端 `designWidth` 固定 212，页面 `padding-top` 至少 30px，否则被屏幕圆角切掉。

## 改分类的正确姿势

新增一个分类要同时改三处，漏一处就会出现「手机分类里有、手环标签里没有」：

- `CodeParser.kt`：`SOURCES` 表 + `kind` 判断
- `MainActivity.kt`：`CATEGORIES` + `CodeCard` 的 accent 配色
- `band-app/src/pages/index/index.ux`：`TABS` + `tagOf()`

## 提 issue

抓不到码的反馈请带上那条通知/短信的完整文字（手机号、姓名打码），比描述「识别不了」有用一百倍。

## 不要提交

`app/signing/`、`band-app/sign/`、`local.properties`、`*.aar`、`*.jks`、`*.pem`。`.gitignore` 已拦住，别用 `-f` 硬推。
