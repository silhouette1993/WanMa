# 标准版源码构建

本流程从源码生成未签名的标准版 APK。它保留外部连接客户端的启动入口。构建不需要厂商私有库、原 APK、设备账号、旧签名或已经编译的 DEX。

## 环境

- Python 3.11 或更高版本，只用标准库。
- JDK 17，保证 `java`、`javac`、`jar` 在 PATH 中。
- Android SDK Platform 36 和 Build Tools 36.0.0。可用 Android Studio SDK Manager 安装，也可执行 `sdkmanager "platforms;android-36" "build-tools;36.0.0"`。设置 `ANDROID_HOME` 或通过 `--sdk` 传入本机 SDK 根目录。
- Go 1.27.5，保证 `go` 在 PATH 中。构建使用本机工具链，禁用 CGO，不需要 NDK。

## 构建

从源码根目录执行。默认禁止脚本下载依赖。空缓存的首次构建可显式允许下载。

```text
python build_public.py --fetch
```

产物写入 `out/standard-unsigned.apk`。已有同名文件时，指定新文件名。再次构建可使用已经填充的缓存离线运行。

```text
python build_public.py --output out/standard-rebuilt.apk
```

`--cache` 可指定独立依赖缓存，默认是项目目录下的 `.build-cache`。Windows 路径过长时可使用短路径。Go 模块使用本机 Go 模块缓存。完全离线构建需要同时预置锁定文件和已验证的 Go 模块。脚本会校验依赖摘要、DEX 重名和 APK 对齐。未签名文件需用自己的签名在本地签署后才能安装。不同签名不能直接覆盖同包名应用。

## 依赖来源和处理

`dependencies.lock.json` 记录了 Maven Central 与 Go 模块代理的具体 URL、版本和 SHA-256。摘要来自离线构建使用的本地依赖，联网获取时不匹配会立即中止。

| 用途 | 输入 | 处理 |
| --- | --- | --- |
| 网络共享 | SMBJ 0.13.0、asn-one 0.6.0、bcprov-jdk18on 1.75、mbassador 1.3.0、slf4j-api 2.0.9 | D8 使用 API 26 基线生成第二个 DEX |
| 共享枚举 | Rapid7 dcerpc 0.12.13、commons-io 2.18.0、commons-lang3 3.18.0、Guava 33.4.8-android、failureaccess 1.0.3 | 仅以 ShareList204 为入口运行 R8，保留枚举方法和泛型签名，生成第三个 DEX |
| 本地只读挂载 | rclone v1.76.0 模块源码及该版本的 go.mod、go.sum | 从原始模块 ZIP 展开到临时目录。对挂载选项、连接拨号和缓存文件句柄做限定修改，再加入本项目的缓存与路由代码 |
| 工具架构 | Go android/arm64 和 linux/amd64 | 分别面向 ARM64 设备和 x86_64 模拟器。构建按实际产物生成 Tools200，绑定脚本校验的工具摘要 |

Go 使用原版 go-smb2 模块及上游 go.sum。构建不依赖开发机上的模块替换规则。只引入 `go/hooks208` 中列明的六个文件。R8 的警告过滤沿用共享枚举的既有构建规则，不代表第三方库全部功能都适用于 Android。

## 源码目录

- `AndroidManifest.xml`、`java/`、`res/drawable/` 存放标准版清单、Java 源文件和图标。以构建脚本内的 JAVA_NAMES、ICONS 和单独的 ShareList204.java 为准。
- `assets/nas.template` 是待填充的脚本模板。基础许可文本放在 `assets/licenses/`。构建时补入 rclone 自带的 COPYING、dcerpc 源文件声明和 RPC 依赖包内的许可与通知文本。
- `go/mount.go`、`go/vpn204.go`、`go/hooks208/` 包含挂载入口、连接辅助及缓存钩子。
- `build_public.py` 和 `dependencies.lock.json` 放在项目根目录。仅导出经审查的源码。构建缓存、临时输出、签名材料和个人环境配置均留在本机。

离线编译结果可用来核对打包流程。上游在线下载、许可证审查、APK 签名和设备验收是独立步骤。



## 更改依赖和重新链接

本版本挂载工具静态链接了 cloudsoda/sddl。发布附件中的 `WanMa-2.0.1-DependencySources.zip` 提供该模块和 hashicorp/go-uuid 的未改动模块源文件、许可及版本信息。解开相应模块归档，修改源码后，将环境变量 `WANMA_SDDL_DIR` 指向包含该模块 go.mod 的目录，再执行上述构建命令。重新构建的工具会随 APK 一起打包并重新计算摘要。也可直接在构建脚本的临时模块中用 go mod edit 添加自己的替换路径。

可使用 Android Build Tools 的 apksigner 为产物签名。以下命令会交互式地提示密码。签名文件要保存在仓库以外。

```text
keytool -genkeypair -storetype PKCS12 -keystore ../local-signing.p12 -alias local -keyalg RSA -keysize 3072 -validity 10000
apksigner sign --ks ../local-signing.p12 --out out/local.apk out/standard-unsigned.apk
apksigner verify --verbose out/local.apk
```

若签名不同，请用独立测试设备安装。更换安装包后，重新生成本机脚本。不要用旧版入口运行新工具。


2.0.1 在临时目录复制锁定的 go-smb2，启用服务端 GUID 读取，用于同库校验。go/route217 下的文件按目标包分别写入 rclone 工作树。内置版额外含授权的厂商组件，本脚本只构建标准版。
