# HTML 阅读器

面向折叠屏的本地 HTML 文档阅读器，基于 **Kotlin + Jetpack Compose + WebView**，采用深绿主色与 Apple Books 式的纸面书封质感。

把存放 HTML 报告的文件夹授权给应用，即可离线阅读：书库管理、双栏大纲、按章节记忆进度、四色高亮标注、正文搜索、深色与护眼主题。

## 界面预览

| 书库（折叠屏内屏） | 书库（手机） |
| --- | --- |
| ![书库-折叠屏](docs/screenshots/library-fold.png) | ![书库-手机](docs/screenshots/library-phone.png) |

| 阅读（双栏大纲） | 阅读（手机单栏） |
| --- | --- |
| ![阅读-双栏](docs/screenshots/reader-fold.png) | ![阅读-手机](docs/screenshots/reader-phone.png) |

| 正文搜索 | 选区与标注 |
| --- | --- |
| ![正文搜索](docs/screenshots/search.png) | ![选区与标注](docs/screenshots/selection.png) |

![深色主题](docs/screenshots/dark.png)

> 截图由 Paparazzi 离屏渲染应用内的真实 Compose 组件生成；正文区由 WebView 承载，离屏环境无法运行 WebView，图中正文为示例排版。

## 功能

### 书库

- SAF 选择文件夹（授予持久读权限，重启后仍可读），递归扫描 `.html` / `.htm`，自动读取 `<title>` 作为标题
- 自适应栅格：折叠屏内屏双列，手机单列；卡片配同色系书封缩略图与立体「继续阅读」卡
- 按标题或路径搜索；「继续阅读」卡片直达上次位置
- 卡片展示阅读进度、当前章节与标注数
- 排序：最近阅读 / 按名称（中文按拼音），选择持久化
- 清理失效记录：文档被删除或更换目录后，一键清掉遗留的进度与标注
- 单篇管理：长按卡片或点卡片右上角菜单，可「从头开始读」（清进度留标注）、「清除该篇标注」（二次确认）或查看文件详情
- 数据备份与恢复：「更多」菜单可把全部阅读进度与标注导出为 JSON，也可从备份恢复；恢复采用非破坏性合并（进度按时间取新、标注去重追加），不会覆盖删除本地已有数据
- 「更多」菜单里可随时更换书库文件夹

### 阅读

- `WebViewAssetLoader` 把本地文档目录映射为同源 `https` 地址，文档里的相对路径、图片、字体、`localStorage` 均正常工作；跨文档 HTML 链接直接切换阅读并各自归属进度，非 HTML 附件给出提示；外部链接弹确认框后交给浏览器/对应应用打开
- 折叠 / 展开只调整布局，不重建 WebView，滚动位置与注入状态不丢失
- 宽屏（≥ 720dp）双栏：左侧大纲 + 右侧正文；手机端大纲收进底部弹层
- 注入脚本提取 h1–h5 生成大纲，滚动时实时高亮当前章节，点击跳转；动态插入的标题与表格会自动补抓
- 顶栏下沿显示整篇阅读进度细条
- 进度按「章节 id + 章节内百分比」保存，折叠改变版面宽度也不会错位；写入节流 2.5s，退出时补写
- 字号 80%–160% 可调并持久化
- 阅读主题：跟随系统 / 浅色 / 深色 / 护眼（深色与护眼通过整页滤镜实现，兼容任意 HTML 排版）
- 跳转历史：大纲或标注跳转后可点底部悬浮的「回到上一位置」逐层退回原阅读位置
- 自适应应用图标（含 Android 13+ 单色主题图标）

### 标注

- 长按选中正文，弹出四色取色条；可即时高亮或添加笔记
- 定位采用 text quote anchor（引文 + 前后文 + 起始偏移），文档小改版后仍能定位
- 高亮用 CSS Custom Highlight API 绘制，不改 DOM，不影响复制与链接
- 标注列表点击跳转回原文（不弹编辑框挡正文），点右侧按钮独立编辑颜色与笔记、删除需二次确认
- 支持「存为 .md」保存 Markdown 文件到任意位置，或直接调起系统分享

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
| 存储 | Room（进度、标注）+ SharedPreferences（设置） |
| 注入样式/脚本 | `reader.css`、`outline.js`、`annotate.js`、`search.js` |
| 截图测试 | Paparazzi 1.3.5（无需模拟器） |

## 项目结构

```
app/src/main/
├── java/com/example/htmlreader/
│   ├── MainActivity.kt        入口、页面切换、主题外壳
│   ├── LibraryScreen.kt       书库：搜索、排序、卡片、菜单
│   ├── ReaderScreen.kt        阅读页：WebView 宿主、大纲、搜索栏、标注 UI
│   ├── ReaderViewModel.kt     扫描、进度、标注、设置、清理
│   ├── ReaderModel.kt         数据模型、阅读主题、排序枚举
│   ├── DocScanner.kt          SAF 递归扫描与标题提取
│   ├── TreePathHandler.kt     本地目录 → WebViewAssetLoader 映射
│   ├── data/ReaderDatabase.kt Room 数据库与 DAO
│   └── data/BackupCodec.kt    备份 JSON 编解码与合并规则
├── assets/inject/
│   ├── reader.css             排版兜底、高亮样式、主题滤镜
│   ├── outline.js             大纲提取、位置上报、主题切换
│   ├── annotate.js            标注定位与绘制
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
- 深色主题采用整页滤镜反色，亮黄色标注在深色下会偏暗褐
- 手机窄屏时大纲收进底部弹层，不并排显示

## 版本

当前版本 **1.1**（`versionName "1.1"`，`versionCode 11`）。
