# 架构与协议详解

这份文档解释「码环」为什么这么设计、消息怎么走、每个字段什么意思，以及想改的时候该动哪里。README 讲用法，这里讲实现。

## 1. 两端到底是什么关系

小米手环 10 的系统是 **Vela**（轻量 RTOS 上的 JS 运行时），第三方应用的形态是快应用 `.rpk`，由 `aiot-toolkit` 打包，本质上是一个 zip：`manifest.json` + 编译后的 `app.js` + 页面 JS + 资源，末尾追加签名块。

Vela 上有官方模块 `@system.interconnect`，手机端有配套的 `xms-wearable` SDK。二者之间**不是直连蓝牙**：消息由手机 App 交给「小米运动健康」，由它以系统身份通过已建立的 BLE 链路送到手环，再路由到同名包名的快应用。

这条链路有两个硬约束：

1. **包名必须一致**（本项目 `com.codering.pickup`）。手环侧靠包名找「谁来收这条消息」。
2. **签名证书必须一致**。小米运动健康在转发前校验「手机 App 的签名」与「目标快应用的签名」是否同源，不同源直接拒发，且通常没有任何回执——现象就是「手机显示发送成功，手环毫无反响」。

所以签名不是「打包时随便签一个」，而是两端共用一套。`scripts/gen-signing.sh` 就是为此存在：一次生成 keystore、导出的 PEM 证书、PKCS#8 私钥，再分发到 `app/signing/` 与 `band-app/sign/{debug,release}/`。

## 2. 数据流

```
┌─────────────── 手机端（Android） ───────────────┐
│                                                 │
│  通知栲 ──► CodeNotificationListener ─┐          │
│  短信   ──► SmsReceiver ──────────────┤          │
│                                       ▼          │
│                              CodeParser.parse()  │
│                                       │          │
│                                       ▼          │
│                       CodeStore.add()（本地 JSON）│
│                                       │          │
│                                       ▼          │
│                          SyncCore.push()         │
│                                       │          │
│                          WearTransport.send()    │
└───────────────────────────────────────┼──────────┘
                                        │ byte[] UTF-8 JSON
                                        ▼
                              小米运动健康（系统服务）
                                        │ interconnect
                                        ▼
┌─────────────── 手环端（Vela 快应用） ────────────┐
│  app.ux: conn.onmessage → ring.items             │
│  index.ux: 每 700ms 读 ring.items 渲染           │
│  点选 → openItem() → 详情页 <qrcode>              │
│  标记已取 → conn.send({k:"used"})                 │
└──────────────────────────────────────────────────┘
```

之所以手环页面用 700ms 轮询读 `app.ux` 里的 `ring` 对象，而不是让页面直接注册 `onmessage`：`onmessage` 只应注册一次（在 `app.ux` 的 `onCreate` 里），页面会反复 `onShow/onHide`，重复注册会叠加回调、甚至在被销毁后仍收到消息导致崩溃。用「全局单例收消息 → 页面轮询读快照」是 Vela 上最省心的写法。

## 3. 消息协议

UTF-8 JSON，一个字段 `k` 表类型。版本号 `v: 1`。

### 手机 → 手环

`state`：全量码表（唯一的下行消息）

```json
{
  "v": 1,
  "k": "state",
  "id": "s-1733123456789",
  "ts": 1733123456789,
  "n": 3,
  "items": [
    { "i": "pickup|菜鸟驿站|8-2-3021", "c": "8-2-3021", "s": "菜鸟驿站", "p": "pickup" }
  ]
}
```

| 字段 | 含义 |
| --- | --- |
| `id` | 消息 id，手环回 ack 时引用 |
| `ts` | 毫秒时间戳 |
| `n` | **未取**码总数（可能大于 `items` 长度） |
| `items[]` | 只含未取、按时间倒序、最多 `MAX_ITEMS = 20` 条 |
| `items[].i` | 条目主键 `kind` + `source` + `code`，手环回传用它定位 |
| `items[].c` | 码本身，也是二维码内容 |
| `items[].s` | 来源名（菜鸟驿站 / 美团 / 大麦…），手环原样显示 |
| `items[].p` | 分类：`pickup` / `meal` / `event` / `other` |

### 手环 → 手机

| `k` | 字段 | 场景 |
| --- | --- | --- |
| `hello` | `id` | 手环页面 `onReady`/`onShow` 发一次，请求全量 |
| `used` | `i`, `id` | 详情页点「标记已取」 |
| `del` | `i`, `id` | 预留，目前 UI 未接入 |
| `ack` | `id`, `ref` | 手机收到消息后的确认，`ref` 指向原消息 id |

手机端处理逻辑在 `SyncCore.handleInbound`：`hello` → 回 ack + 立即 `push()`；`used` → `store.markUsed()` + 回 ack + `push()`（推新状态回去，手环列表立刻少一条）；`del` 同理；`ack` → 更新 `lastAckAt` 状态文案。

设计上**没有增量更新**，只有全量 `state`。理由：码表规模极小（上限 30 条、下行 20 条、单条约 60 字节，整包 < 2KB），全量最不容易出状态不一致的问题。

## 4. 手机端实现细节

### 4.1 抓码算法（`capture/CodeParser.kt`）

纯 Kotlin、无 Android 依赖，因此可以跑 JVM 单测（`CodeParserTest.kt`，六组用例）。

1. **关键词命中**：正则 `取件码|取货码|提货码|领件码|取餐码|餐码|取件|取货|取餐|出餐|取货号|排队号|叫号|取票码|入场码|电子票|门票`。一个都没命中就直接放弃。
2. **取窗口**：从关键词起点往后 32 个字符。
3. **候选形态**：`[A-Za-z]{0,3}-?\d[\d\-]{1,12}` 或 `[A-Za-z]\d{2,4}`，即 `8-2-3021`、`123456`、`A16`、`JD0012`。
4. **择优**：窗口内带横杠的优先（驿站码几乎都有横杠，区分度高）；否则取窗口内第一个；窗口内没有就退回全文找。
5. **过滤**：长度 3–14；至少 2 位数字；11 位且 `1` 开头视为手机号丢弃；纯数字超过 9 位视为订单号丢弃。
6. **分类**：先按文本里的词判（演唱会/门票…→`event`，取餐/排队…→`meal`，取件/驿站…→`pickup`），再用来源表兜底，最后 `other`。
7. **来源**：按来源表做子串匹配（菜鸟驿站、丰巢、美团、大麦…），命中不到就记「手动」。

宁可漏也不猜：识别不出返回 `null`，让用户手动加。

### 4.2 存储（`data/CodeStore.kt`）

`SharedPreferences("codering")` 里一个键 `items_v1`，值是一段手写 JSON 数组：

```json
[{ "c":"8-2-3021", "s":"菜鸟驿站", "p":"pickup", "t":1733123456789, "u":false }]
```

`t` 为入库时间，`u` 为已取标记。写入时 `take(30)`，超出丢最旧。重复码（同 kind+source+code）会刷新时间并移到队首，`add` 返回 `false` 表示这次不是新增（因此不触发震动提示）。

选 SharedPreferences 而非 Room：数据量个位数 KB、无关系查询，用 Room 是给 APK 白白加 1MB。

JSON 是自己写的（`protocol/Json.kt`），避免为一个数组引入 Gson/Moshi。

### 4.3 同步（`sync/SyncCore.kt` + `transport/WearTransport.kt`）

`SyncCore` 是单例，状态只有一个字符串 `status`，直接绑到 UI 顶部显示。流程：

```
init()  →  refreshNode()  →  ensureListening()  →  checkPermission()
                                                   ├─ 已授权 → push()
                                                   └─ 未授权 → 等用户点「手环授权」
push()  →  没节点则 refreshNode 再走一遍
        →  ensurePermissionThenSend()：checkPermission → 没有就 requestPermission
        →  sendState()：CodeProtocol.state() → send()
```

SDK 接口（`xms-wearable-lib_1.4_release.aar`，javap 实测）：

| 接口 | 用途 |
| --- | --- |
| `Wearable.getNodeApi(ctx).getConnectedNodes()` | 拿到已连接手环，取 `id` / `name` |
| `Wearable.getMessageApi(ctx).sendMessage(nodeId, byte[])` | 发 JSON 字节 |
| `Wearable.getMessageApi(ctx).addListener(nodeId, listener)` | 收手环消息 |
| `Wearable.getAuthApi(ctx).checkPermission(nodeId, Permission.DEVICE_MANAGER)` | 查权限 |
| `Wearable.getAuthApi(ctx).requestPermission(nodeId, Permission.DEVICE_MANAGER)` | 申请权限（手环上弹窗） |
| `NodeApi.launchWearApp(nodeId, packageName)` | 远程拉起手环上的同名快应用 |

所有调用都包了 `try/catch` 并映射成中文状态文案，因为这套 SDK 在「小米运动健康未安装 / 未连接 / 权限被拒」时行为不一致（有时抛异常、有时返回 failed Task），不兜就会静默。

## 5. 手环端实现细节

### 5.1 全局（`src/app.ux`）

`onCreate` 里 `require("@system.interconnect").instance()`，注册 `onmessage / onopen / onclose / onerror` 四个回调，把解析后的 `items` 存进 `this.ring`。收到 `state` 时如果条目 id 集合变了，调 `@system.vibrator` 短震一次。

`send()` 统一封装 `conn.send({ data: JSON.stringify(obj) })`，页面只调 `def.send({k:"hello"})`。

### 5.2 页面（`src/pages/index/index.ux`）

单页两态，用 `if="{{ detail }}"` 切换，不跳路由（Vela 路由在 212px 屏上开销不划算，且返回栈会丢状态）。

- **列表态**：胶囊标签横排 `flex-wrap`，选中项 `background:#1f6feb`；条目卡片显示码（24px 粗体）+ 右侧分类标签 + 来源。
- **详情态**：`<qrcode value="{{ qrValue }}">` 放在白底圆角容器里（白底是必须的，扫码要对比度）；`qrValue` 就是码文本。

关键约束：

| 项 | 值 | 原因 |
| --- | --- | --- |
| `designWidth` | 212 | 手环 10 逻辑宽 212，高 520 |
| 页面 padding-top | 30px | 屏幕左上/右上是大圆角，标题和状态会被切掉 |
| 每类条数 | 4 | 一屏高度，胶囊占两行后剩约 4 条 |
| 轮询间隔 | 700ms | 再快耗电，再慢「抬手看不到最新」 |
| `minAPILevel` | 2 | `<qrcode>` / `<barcode>` 组件的门槛 |

### 5.3 二维码

Vela 官方有内置组件（API 2+）：

```html
<qrcode class="qr" value="{{ qrValue }}"></qrcode>
<barcode value="{{ qrValue }}"></barcode>
```

不需要自己算矩阵、也不需要预置 PNG。`value` 变了组件会自动重绘，所以详情页只要改 `qrValue` 即可。若某台设备不渲染，可把 `<qrcode>` 换成 `<barcode>`，或退化为纯文字。

## 6. 想改的时候动哪里

| 需求 | 改动点 |
| --- | --- |
| 新增一个分类（如「停车」） | ① `CodeParser`：`SOURCES` 表加 `"停车场" to "parking"`，`kind` 判断加分支；② `MainActivity`：`CATEGORIES` 加一项、`CodeCard` 的 accent 加颜色；③ `index.ux`：`TABS` 加一项 + `tagOf()` 加分支。三处标签保持一致 |
| 手环多显示几条 | `index.ux` 的 `MAX_PER_TAB`；协议侧 `CodeProtocol.MAX_ITEMS` 是下行总上限（20），两者要一起考虑 |
| 换码表排序 | `CodeProtocol.state()` 的 `sortedByDescending { it.atMs }` |
| 加一条字段（如有效期） | `CodeProtocol.state()` 的 `Json.obj` 里加键 → `index.ux` 读 `$item.x` 显示；手机端 `CodeItem` 加属性、`CodeStore.save/items` 加读写 |
| 换签名 / 换包名 | `scripts/gen-signing.sh` 重跑；`app/build.gradle.kts` 的 `applicationId`、`band-app/src/manifest.json` 的 `package` 同步改；否则通道对不上 |

## 7. 构建环境

| 项 | 版本 | 备注 |
| --- | --- | --- |
| JDK | 17 | AGP 9 要求 |
| Gradle | 9.8.1 | `gradle/wrapper/gradle-wrapper.properties` |
| AGP | 9.4.1 | 根 `build.gradle.kts` |
| compileSdk | 37 | `platforms;android-37` 目前只在 canary 频道以 `android-37.0` 提供，需建软链 `android-37 -> android-37.0` |
| build-tools | 37.0.0 | |
| minSdk / targetSdk | 26 / 36 | 通知监听、Compose 的实用下限 |
| aiot-toolkit | 2.0.5 | 只用于打包 RPK |

手环端的签名是**追加到 zip 末尾的自定义 signature block**（`SignUtil.signPackage`），在 rpk 里看不到 PEM/RSA 片段；只要 `aiot-toolkit release` 成功，就是已签名的包。

## 8. 已知技术债

- 没有做 ack 超时重传：`ack` 只用来更新状态文案，丢包就等下一次 `hello` 或用户手点同步。
- 手环 9（192×490）没有专门适配，靠等比缩放。
- `del` 协议已实现但手环 UI 没接入（删除只能在手机上做）。
- 演出票只抓得到静态票码，抓不到官方滚动码。
