# 红果短剧 Android 客户端 (Hongguo Player)

基于 Jetpack Compose + Media3 ExoPlayer 打造的轻量级竖屏短剧播放器，配套自建 `hongguo-web` 服务端使用。支持硬解播放、多设备云端同步、离线剧集缓存以及内置 WireGuard / 智能分流网络访问。

## 核心特性

- **竖屏沉浸式短剧播放**：仿抖音上下滑动切换剧集，支持横向进度条拖拽、双击收藏、长按左右边缘 `2.0x` 倍速播放、长按中间弹出功能菜单。
- **倍速与定时关闭**：右侧操作栏支持多档倍速切换（`0.5x` ~ `3.0x`）与 `1-30` 分钟倒计时自动关闭 App。
- **剧集离线缓存**：选集菜单支持单集或全集缓存 MP4 至本地存储，断网情况下仍可离线观看；已播放集数以绿色高亮标记。
- **多设备云端同步**：登录/注册服务端账号后，浏览记录与我的收藏自动双向同步至服务端，跨设备无缝续播。
- **内置 WireGuard 与智能分流**：设置页集成 WireGuard 隧道，支持「内网直连优先、外网自动切换 WireGuard 或 FN Connect」智能分流模式，并支持一键粘贴 `.conf` 配置导入。
- **安全与隐私**：源码仓库已移除所有默认服务器 IP、访问令牌（TOKEN）与个人域名，首次使用请在「设置 -> 服务器连接设置」中填入自建服务端地址与 TOKEN。

## 自动构建 APK（GitHub Actions）

本仓库已配置 `.github/workflows/build-apk.yml`：
1. 每次推送代码到 `main` 分支或手动触发 `workflow_dispatch`，GitHub Actions 会自动使用 JDK 17 + Android SDK 34 + Gradle 8.7 编译 `assembleDebug` APK，并在 Actions 构建产物的 **Artifacts (`hongguo-player-apk`)** 中提供下载。
2. 推送版本标签（如 `git tag v4.0.1 && git push origin v4.0.1`）时，会自动创建对应的 **GitHub Release** 并附上 APK 安装包。

## 本地使用配置

1. 安装编译生成的 APK 后，打开 **「设置」→「服务器连接设置」**。
2. 填写你的服务端地址（如 `http://192.168.1.100`）、端口（默认 `8787`）与访问密码（`TOKEN`），点击「测试连接」并「保存并生效」。
3. （可选）如需外网访问，进入 **「设置」→「代理与网络模式」** 开启代理模式并配置 WireGuard 节点参数。
4. （可选）在 **「设置」→「多设备云同步」** 登录或注册账号，即可跨设备同步观看历史与收藏。

## 版本更新细则

完整版本更新日志请参阅 [CHANGELOG.md](./CHANGELOG.md)。
