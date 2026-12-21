# 墨页（Moye）v2.0 — Android AI 小说创作工作台

一款基于 **Android + Jetpack Compose（Kotlin / Java）** 构建的长篇网文与小说 AI 协同创作 App，支持多模型路由、故事状态账本（Story State Ledger）、分支剧情管理、流式写作与本地安全存储。

## 核心特性

- **多模型路由与流式引擎（`AiTaskEngine` / `ModelRouting` / `StreamingApi`）**：兼容 OpenAI 接口规范（DeepSeek、Gemini OpenAI 兼容端点及任意自定义端点），支持按角色/任务路由模型、前缀缓存优化与前台保活（`AiKeepAliveService`）。
- **故事状态账本（`LedgerDatabase` / `LedgerRules`）**：自动从章节正文提取人物状态、物品归属、地点迁移、伏笔线索与秘密知晓者，保持长篇连载的一致性。
- **上下文组装与检索（`ContextAssembler` / `ContextSearch`）**：按 Token 预算自动拼装书级设定、卷/章大纲、近期正文与账本快照。
- **协同创作与编辑器（`CoCreateEngine` / `ui/editor`）**：支持对话式共创、分段生成、文风校验（`CoreLint` / `CoreStyle`）、版本分支（`BranchLifecycle`）与本地加密存储/备份恢复（`Vault` / `BackupPolicy`）。

## 安全与 API 配置说明

> **本开源仓库不包含任何内置 API Key 或密钥。**

请在编译安装 App 后，打开应用内 **设置 → 模型配置**，自行填入你的 API Key（如 DeepSeek、Google Gemini 或其他 OpenAI 兼容服务商）。密钥仅保存在设备本地 `Vault` 中，不会上传至任何第三方服务器。

## 本地构建

### 环境要求
- **JDK 17**（设置 `JAVA_HOME`）
- **Android SDK**（`compileSdk 35` / `minSdk 26`，设置 `ANDROID_HOME` 或在项目根目录创建 `local.properties` 指定 `sdk.dir`）

### 构建与测试
```bash
# Linux / macOS
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

```powershell
# Windows PowerShell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
# 或使用辅助脚本（支持 -Install 自动通过 adb 安装到已连接设备）
.\build-local.ps1
```

## 目录结构

```text
├── app/
│   ├── build.gradle
│   └── src/
│       ├── main/
│       │   ├── assets/prompts/   # 提示词模板包
│       │   ├── java/cn/moye/app/ # 核心引擎、存储、模型路由与 Compose UI
│       │   └── res/
│       └── test/                 # 单元测试（核心网关、上下文、账本、存储等）
├── docs/                         # 架构设计、基准测试与迭代记录
├── build-local.ps1               # Windows 本地构建与安装辅助脚本
└── gradlew / gradlew.bat
```

## License

MIT License
