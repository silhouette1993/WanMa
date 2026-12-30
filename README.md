# 玩吗 · WanMa

把家里的 SMB 游戏库映射为 Android 掌机上的只读目录，让支持本地目录的前端也能扫描和加载游戏。常玩的游戏下载到机身或存储卡，离线也能玩。

![玩吗双屏示意，上屏显示连接状态，下屏勾选 GB 和 PS2 刷新平台](https://raw.githubusercontent.com/silhouette1993/WanMa/0fb24f159efc9f9f3fb39f3e4ad6ace826671b56/docs/dual-screen.png)

**2.0.0 · 通用标准版 · 216**　[下载 APK](https://github.com/silhouette1993/WanMa/releases/download/v2.0.0/WanMa-2.0.0-216.apk)　[使用说明](USAGE.md)　[预告片 · 无旁白](https://github.com/silhouette1993/WanMa/releases/download/v2.0.0/WanMa-2.0.0-Trailer.mp4)　[所有附件](https://github.com/silhouette1993/WanMa/releases/tag/v2.0.0)

> **内置皎月连组件的版本将在取得官方授权后发布。** 当前公开版不含该组件。在家可通过局域网直连。在外使用皎月连时，请先在家里的电脑或 NAS 安装服务端，在掌机上安装客户端，连上主机后再打开「玩吗」。

| 场景 | 用法 |
| --- | --- |
| 在家 | 连接 NAS 或电脑的 SMB 文件夹，点选共享和各平台所在目录 |
| 在外 | 先用独立客户端连回家，再通过组网地址访问共享 |
| 给前端使用 | 在支持 Root 和 FUSE 的设备上运行本机生成的 nas.sh，前端添加内部存储里的 WanMa |
| 不使用 Root | 浏览、下载，或交给支持 Android 内容链接的模拟器直接读取 |

## 第一次上手

1. 开启家庭文件共享，用只读账号登录，进入能看到各平台的文件夹。
2. 要映射目录时，选「选这里，生成启动脚本」。每次开机先连好网络，再用系统的 Root 脚本入口运行一次当前 nas.sh。
3. 前端首次扫描 `内部存储/WanMa`。存档请放在可写的本机目录。游戏变化后，勾选对应平台刷新，再让前端复扫。

目录映射依赖具体设备的存储布局。请先看[安装和排查说明](USAGE.md)。未逐一验证所有前端、Windows 远程共享及不同设备的外部 VPN 路由。

## 致谢与版本区别

感谢[皎月连](https://www.natpierce.cn/)提供远程组网能力。**个人自用版曾内置并使用皎月连组件。此次公开的通用标准版提供独立客户端入口，不包含其专有运行库。** 局域网直连可直接使用。远程连接请另行安装官方客户端。

本项目由社区独立开发，不代表皎月连官方。感谢 rclone、SMBJ 和其他开源项目。详见[第三方声明](THIRD_PARTY.md)。

## 正在尝试

百度网盘、夸克网盘等接入和游戏加载提速仍在尝试推进。当前版本暂不支持网盘，尚无确定上线时间。

## 开发者

[构建与重新链接](BUILD.md) · [隐私与安全](SECURITY.md) · [MIT 许可](LICENSE)

自有代码 © 2026 WanMa contributors。第三方组件保留各自许可。项目不提供游戏、BIOS、登录账号或预设的 NAS 配置。
