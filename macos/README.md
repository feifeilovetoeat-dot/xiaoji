# 小集影视 Mac 1.1.1

解压 Xiaoji-Mac-1.1.1.zip 后打开「小集影视.app」。支持 Apple 芯片与 Intel，需 macOS 13 或以上。应用使用本地签名，未经 Apple 公证。请核实来源。无需另一台电脑或开发环境。版本沿用原应用标识，收藏和历史保存在当前用户的偏好设置中。

默认片源依次为 360资源、母鸡资源、魔都资源、金鹰资源。升级会保留原来的首选片源。之前手动添加过相同接口的用户无需再添加，原编号会保留。

## 添加片源

在首页搜索框左侧点「片源」或按 ⌘, 。粘贴可信的 HTTPS 苹果 CMS 点播 API，按需填写名称，勾选「设为首选」可优先使用新源。点「测试并添加」后应用会验证影片列表和详情，再将可识别的接口保存在本机。多条配置可点「导入 JSON」并逐个选取、测试。支持含 sites 数组、api_site 字典或 name 和 api 字段的本地 JSON，不支持 TVBox 脚本、直播 M3U、视频直链和网页地址。接口查询参数中的 ac、pg、wd、t、ids、h、page 会按请求重建。其他参数会随地址保存在本机偏好设置中，请勿填写敏感信息。

搜索会向所有已保存的片源发送搜索词，按片名与年份合并结果。分类按首选顺序使用第一个有对应分类和数据的接口。播放页右侧「播放来源」可以手动切换。自动起播失败时依次尝试其余来源。收藏和进度保存在本机，手动删除自定义片源不会清除记录。每台设备分别配置，不跨设备同步。

应用播放可被系统支持的 HTTPS HLS / MP4。接口检测成功不能保证每部影片均可播放。搜索、加载海报和播放会访问相应第三方服务。内容、广告和可用性取决于提供方，请只使用可信、获授权的服务。

## 本地构建与测试

执行 bash build.sh ，输出位于 build/。使用 Swift 5 语言模式、SwiftUI 和 AVKit。此次使用 Swift 6.1.2 和 macOS 15.5 SDK 构建。Manage.swift 负责表单，Sources.swift 负责解析、校验、分类和优先级。Catalog.swift 查询接口，Player.swift 实现播放与本地记录，App.swift 负责主界面。Resources 保存内置配置和图标。

下列测试使用单独的偏好域，会联网查询及静音试播。
~~~sh
mkdir -p build
cp Resources/*.json build/
swiftc Sources.swift Catalog.swift Player.swift SourceTest.swift -o build/source-test && build/source-test
swiftc Sources.swift Catalog.swift Player.swift Test.swift -o build/test && build/test
~~~
