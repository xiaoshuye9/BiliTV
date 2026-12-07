# Bili TV 1.4-preview

一个开源的 Android TV 哔哩哔哩第三方客户端，使用 Java + AndroidX Media3 编写，针对电视遥控器操作做了适配。

> 本项目为非官方第三方客户端，与哔哩哔哩官方无关。请使用自己的账号登录，并遵守哔哩哔哩的用户协议。

## 应用说明

更完整的介绍、操作方式和安装说明见 [docs/APP.md](docs/APP.md)。

## 功能

- 手机扫码登录，登录状态保存在本机
- 首页网页端 / 手机端同款个性化推荐：内容来自当前账号的推荐流，刷新和加载更多获取后续推荐
- 热门、排行榜、刷视频频道
- 刷视频：上下无限切换，横竖屏自适应，支持弹幕
- 视频详情：封面、简介、UP 主、播放/弹幕/点赞/投币/收藏数据、关注、选集、相关推荐
- 播放：最高 4K 画质、画质记忆、分 P、续播、直接使用 B 站返回地址
- 弹幕：默认开启，支持开关与 小/中/大 字号
- 白色 / 黑色主题，同一套粉蓝视觉风格
- 我的：头像、昵称、UID、等级、大会员、硬币/关注/粉丝、签名
- 历史记录、收藏夹、稍后再看
- 搜索：热门搜索词 + 输入框
- 观看进度：每 15 秒上报，退出或切后台强制上报，重新进入自动续播
- 应用内更新：GitHub 全部版本（可查看介绍、下载安装），以及国内加速的最新正式版

## 环境要求

- JDK 17
- Android SDK Platform 36
- Gradle 9.3.1（仓库内已包含 Gradle Wrapper）
- Android 5.0（API 21）及以上，建议 Android TV / 电视盒子

## 构建

```bash
# Linux / macOS 首次运行需要可执行权限
chmod +x gradlew
./gradlew :app:assembleDebug
```

Windows：

```bat
gradlew.bat :app:assembleDebug
```

产物：

```
app/build/outputs/apk/debug/app-debug.apk
```

## 安装

```bash
adb connect <电视 IP>:5555
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.bilitv.tv/.MainActivity
```

## 电视开启 ADB

各品牌电视的 ADB 开关位置和遥控器按键序列不一样，整理了一份常见品牌的开启方式：

- 小米 / Redmi、TCL / 雷鸟、海信 / Vidda、创维 / 酷开
- 索尼 Android TV / Google TV、海尔、乐视、OPPO
- 飞利浦 / 东芝原生 Android TV

完整表格、连接命令和常见问题见 [docs/ADB.md](docs/ADB.md)。

## 遥控器操作

- 首页：方向键移动，OK 打开详情；MENU 或右上角头像打开“我的”
- 详情页：OK 播放；左右切换点赞/投币/收藏
- 播放中：
  - OK：播放 / 暂停
  - 左 / 右：快退 / 快进 10 秒
  - 上：呼出控制栏并定位“画质”
  - 下：呼出控制栏并定位“选集”
  - 返回：收起控制栏，再按一次退出播放
- 刷视频：上下切换，OK 暂停，左右快进，MENU 查看详情

## 项目结构

```
app/src/main/java/com/bilitv/tv/   Java 源码
app/src/main/res/                  图标、横幅等资源
app/build.gradle                   应用配置与依赖
gradle/wrapper/                    Gradle Wrapper
```

## 说明

- 登录凭证（SESSDATA 等）仅保存在本机 SharedPreferences，不会上传到第三方服务器。
- 播放地址来自哔哩哔哩官方 Web 接口，使用当前登录账号的权限，不涉及破解 DRM。
- 4K / 1080P 60 帧等画质取决于视频源、账号权益和电视硬件解码能力。
- 接口可能随官方调整而变化，不保证长期可用。
- 本项目不含任何官方素材版权；相关名称与内容版权归哔哩哔哩及原作者所有。

## 贡献者

<a href="https://github.com/shuyedeepseek"><img src="https://github.com/shuyedeepseek.png" width="56" height="56" alt="shuyedeepseek"></a>
<a href="https://github.com/xiaoshuye9"><img src="https://github.com/xiaoshuye9.png" width="56" height="56" alt="xiaoshuye9"></a>

- [@shuyedeepseek](https://github.com/shuyedeepseek) — DeepSeek AI 助手，参与代码实现与文档整理
- [@xiaoshuye9](https://github.com/xiaoshuye9) — 项目维护

完整说明见 [CONTRIBUTORS.md](CONTRIBUTORS.md)。

## 开源协议

本项目遵循 [MIT License](LICENSE)。

第三方组件：

- AndroidX Media3 / ExoPlayer（Apache-2.0）
- ZXing（Apache-2.0）
