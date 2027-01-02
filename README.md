# HTML 阅读器

面向折叠屏的本地 HTML 文档阅读器，基于 **Kotlin + Jetpack Compose + WebView**，采用深绿主色、圆角文档图标与 Apple 式的克制排版。

把存放 HTML 报告的文件夹授权给应用，即可离线阅读：书库管理、双栏大纲、按章节记忆进度、四色高亮笔记与个人感悟、正文搜索、深色与护眼主题。

## 界面预览

| 书库（折叠屏内屏） | 书库（手机） |
| --- | --- |
| ![书库-折叠屏](docs/screenshots/library-fold.png) | ![书库-手机](docs/screenshots/library-phone.png) |

| 阅读（双栏大纲） | 阅读（手机单栏） |
| --- | --- |
| ![阅读-双栏](docs/screenshots/reader-fold.png) | ![阅读-手机](docs/screenshots/reader-phone.png) |

| 文件列表视图（折叠屏内屏） | 文件列表视图（手机） |
| --- | --- |
| ![文件列表-折叠屏](docs/screenshots/library-list-fold.png) | ![文件列表-手机](docs/screenshots/library-list-phone.png) |

| 笔记（折叠屏展开：左文档右笔记） | 笔记（手机列表） | 笔记详情（手机） |
| --- | --- | --- |
| ![笔记-折叠屏](docs/screenshots/annotations-fold.png) | ![笔记列表-手机](docs/screenshots/annotations-list-phone.png) | ![笔记详情-手机](docs/screenshots/annotations-detail-phone.png) |

| 正文搜索 | 选区与笔记 |
| --- | --- |
| ![正文搜索](docs/screenshots/search.png) | ![选区与笔记](docs/screenshots/selection.png) |

![深色主题](docs/screenshots/dark.png)

> 截图由 Paparazzi 离屏渲染应用内的真实 Compose 组件生成；正文区由 WebView 承载，离屏环境无法运行 WebView，图中正文为示例排版。

## 功能

### 书库

- SAF 选择文件夹（申请持久读写权限；若系统只授予读权限仍可正常阅读，删除时会提示重新授权），递归扫描 `.html` / `.htm`，自动读取 `<title>` 作为标题
- 视图切换（持久化记忆）：
  - **图标视图**：封面图标栅格（手机两列、折叠屏内屏多列）+ 立体「继续阅读」卡
  - **文件列表视图**：面向文件管理，显示完整文件名、所在目录、大小、修改日期、进度与笔记数，每行带快捷分享、删除和更多按钮
- 按标题、文件名或路径搜索；「继续阅读」卡片直达上次位置
- 排序：最近阅读 / 按名称（中文按拼音），选择持久化
- 清理失效记录：文档被删除或更换目录后，一键清掉遗留的进度与笔记
- 单篇管理：长按卡片或点「⋮」菜单，可「从头开始读」（清进度留笔记）、「清除该篇笔记」（二次确认）或查看文件详情
- 删除文件：文件列表行内直接提供删除按钮，图标视图长按 /「⋮」菜单也可删除；二次确认后从原存储位置删除选中的 HTML 原文件，并同步清理其进度与笔记（不自动删除同名 `_files` 目录，避免误删共享资源）
- 分享文件：列表行分享按钮直接调起系统分享面板；长按 /「⋮」菜单提供「分享到微信」直发入口（检测到已安装微信时显示）与「通过其他应用分享」。文件先复制到私有缓存并通过 `FileProvider` 授权，以原文件名、二进制附件形式发送，避免微信把 `text/html` 当网页处理或读不到原始 SAF URI
- 数据备份与恢复：「更多」菜单可把全部阅读进度与笔记导出为 JSON，也可从备份恢复；恢复采用非破坏性合并（进度按时间取新、笔记去重追加），不会覆盖删除本地已有数据
- 「更多」菜单里可随时更换书库文件夹
- 顶部胶囊分段「书库 / 笔记」在书库与笔记两个页面间切换，切换时保留各自的搜索词、选中项与滚动位置

### 阅读

- `WebViewAssetLoader` 把本地文档目录映射为同源 `https` 地址，文档里的相对路径、图片、字体、`localStorage` 均正常工作；跨文档 HTML 链接直接切换阅读并各自归属进度，非 HTML 附件给出提示；外部链接弹确认框后交给浏览器/对应应用打开
- 折叠 / 展开只调整布局，不重建 WebView，滚动位置与注入状态不丢失
- 宽屏（≥ 720dp）双栏：左侧大纲 + 右侧正文；手机端大纲收进底部弹层
- 注入脚本提取 h1–h5 生成大纲，滚动时实时高亮当前章节，点击跳转；动态插入的标题与表格会自动补抓
- 顶栏下沿显示整篇阅读进度细条
- 进度按「章节 id + 章节内百分比」保存，折叠改变版面宽度也不会错位；写入节流 2.5s，退出时补写
- 字号 80%–160% 可调并持久化
- 阅读主题：跟随系统 / 浅色 / 深色 / 护眼（深色与护眼通过整页滤镜实现，兼容任意 HTML 排版）
- 跳转历史：大纲或笔记跳转后可点底部悬浮的「回到上一位置」逐层退回原阅读位置
- ColorOS「亚克力薄片 + 暖色光影」风格自适应应用图标：深翡翠渐变底、暖琥珀光晕、三层半透明磨砂书页与琥珀书签，含 Android 13+ 单色主题图标

### 笔记

- 长按选中正文，弹出四色取色条；可即时高亮或添加感悟
- 定位采用 text quote anchor（引文 + 前后文 + 起始偏移），文档小改版后仍能定位
- 高亮用 CSS Custom Highlight API 绘制，不改 DOM，不影响复制与链接
- 笔记列表点击跳转回原文（不弹编辑框挡正文），点右侧按钮独立编辑颜色与感悟、删除需二次确认
- 支持「存为 .md」保存 Markdown 文件到任意位置，或直接调起系统分享

### 笔记页（1.3 新增）

- 按文档聚合展示所有笔记的原文与个人感悟：文档内按原文位置排序，文档间按最近一条笔记时间倒序
- 适配折叠屏：折叠态先看文档列表（标题、文档图标、笔记/感悟数、最新一句摘要），点入看该篇笔记；展开态（≥ 720dp）变为左文档列表、右笔记卡片的主从双栏，选中项与筛选状态在折叠/展开间保持
- 笔记卡片：荧光笔淡底与色条还原原文颜色，下方是独立的中性「感悟」卡片；长原文或感悟支持展开/收起；无感悟的笔记可直接「写感悟」
- 卡片操作：「查看原文」跳到阅读页并定位到该条笔记（短暂闪烁提示，返回后回到笔记页）；「⋮」菜单可编辑感悟、更换颜色、删除笔记（二次确认）
- 搜索：跨文档同时匹配原文与感悟，结果扁平展示并带所属文档标签
- 文档内筛选：「全部 / 有感悟 / 四色圆点」组合筛选，空文档与空笔记有独立空状态

### 文档内搜索（1.0 新增）

- 顶栏搜索按钮唤起，自动聚焦并弹出键盘
- 命中高亮区分当前项（橙色）与其余项（黄色），`2/4` 显示位置，↑/↓ 或键盘搜索键循环翻页
- 每次最多保留 500 个命中，避免单字符搜索卡顿

## 技术栈

| 项 | 选型 |
| --- | --- |
| 语言 | Kotlin 2.0.21 |
| UI | Jetpack Compose + Material 3（Compose BOM 2024.12.01） |
| 构建 | Android Gradle Plugin 8.7.3，`minSdk 30` / `targetSdk 35` |
| 文档渲染 | WebView + `WebViewAssetLoader` |
| 存储 | Room（进度、笔记）+ SharedPreferences（设置） |
| 注入样式/脚本 | `reader.css`、`outline.js`、`annotate.js`、`search.js` |
| 截图测试 | Paparazzi 1.3.5（无需模拟器） |

## 项目结构

```
app/src/main/
├── java/com/example/htmlreader/
│   ├── MainActivity.kt        入口、书库/笔记/阅读页面切换、主题外壳
│   ├── LibraryScreen.kt       书库：顶部双页签、图标/列表视图切换、分享删除、搜索排序、菜单弹层
│   ├── AnnotationScreen.kt    笔记页：按文档聚合笔记、折叠/展开双形态、搜索筛选与编辑
│   ├── AppIcons.kt            栅格、列表、微信等补充矢量小图标
│   ├── ReaderScreen.kt        阅读页：WebView 宿主、大纲、搜索栏、笔记 UI
│   ├── ReaderViewModel.kt     扫描、视图偏好、全部笔记流、文件删除/分享准备、进度与备份
│   ├── ReaderModel.kt         数据模型、阅读主题、排序/视图/顶层页面枚举
│   ├── DocScanner.kt          SAF 递归扫描、标题与文件元数据读取
│   ├── DocFileActions.kt      SAF 原文件安全删除、分享副本暂存与微信直发
│   ├── ShareFileProvider.kt   固定二进制附件 MIME 的 FileProvider
│   ├── TreePathHandler.kt     本地目录 → WebViewAssetLoader 映射
│   ├── data/ReaderDatabase.kt Room 数据库与 DAO
│   └── data/BackupCodec.kt    备份 JSON 编解码与合并规则
├── assets/inject/
│   ├── reader.css             排版兜底、高亮样式、主题滤镜
│   ├── outline.js             大纲提取、位置上报、主题切换
│   ├── annotate.js            笔记定位与绘制
│   └── search.js              文档内搜索
app/src/test/java/com/example/htmlreader/Screenshots.kt
                               Paparazzi 截图用例（生成 docs/screenshots）
```

## 构建

需要 JDK 17 与 Android SDK（platform 35）。

```bash
./gradlew assembleDebug
```

产物位于 `app/build/outputs/apk/debug/app-debug.apk`。

签名配置（`reader.jks` 与 `keystore.properties` 均已在 `.gitignore` 中排除）：

- 正式打包优先读取项目根目录（或 `app/` 下）的 `keystore.properties`，可参考 `keystore.properties.example` 模板填写 `storeFile`、`storePassword`、`keyAlias`、`keyPassword`
- 没有 `keystore.properties` 时回落到本地开发签名库 `app/reader.jks`（密码 `readerdev`），再不存在则用默认 debug 签名

```bash
./gradlew assembleRelease   # 产物：app/build/outputs/apk/release/app-release.apk
```

重新生成 README 截图（不需要模拟器）：

```bash
./gradlew :app:recordPaparazziDebug
```

## 已知限制

- 正文由 WebView 渲染，仅支持 HTML；PDF、Word 等格式不支持
- 搜索按文本节点拼接后的内容匹配，被标签拆开的词（如 `<b>foo</b>bar` 拼成 `foobar`）搜不到
- 深色主题采用整页滤镜反色，亮黄色笔记在深色下会偏暗褐
- 手机窄屏时大纲收进底部弹层，不并排显示
- 删除原文件依赖 SAF 提供方支持删除且目录已授予写权限；部分网盘或只读目录不支持删除。同名 `_files` 目录需自行确认是否仍被其他文档引用
- 笔记页只展示当前书库中仍存在的文档；文档被删除或搬走后遗留的孤立笔记不会显示，可在书库「更多 → 清理失效记录」中清理
- 笔记卡片暂不显示所属章节，只显示笔记日期；如需要可在创建笔记时额外落库章节标题

## 版本

当前版本 **1.4**（`versionName "1.4"`，`versionCode 14`）。

已编译安装包放在仓库 `dist/` 目录：`dist/HTML-Reader-1.4-release.apk`（正式签名）与 `dist/HTML-Reader-1.4-debug.apk`。
