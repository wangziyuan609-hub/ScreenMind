# ScreenMind
📥 **一键下载**：[ScreenMind.apk](https://github.com/wangziyuan609-hub/ScreenMind/releases/latest/download/ScreenMind.apk)

**Root 安卓悬浮 AI 屏幕问答助手：音量键呼出，截屏问 AI。**

开启后：

- **音量上键**短按呼出悬浮面板，**音量下键**短按收起；
- 面板不抢目标 App 焦点；
- 助手截取当前屏幕随问题发送（截图只在内存中处理，不落盘，不进入下一轮上下文）；
- 面板本身不会出现在截屏等屏幕捕获中；
- 主界面可调面板背景透明度，并自动保存；
- 从“最近任务”划掉应用后，后台、悬浮面板和音量键守护进程会一起退出。

> **附件 [1]-[3]**：本仓库文末附带可直接安装到安卓手机测试的 APK，详见“附件”一节；主程序为 [1] ScreenMind.apk，FocusCloak 模块为 [2] FocusCloak.apk，模拟考试测试 App 为 [3] mockexam.apk。

> 本项目仅供个人学习、研究与设备自用，与学习通、DeepSeek 官方无关联。请遵守目标应用的服务条款和适用法律法规；不要用于正式考试或任何违规场景。

## 功能与实现

- 悬浮面板：`TYPE_APPLICATION_OVERLAY`，`FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL`，不唤起系统输入法。
- 液态玻璃：面板为应用内 Canvas 自绘；主界面使用系统 AGSL 折射（Android 13+），不依赖外部运行时模块；AGSL 参考 AndroidLiquidGlassView（MIT），见第三方声明。
- 截屏：通过 root 执行 `screencap`，图片只保留在内存里。
- 不可见面板：使用隐藏 API `SurfaceControl.Transaction.setSkipScreenshot` 把面板窗口从屏幕捕获中排除。
- 焦点隐藏：配合 FocusCloak（LSPosed 模块）拦截目标 App 的焦点丢失 / `performStop`。
- 音量键独占：root 的 `KeyDaemon` 通过 JNI `EVIOCGRAB` 独占输入设备；助手开启时音量键只控制面板，不调系统音量。
- 截图检测隐藏：配合 Simple Flag Secure 处理截屏检测、录屏提示和 `FLAG_SECURE` 限制。
- API：OpenAI Chat Completions 兼容接口，默认 DeepSeek；Base URL、模型、API Key 在主界面设置。

## 环境要求

- Android 8.0+，`arm64-v8a`（当前 APK 的 minSdk = 26，targetSdk = 35）。
- **必须 root**。音量键独占、截屏读取和助手启动都依赖 root。
- 完整屏幕捕获隐藏能力需要 Android 14+（`SurfaceControl.setSkipScreenshot`）。
- 主界面液态玻璃的 AGSL 折射需要 Android 13+，低版本退回普通半透明渐变。
- 已在 **OnePlus Ace 3（PJE110）/ ColorOS 16 / Android 16** 上实机测试。

## 防检测依赖

下列模块按“防切屏/失焦 + 防截屏/录屏检测”这条链路核对。版本为本机实测版本；不同 ROM 可能需要重新验证。

### 必需

| 名称 | 本机版本 | 作用 |
| --- | --- | --- |
| Root 环境 | SukiSU Ultra 4.3.0-r2（实测） | 运行 KeyDaemon、截屏和助手服务；KernelSU/Magisk 系可尝试但未验证 |
| [ReZygisk](https://github.com/PerformanC/ReZygisk) | v1.0.0 | 提供 Zygisk 注入环境，供 Vector、Simple Flag Secure 和可选的 HMA-OSS 使用 |
| [Vector](https://github.com/JingMatrix/Vector) | v2.2 (3080, API 102) | LSPosed / Xposed 框架，用于加载 FocusCloak |
| FocusCloak（本仓库内 `FocusCloak/`） | v1.0 | 自写 LSPosed 模块；拦截目标 App 的焦点丢失 / `onStop`（通过 `performStop` 钩子），防切屏、失焦检测。当前源码处理 `com.chaoxing.mobile` 和 `com.example.mockexam`；其他 App 需改包名判断后重新编译。需在 Vector 中启用并勾选目标 App |
| [Simple Flag Secure (Zygisk)](https://github.com/ShivamXD6/Simple-Flag-Secure) | v10.1 | 屏蔽截屏检测与屏幕共享提示，并解除 `FLAG_SECURE`；配合内置 SurfaceSkip 使用 |

### 可选

| 名称 | 本机版本 | 作用 |
| --- | --- | --- |
| [HMA-OSS](https://github.com/frknkrc44/HMA-OSS) Zygisk | oss-179 | 隐藏已安装应用列表。它不参与切屏/焦点、截屏、录屏或面板隐藏；如果目标 App 会枚举已安装包，可开启以降低“发现 ScreenMind”的概率 |

不装 HMA-OSS 不影响 ScreenMind 的核心功能和上述四项防检测能力；它的作用仅限于应对应用列表扫描。启用时建议把 HMA-OSS 管理器、SukiSU 管理器和 ScreenMind 本身也加入隐藏范围。

## 学习通考试场景的优化与实测

测试版本：**学习通 7.0.6**（`com.chaoxing.mobile`）。

围绕学习通考试页涉及的焦点、截屏、后台切换和包名检测，做了以下针对性适配：

- **焦点 / 切屏**：FocusCloak 的包名判断包含 `com.chaoxing.mobile`，拦截 `ViewRootImpl.windowFocusChanged(false)`，并把 `Activity.performStop` 变为空操作。实测学习通注入成功，下拉快捷设置、回桌面时不会收到焦点丢失/后台切换回调，进程未崩溃。
- **面板不抢焦点**：ScreenMind 面板是底部 `FLAG_NOT_FOCUSABLE` 悬浮窗，使用自绘英文键盘，不唤起系统输入法；该行为在 MockExam 的 strict 模式下复测通过。
- **截屏 / 录屏中的面板**：`SurfaceControl.Transaction.setSkipScreenshot` 会把面板从系统截屏/录屏中排除；ScreenMind 不创建 `MediaProjection`，不做录屏。
- **截屏检测**：Simple Flag Secure 处理截屏检测回调、录屏提示和 `FLAG_SECURE` 限制；屏幕截图通过 root `screencap` 按需读取，只在内存中保存。
- **ColorOS 冻结唤醒**：服务被 ColorOS 冻结时，KeyDaemon 在音量键事件后用 `am start-foreground-service` 唤醒，面板仍可打开。
- **包名暴露**：HMA-OSS（可选）配置后，学习通 UID 查询应用列表时看不到 `com.screenmind.app`、HMA-OSS 管理器和 SukiSU；root 的 `pm list` 仍可见，HMA 日志记录了 4 条拦截。
- **抓包（早期系统输入法版本）**：关闭 VPN 后冷启动学习通抓到 2277 个包，明文 HTTP API 中未见 `com.screenmind.app`、无障碍或 risk 字段；面板和输入法开启 25 秒抓到 435 个包，未见 ScreenMind / risk / HTTP 字段。

> 说明：以上验证覆盖学习通普通页面、检测回调、包查询和抓包层面的行为，未在正式监考或真实考试页面做完整端到端验证；请仅在自己的学习和非正式环境中测试。

## 目录

- `src/`：ScreenMind 主程序源码
- `res/`：图标和界面资源
- `native/`：音量键 JNI 抓取库的 C 源码和 arm64 预编译库
- `FocusCloak/`：FocusCloak LSPosed 模块源码和清单
- `mockexam/`：用于验证焦点、截屏、后台检测的模拟考试 App（源码和预编译测试 APK）
- `THIRD_PARTY_NOTICES.md`：第三方许可说明

## 测试应用 MockExam

MockExam 是一个没有真实题目的检测验证 App，用来复现“切屏/失焦、截屏、后台切换”这几种检测：

- 源码：`mockexam/`；预编译测试包：`mockexam/mockexam.apk`（使用 Android debug 证书签名，仅用于测试）。
- 默认严格模式；界面状态、违规原因和日志使用中文。
- 会监听 `onWindowFocusChanged`、`onStop` 以及 Android 14+ 的截屏回调；焦点丢失/截屏回调会显示“检测到违规，原因：…”，然后退出；`onStop`（退到后台）只记录一条违规日志。
- 打开 MockExam 后，用音量上键打开 ScreenMind 面板、截图、发送，再按音量下键关闭；正常配置下 MockExam 应该保持在“运行中”。停用 FocusCloak 或 Simple Flag Secure 可以做反向验证。

详细原理见下文“实现细节”第 8 节。

## 安装与配置

1. 准备 root 环境，并安装 ReZygisk、Vector、Simple Flag Secure。
2. 安装并启用 FocusCloak（在 Vector 中把目标 App 加入作用域）。
3. 安装 ScreenMind APK，打开主界面，先授予 root 权限。
4. 在主界面填写 API 设置（Base URL、模型、API Key），然后打开“后台助手”开关。
5. 需要隐藏应用列表时，再安装并配置 HMA-OSS；不安装也不影响核心防检测链路。
6. 需要自测时安装 `mockexam/mockexam.apk`，按“测试应用 MockExam”一节验证。
7. 开启助手后，音量上键呼出面板，音量下键收起；从最近任务划掉应用会停止助手。

## 构建说明

仓库提供 Android 源码、资源文件和预编译的 `native/libscreenmind_grab.so`（仅 arm64-v8a）。由于本地构建脚本包含个人签名配置，仓库不包含签名密钥和现成构建脚本；请自行准备 keystore，并使用 Android build-tools（`aapt2`、`javac`、`d8`、`zipalign`、`apksigner`）构建。

- ScreenMind：JDK 17、Android build-tools 34/35、platform android-35 的 android.jar。
- FocusCloak：源码在 `FocusCloak/src`；编译需要自行从上游 Xposed/LSPosed 项目获取 Xposed API（本仓库不附带该 jar）。
- MockExam：源码在 `mockexam/`，使用同一套 Android build-tools 编译。
- 原生库：`native/screenmind_grab.c` 可用 NDK/clang 针对 Android arm64 重新编译。

## 密钥与隐私

- **没有自建服务器后台，也没有统计或遥测**：不会把 API Key 或使用数据上传给开发者。API Key 只保存在本机应用私有存储；唯一的外发网络请求是用户主动提问时发送到用户配置的 AI 接口（默认 DeepSeek），API Key 仅作为该接口的鉴权信息发送。
- **本仓库不包含任何 DeepSeek/OpenAI API Key**，也不包含任何签名密钥。API Key 仅在用户自己的设备上输入，并保存在应用私有的 `SharedPreferences` 中。
- 截图只保留在内存中，发送后丢弃；项目不使用 `MediaProjection`，也没有录屏/截图持久化功能。
- 从最近任务移除应用后，服务和音量键守护进程会停止；详情见下文“实现细节”。

## 已知限制

- 只在上述一加 Ace 3 环境完整验证；其他厂商的输入设备命名、后台冻结策略和 LSPosed 兼容性可能需要适配。
- 面板输入区是英文自绘键盘（不唤起系统键盘）；中文输入需要自行扩展。
- FocusCloak 当前只对两个包名生效，增加其它目标 App 需要改代码并重新编译。
- 防检测效果依赖 root、LSPosed 及各模块版本；目标 App 更新后可能需要重新验证。

## 许可

ScreenMind 本项目采用 **MIT License**，见 [LICENSE](LICENSE)。第三方来源（如 AndroidLiquidGlassView）见 `THIRD_PARTY_NOTICES.md`。

## 实现细节

### 1. 主程序结构

| 文件 | 职责 |
| --- | --- |
| `src/com/screenmind/app/MainActivity.java` | 主界面、root 权限申请、后台开关、API 设置、透明度滑杆、服务状态同步 |
| `src/com/screenmind/app/AssistantService.java` | 前台服务、面板生命周期、音量键守护进程管理、任务移除清理 |
| `src/com/screenmind/app/PanelController.java` | 悬浮面板窗口、输入、自绘键盘、截图调用、API 请求、SurfaceSkip |
| `src/com/screenmind/app/KeyDaemon.java` | root 下运行的音量键守护进程（app_process） |
| `src/com/screenmind/app/SurfaceSkip.java` | 通过隐藏 API 把窗口从屏幕捕获中排除 |
| `src/com/screenmind/app/ScreenCapture.java` / `RootShell.java` | root 执行 `screencap` 读取当前屏幕 |
| `src/com/screenmind/app/PanelSettings.java` | 跨进程的透明度持久化 |
| `src/com/screenmind/app/ApiClient.java` | Chat Completions 请求与图片编码 |
| `FocusCloak/.../FocusCloak.java` | LSPosed 模块：屏蔽目标 App 的焦点丢失与 `performStop` |
| `mockexam/.../MainActivity.java` | 用于验证焦点、截屏、后台检测的模拟考试 App |

### 2. 启动与生命周期

1. `MainActivity.startAssistant()` 先通过 `RootShell` 执行 `su` 下的应用权限和 root 检查，然后启动 `AssistantService`。
2. `AssistantService` 在独立进程 `com.screenmind.app:assistant` 中运行，创建 `PanelController`，并启动 `KeyDaemon`。
3. `AssistantService.onTaskRemoved()` 会隐藏面板并结束服务；AndroidManifest 中服务同时设置了 `stopWithTask="true"`。
4. 服务销毁时会释放面板、停止守护进程并结束进程。主界面会持续检查服务是否存活，从而同步开关状态。

### 3. 音量键守护进程

**KeyDaemon** 通过 root 的 `app_process` 运行：

- 通过 `getevent -lp` 扫描具有 `KEY_VOLUMEUP` / `KEY_VOLUMEDOWN` 能力的输入设备；忽略名称中包含 `uinput`、`Button Jack`、`Headset` 的设备。
- 打开选中的 `/dev/input/event*`，读取 24 字节的 `input_event`；只处理 `EV_KEY`、按下（value=1）的 `115`（音量上）和 `114`（音量下）。
- 音量上/下时向服务进程输出 `UP` / `DOWN`，同时通过 `am start-foreground-service` 唤醒可能被系统冻结的服务。

独占输入设备依赖 `native/libscreenmind_grab.so`：

- Android 的 `android.system.Os.ioctlInt(fd, cmd)` 只有两个参数，不能给 `EVIOCGRAB` 传入第三个参数；内核收到 0 会执行“释放”而不是“抓取”，导致音量键事件仍然进入系统。
- `native/screenmind_grab.c` 提供一个 JNI 方法，直接调用 `ioctl(fd, EVIOCGRAB, 1)`，从而真正让输入设备只被此进程读取。

守护进程异常退出时，`AssistantService` 会自动重试启动。

### 4. 面板与屏幕捕获

- `AssistantService` 以 `TYPE_APPLICATION_OVERLAY` 创建悬浮窗，窗口位于屏幕底部约 72%，使用 `FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL`，因此不会抢走目标 App 的焦点。
- 面板输入区是 `PanelController` 内动态生成的 `TextView` 配合行式字母键；不唤起系统输入法。当前键位为英文小写字母、`.`、`?`、退格和空格。
- 打开面板时不会创建 `MediaProjection`，也没有录屏逻辑。助手截图通过 `RootShell` 执行 root 的 `screencap -p`，字节只保存在 `PanelController.pendingScreenshot` 内存中；发送后清空，面板隐藏时也会清空。
- `SurfaceSkip` 通过反射取得 `SurfaceControl`，再调用 `Transaction.setSkipScreenshot(surface, true)`，把面板窗口标记为不参与截屏和录屏。该隐藏 API 在 Android 14+ 才存在。

### 5. 透明度持久化

旧实现把透明度放在 `screenmind` 的 SharedPreferences 中；主界面进程和 `:assistant` 进程会各自缓存一份。服务保存 `enabled` 时可能把旧的透明度写回去。现在改为：

- 主界面在滑杆的每次用户拖动时调用 `PanelSettings.save()`，立即写入应用私有目录的 `files/panel_transparency`（先写临时文件再重命名）。
- `PanelController` 每次构建面板时读取同一文件，并输出 `panel transparency=...` 日志；所以下一次按音量上键一定会使用新值。
- 这一文件不由助手进程写入，不会被开关状态覆盖。

### 6. API

`ApiClient.send()` 从应用私有 SharedPreferences 读取 `base_url`、`model`、`api_key`；默认服务为 DeepSeek。请求格式为 OpenAI 兼容的 `/chat/completions`，有截图时以 base64 data URI 放进 `image_url`。`PanelController` 的对话历史只保存在当前内存对象中。

### 7. FocusCloak 的防焦点/切屏实现

`FocusCloak.java` 是一个 `IXposedHookLoadPackage` 模块，当前源码只处理：

- `com.chaoxing.mobile`
- `com.example.mockexam`

它安装两个 hook：

1. `android.view.ViewRootImpl.windowFocusChanged(boolean)`：当目标 App 收到 `false` 时，把参数改为 `true`，使 `Activity.onWindowFocusChanged(false)` 和后续焦点回调不触发。
2. `android.app.Activity.performStop(boolean, String)`：直接返回，跳过 `onStop()`，避免 Home/最近任务造成的后台切换被发现。

要加入第三个 App，需要在 `FocusCloak.java` 里加入包名判断、重新编译并安装模块，然后在 Vector 中把该 App 加入作用域。

### 8. MockExam 测试 App

`mockexam/` 是一个没有真实题目的检测验证 App：

- 主界面显示“运行中（严格模式：开启/关闭）”；标题保留英文 `MOCK EXAM - NO QUESTIONS`。
- 设置 `FLAG_SECURE`，默认 `strict=true`，可通过 Intent extra `strict` 切换。
- API 34+ 注册 `registerScreenCaptureCallback` 捕获系统截屏回调。
- `onWindowFocusChanged(false)` 和截屏回调会调用 onCheat，显示“检测到违规，原因：…”并退出界面；`onStop()` 只记录“检测到违规，原因：退到后台”的日志。
- 这个 App 用于验证 FocusCloak、Simple Flag Secure 和 ScreenMind 面板的组合效果；它不判断对错题，也不上传数据。

### 9. 复现验证

1. 安装 root、ReZygisk、Vector、Simple Flag Secure。
2. 安装 FocusCloak，启用模块并把 `com.chaoxing.mobile`、`com.example.mockexam` 加入作用域。
3. 安装 ScreenMind 和 `mockexam/mockexam.apk`。
4. 打开 MockExam（默认严格模式），按音量上键打开 ScreenMind 面板并截图、发送；再按音量下键关闭。MockExam 应保持“运行中”，没有违规退出。
5. 反向验证：停用 FocusCloak 后，切到其他页面或回桌面时 MockExam 应记录/触发失焦；停用 Simple Flag Secure 后，系统截屏/录屏检测提示应恢复，具体行为视 ROM 和触发方式而定。

完整验证依赖具体 ROM、root 方案和模块版本；本仓库只记录这套环境下的实现。

## 附件

点击文件名可直接下载，安装后在本机测试：

1. [ScreenMind.apk](https://github.com/wangziyuan609-hub/ScreenMind/releases/latest/download/ScreenMind.apk) — 主程序（v0.2，arm64-v8a，需要 root）
2. [FocusCloak.apk](https://github.com/wangziyuan609-hub/ScreenMind/releases/latest/download/FocusCloak.apk) — 配套 LSPosed 模块（在 Vector 中启用）
3. [mockexam.apk](https://github.com/wangziyuan609-hub/ScreenMind/releases/latest/download/mockexam.apk) — 模拟考试测试 App（debug 签名，仅用于测试）

> FocusCloak 目前硬编码了学习通和 MockExam 两个包名；其他目标 App 需要改代码重新编译。

开发者：**wangziyuan609-hub**（所有代码由 DeepSeek V4.1 Flash 1214 完成）（gpt6.3审核）
