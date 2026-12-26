# 项目目录、产物、缓存与依赖规则

## 目录约定

| 目录 / 文件 | 是否提交 | 用途 |
|---|---|---|
| `app/`、`core/`、`build-logic/` | 是 | Kotlin / Gradle 源码 |
| `site/` | 是 | 线上官网静态文件 |
| `docs/` | 是 | 稳定文档；按 brand / course / ios / optimization / release / third-party 分类 |
| `tools/` | 是 | 本机开发与维护脚本（如 `build.ps1`、`clean-project.ps1`） |
| `gradle/` | 是 | 版本目录与 wrapper 配置 |
| `build/`、`*/build/` | 否 | Gradle 构建产物，`gradlew clean` 可重建 |
| `.gradle/`、`.kotlin/` | 否 | 项目级 Gradle/Kotlin 缓存，可删除后重建 |
| `artifacts/` | 否 | 本机发布归档：`artifacts/<version>/` 放 APK、mapping、SHA256SUMS |
| `tmp/` | 仅 `README.md` | 本机临时文件；`tmp/logs/` 放构建日志，其余随时清空 |
| `*.log`、`*.hprof` | 否 | 构建/调试日志，直接删除 |
| `local.properties`、`.env`、`keystore.properties` | 否 | 本机配置和密钥，严禁提交 |

## 依赖缓存规则

Gradle 依赖与 wrapper 缓存不要留在 C 盘用户目录。本机已设置：

```text
GRADLE_USER_HOME=D:\AndroidCaches\gradle
```

新会话 / 新终端应沿用该用户环境变量。需要临时覆盖时使用：

```powershell
$env:GRADLE_USER_HOME='D:\AndroidCaches\gradle'
$env:JAVA_HOME='C:\Users\26775\.jdks\openjdk-24.0.1'
.\gradlew.bat verify lint
```

本机已把原 `C:\Users\26775\.gradle`（约 6.0 GB）迁移到 `D:\AndroidCaches\gradle`，C 盘空间已释放。
`gradlew` / `gradlew.bat` 也会在 `GRADLE_USER_HOME` 未设置时自动探测同盘上级的 `AndroidCaches/gradle`，避免新开终端/会话又回落到 C 盘。

## 构建与清理

优先使用统一包装脚本，日志自动落到 `tmp/logs/`：

```powershell
.\tools\build.ps1 verify lint
.\tools\build.ps1 :app:assembleRelease
.\tools\clean-project.ps1            # 清根目录日志、tmp、构建产物；保留 artifacts
.\tools\clean-project.ps1 -KeepBuilds # 只清日志与 tmp
```

发布归档约定：`artifacts/v0.2.4/app-release.apk`、`mapping.txt`、`SHA256SUMS.txt`。发布产物归档到 `artifacts` 后，`build/` 可以安全清理。
