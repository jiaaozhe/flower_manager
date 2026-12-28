# 花卉管家（Flower Manager Android）

单机离线优先的原生安卓花卉养护管理应用，采用 **Kotlin + Jetpack Compose + Material 3** 构建，支持本地 SQLite 存储、端侧离线一键抠图、本地养护提醒通知、WebDAV 完整备份与恢复，以及应用内通过 GitHub Releases 检查更新。

## 下载与更新

- 直接前往 [GitHub Releases](https://github.com/jiaaozhe/flower_manager/releases/latest) 下载最新的 `flower-manager-v*-arm64.apk` 安装。
- 安装后可在应用内 **设置 → 检查更新** 一键检测、下载（自动校验 SHA-256）并覆盖安装新版本，也可配合 [Obtainium](https://github.com/ImranR98/Obtainium) 订阅本仓库 Releases。

## 核心功能

- **概览**：植物总数、陪伴天数、累计/本月浇水与施肥统计、到期养护快捷打卡、最近养护记录与交互式养护月历。
- **植物**：2 列原比例瀑布流封面展示，支持关键词搜索、品种/状态（含超期合成「缺水」态）/购入月份多维筛选与批量浇水/施肥。
- **植物详情**：成长相册（拍照/相册导入、阶段标签、端侧一键抠图、设为封面、双指缩放灯箱）、快捷浇水/施肥（自动顺延下次提醒 +7 / +30 天）、养护时间轴、近 30 天趋势柱状图与月历、提醒日期与健康状态管理。
- **肥料**：常用肥料一键添加、带照片（支持抠图）新建肥料与使用次数自动统计。
- **端侧离线抠图**：内置 `u2netp.onnx` + ONNX Runtime Android，100% 离线运行，无 Google Play Services 依赖。
- **本地提醒通知**：基于 WorkManager 每日定时检查到期/逾期养护计划，发送原生系统通知。
- **WebDAV 完整备份与恢复**：兼容坚果云、Nextcloud、群晖等标准 WebDAV，支持测试连接、手动/定时自动备份、保留份数清理与云端历史一键恢复；凭证通过 Android Keystore AES-256-GCM 加密保存在独立 DataStore 中，恢复数据库不会覆盖备份配置。

## 构建与测试

环境要求：JDK 17、Android SDK 35。

```bash
# 运行全部单元测试
./gradlew testDebugUnitTest

# 构建 Debug APK
./gradlew assembleDebug
```

### 构建正式签名 Release APK

正式 Release 包需要通过环境变量（或在被忽略的 `keystore.properties`）提供签名配置：

```bash
export ANDROID_KEYSTORE_PATH=/path/to/release.jks
export ANDROID_KEYSTORE_PASSWORD=your_store_password
export ANDROID_KEY_ALIAS=your_key_alias
export ANDROID_KEY_PASSWORD=your_key_password

./gradlew assembleRelease
```

或在推送版本标签（例如 `git tag v0.1.0 && git push origin v0.1.0`）后，由 GitHub Actions 自动运行测试、签名打包并发布到 GitHub Releases。

## 开源致谢与协议

- 端侧抠图模型：[U²-Net (`u2netp`)](https://github.com/xuebinqin/U-2-Net)（Apache-2.0 License）
- 字体：[Outfit](https://github.com/Outfitio/Outfit-Fonts)（SIL Open Font License 1.1）
- 本项目基于 [MIT License](LICENSE) 开源。
