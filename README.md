<p align="center"><img src="shared/android/res/drawable-nodpi/calico.png" width="104" alt="小集"></p>

# 小集影视

Mac、手机和电视分别发布。请登录有仓库访问权限的 GitHub 账号，在对应版本的 **Assets** 中选择 Mac 应用 ZIP 或 Android APK。

| 平台 | 下载 | 操作说明 |
| --- | --- | --- |
| Android 电视 / 盒子，7.0 起 | [Xiaoji-TV-1.0.2.apk](https://github.com/feifeilovetoeat-dot/xiaoji/releases/tag/tv-v1.0.2) | [遥控器、野草助手安装](tv/) |
| Android 手机，8.0 起 | [Xiaoji-Mobile-0.3.3.apk](https://github.com/feifeilovetoeat-dot/xiaoji/releases/tag/mobile-v0.3.3) | [触控操作、添加片源](mobile/) |
| macOS 13 起，Apple 芯片 / Intel | [Xiaoji-Mac-1.1.0.zip](https://github.com/feifeilovetoeat-dot/xiaoji/releases/tag/mac-v1.1.0) | [安装、添加片源和导入 JSON](macos/) |
| 网页 | 尚未发布 | [预留目录](web/) |

电视版可以独立联网使用。在搜索框按确认键打开内置拼音键盘。按方向键移动焦点，按确认播放或暂停，播放时按下打开选集和换源菜单。各端的收藏、片源设置和播放进度分别保存在各自设备上。

正式版不包含视频文件。搜索、获取海报和播放会访问第三方服务，相关服务会收到相应请求和搜索词。请使用可信且有权访问的片源，内容和可用性取决于服务提供方。

## 项目结构

- [macos](macos/) 包含 Mac 应用、片源管理、测试和通用安装包构建脚本。
- [mobile](mobile/) 负责手机界面和触控播放。
- [tv](tv/) 负责横屏界面、遥控器焦点和电视桌面入口。
- [shared/android](shared/android/) 包含两端共用的片源管理、影片数据、默认配置、图标和构建配置。
- [shared/brand](shared/brand/) 保存小集的矢量图标。
- [web](web/) 预留给网页客户端，当前不参与 Android 构建。

## 本地开发

Mac 版在 macOS 上安装 Xcode 命令行工具后运行 `bash macos/build.sh`，产物保存在 `macos/build/`。详见 [Mac 版说明](macos/)。

### Android

准备 JDK 17 或兼容版本、Android SDK Platform 36，配置 ANDROID_HOME 或在本地 local.properties 中指定 sdk.dir。在仓库根目录执行以下命令，单独构建某个平台时可以只保留对应任务。

~~~sh
./gradlew :mobile:assembleDebug :tv:assembleDebug
./gradlew :mobile:lintRelease :tv:lintRelease
./gradlew :mobile:testReleaseUnitTest :mobile:testEdgeUnitTest
~~~

调试包在各模块的 build/outputs/apk/debug/ 下。运行下列命令可测试片源添加、去重、持久化和查询。测试需要网络，会查询第三方接口。默认使用 macOS 上 Android Studio 自带的 layoutlib.jar，也可通过 LAYOUTLIB_JAR 指定路径。

~~~sh
bash tools/source-test/check.sh
~~~

## 版本发布

当前手动发布。Mac 版使用 `mac-v版本号` 标签，在对应的 GitHub Release 附上通用应用 ZIP 和独立源码 ZIP。

### Android

1. 在对应模块的 build.gradle 中更新 versionCode 和 versionName。
2. 本地签名使用 ~/.android/xiaoji/ 下的 preview.p12 和 preview.pass，密钥别名为 xiaoji。密钥和密码请单独备份。缺少文件时 release 构建产出未签名包。覆盖安装需要保持应用 ID 和签名一致。
3. 按需运行 `./gradlew :tv:assembleRelease` 或 `./gradlew :mobile:assembleRelease`。用 Android SDK 的 apksigner verify 验证各模块 build/outputs/apk/release/ 下的 APK。
4. 分别使用 `tv-v版本号`、`mobile-v版本号` 发布到 [GitHub Releases](https://github.com/feifeilovetoeat-dot/xiaoji/releases)，仅在对应版本下附上该平台的签名包，并更新上方的下载链接。
