# 项目协作规则

## 构建和本机资源

- 用户要求暂缓出包时，只改源码和文档并做静态验证，等用户重新要求后再构建 APK。
- 本机优先低负载构建。Gradle 使用 `--no-daemon --no-parallel --max-workers=2`，Kotlin 使用 `-Pkotlin.compiler.execution.strategy=in-process`。构建 JVM 先设为 `-Xmx2560m` 和 `-XX:ActiveProcessorCount=2`。如需明显提高内存或并发上限，先向用户说明。
- 大任务顺序执行。构建成功后直接提供本次 APK 链接。仅在用户明确要求时验包、安装测试或启动模拟器，避免让模拟器和全量构建同时运行。
- 新 APK 构建成功并生成后，清理同一输出目录中同类型的旧 APK。Debug 与 Release 各自保留最新安装包。构建失败时保留旧包。
- 构建结束后，关闭本次启动的应用、模拟器和构建进程，确认本次的 Gradle 或 Kotlin 进程已退出。保留用户自己打开的程序及其他任务的进程。

需要构建本机 Debug APK 时，可在 PowerShell 使用以下命令。关闭 KSP 增量处理可避开项目与 Gradle 缓存分盘时的路径问题。

```powershell
.\gradlew.bat :app:assembleAppDebug --no-daemon --no-parallel --max-workers=2 `
    '-Pkotlin.compiler.execution.strategy=in-process' '-Pksp.incremental=false' `
    '-Dorg.gradle.jvmargs=-Xms128m -Xmx2560m -XX:ActiveProcessorCount=2 -XX:+UseSerialGC -Dfile.encoding=UTF-8'
```

## 界面修改

- 已确认的界面采用冷白底、钴蓝强调色和线条图标。按现有布局修改视觉样式，功能和入口按用户明确要求增删。

## 云端 Release APK

- 在 GitHub Actions 手动运行 `Release APK`。构建任务使用仓库的 `RELEASE_KEY_STORE`、`RELEASE_KEY_ALIAS`、`RELEASE_KEY_PASSWORD` 和 `RELEASE_STORE_PASSWORD` 签名配置。
- `Test Build` 自动运行 Debug 构建和 JVM 单元测试，产物名为 `yejian-debug`。需要签名正式包时手动运行 `Release APK`。
- 云端 Release 默认跳过 R8、资源缩减和 Release Lint。需要更小的包时勾选 `optimize_apk`，需要额外静态检查时勾选 `check_lint`。直接运行 Gradle Release 任务时默认启用压缩和 Release Lint。
- 从 Actions 的 `yejian-release` 构建产物获取 APK。持续使用同一签名密钥，以便后续安装包覆盖升级。
