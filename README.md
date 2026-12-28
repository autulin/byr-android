# BYR — 北邮人论坛 Android 客户端

一款面向 **北邮人论坛（`bbs.byr.cn` / nForum）** 的原生 Android 客户端，基于 **Kotlin**、**Jetpack Compose** 与 **Material Design 3** 构建。注重阅读排版与浏览流畅度，支持自定义频道、触底自动翻页、引用卡片化解析、链接直达、离线缓存以及服务端账号数据同步。

---

## 界面预览

| 首页探索（暗色模式） | 帖子详情与引用卡片 | 自定义首页频道 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/explore_dark.png" width="240" alt="首页探索" /> | <img src="docs/screenshots/topic_detail_dark.png" width="240" alt="帖子详情与引用卡片" /> | <img src="docs/screenshots/customize_tabs_dark.png" width="240" alt="自定义首页频道" /> |

| 全分区版块导航 | 站内消息中心 | 个人中心（浅色主题） |
| :---: | :---: | :---: |
| <img src="docs/screenshots/nodes_dark.png" width="240" alt="全分区版块导航" /> | <img src="docs/screenshots/messages_dark.png" width="240" alt="站内消息中心" /> | <img src="docs/screenshots/profile_light.png" width="240" alt="个人中心与浅色主题" /> |

---

## 核心特点

### 1. 自定义首页频道与热门榜单
- **多维度榜单**：内置全站**十大**、官网**近期热点活动**、**收藏版块**聚合以及多个热门社区版面（谈天说地、情感天空、求职广场、职场人生、招聘信息、考研专版、二手市场、贴图秀、缘来如此等）。
- **自由配置频道**：点击首页标签栏右侧的调节图标，即可自由隐藏/添加频道、调整显示先后顺序，或一键恢复默认配置，本地持久保存。
- **沉浸式滚动**：列表向下滑动时自动收起顶栏与发帖悬浮按钮，留出更大阅读空间。

### 2. 深度阅读与顺滑交互
- **自动加载下一页**：浏览长帖及版面列表滑动至底部时自动拉取下一页内容，无需手动翻页。
- **引用回复独立卡片**：自动解析论坛 `【 在 xxx 的大作中提到: 】` 格式，将原文引用与当前回复分离展示，阅读层次更清晰。
- **楼层排序与筛选**：支持按**顺序 / 倒序 / 热门点赞**排序以及**仅看楼主**，清晰标注楼主身份与热门评论。
- **图片浏览与净化**：完整支持正文图与帖子附件图，自动过滤签名档外链与系统小表情杂图；点击进入全屏看图，支持双指缩放与多图左右滑动切换。
- **完整互动能力**：支持主帖及楼层点赞、引用回复、收藏帖子，以及在指定版面发布新主题。

### 3. 外部链接直达（Deep Link）
- 支持直接点击 `https://bbs.byr.cn/...` 与 `https://m.byr.cn/...` 的帖子、版面或用户主页链接（兼容 `#!` 路由格式）唤起本应用并跳转至对应页面。

### 4. 全部分区导航与服务端同步
- **全分区版块索引**：涵盖北邮人论坛全部分区目录与关键词筛选，快速定位目标版面。
- **收藏实时同步**：版面收藏与取消收藏实时同步至 `bbs.byr.cn` 服务端，同时支持查看个人收藏主题与本地缓存。

### 5. 站内消息与个人中心
- **消息中心**：对接服务端「回复我的」、「@我的」与「站内信」，支持一键标记已读、快捷回复站内信，以及在任意用户主页查看资料、最近主题或发起站内信。
- **持久会话登录**：通过应用内 WebView 登录 `bbs.byr.cn`（适配校园网及外网接入），持久保存并自动恢复 Cookie 会话；遇到需登录页面时直接引导前往网页登录并在返回后自动刷新。
- **个性化阅读设置**：支持 **Material You 动态取色**、浅色 / 深色 / **AMOLED 纯黑**主题、正文阅读字号调节、本地浏览历史记录与离线缓存管理。
- **多形态适配**：基于窗口尺寸自动在底部导航栏（手机）与侧边导航栏（平板 / 折叠屏）之间切换。

---

## 技术栈与架构

- **语言与 UI**：Kotlin、Jetpack Compose、Material Design 3、Navigation Compose（`@Serializable` 类型安全路由）
- **应用架构**：MVVM + 单向数据流（`ViewModel` + `StateFlow`）+ 轻量 `AppContainer` 依赖注入
- **网络与解析**：OkHttp + 持久化 `CookieJar` + Jsoup（自动识别 GB18030 / UTF-8 编码，解析 nForum HTML / JSON / RSS）
- **本地存储**：Room Database（帖子/回复/版块缓存与浏览历史）+ Jetpack DataStore（主题、字号、自定义频道与会话状态）
- **图片加载**：Coil
- **测试与 CI**：JUnit 4、Robolectric、GitHub Actions

### 项目目录概览

```text
app/src/main/java/com/example/
├── data/
│   ├── local/        # Room 数据库、DAO 与 DataStore 偏好设置
│   ├── model/        # 领域模型（帖子、回复、版块、消息、会话、自定义频道等）
│   ├── network/      # OkHttp 客户端、持久化 CookieJar 与 BYR HTML/RSS 解析器
│   └── repository/   # 认证与社区数据仓库
├── di/               # AppContainer 手动依赖装配
└── ui/
    ├── auth/         # 内置 WebView 登录与会话校验
    ├── components/   # 共享组件、图标集与滚动显隐行为
    ├── compose/      # 发布新主题页
    ├── favorites/    # 我的收藏页
    ├── feed/         # 首页探索与自定义频道管理面板
    ├── member/       # 用户主页与发信弹窗
    ├── messages/     # 回复/@我/站内信消息中心
    ├── navigation/   # 类型安全路由与 Deep Link 解析
    ├── nodes/        # 全分区版块导航与版面主题列表
    ├── profile/      # 个人中心、阅读设置与浏览历史
    ├── theme/        # Material 3 色彩、字体与主题配置
    └── topic/        # 帖子详情、自动分页、引用卡片与全屏看图
```

---

## 本地构建与测试

### 环境要求
- JDK 21
- Android SDK（`compileSdk 36` / `minSdk 24`）

### 常用命令

```bash
# 运行单元测试与 HTML 解析器测试
./gradlew :app:testDebugUnitTest

# 构建 Debug APK
./gradlew :app:assembleDebug
```

### GitHub Actions 自动发布 Release APK

项目已配置 `.github/workflows/android-release.yml`，推送至 `main` 分支或打 `v*` 标签时会自动运行单元测试、构建经过 R8 混淆与资源压缩的 Release APK 并发布到 GitHub Releases。

- **零配置开箱可用**：未配置 Secrets 时，Workflow 会自动使用仓库内置的默认签名密钥进行一致签名，直接产出可覆盖安装的 Release APK。
- **自定义私密签名（可选）**：如需使用自己的发布证书签名，请在仓库的 `Settings -> Secrets and variables -> Actions` 中配置以下 Secrets（密钥别名需为 `upload`）：
  - `KEYSTORE_BASE64`：发布签名 keystore 文件的 Base64 编码
  - `STORE_PASSWORD`：Keystore 密码
  - `KEY_PASSWORD`：Key 密码

---

## 免责声明

本项目为非官方的北邮人论坛第三方开源客户端，与北邮人论坛官方无直接隶属关系。应用内展示的所有帖子、图片及用户信息版权均归北邮人论坛及原作者所有，使用时请遵守论坛社区规范。
