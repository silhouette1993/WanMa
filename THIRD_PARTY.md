# 第三方依赖与许可说明

[MIT](LICENSE) 适用于本项目自有代码。第三方源码、库及其声明保留各自许可。

- [依赖锁](dependencies.lock.json) 给出直接构建输入的来源与 SHA-256。网络共享使用 SMBJ 等库，共享枚举使用 Rapid7 dcerpc 等库。基础声明在 [assets/licenses](assets/licenses)，构建时还会从上游资料提取声明。
- 挂载程序使用 rclone v1.76.0 及其依赖。构建脚本在临时目录修改挂载标志、连接池代次和缓存句柄生命周期，加入本项目的 Go 文件。源码树不附带整份上游工程或其编译产物。
- [Go 模块表](notices/module-notices.tsv) 与 [上游声明汇编](notices/GO-THIRD-PARTY-NOTICES.txt) 依据本次标准构建的两个架构整理。表中许可标签用于定位原文，阅读时以原文为准。模块表中的本地版本指从锁定归档展开并在构建时修改的 rclone。
- 如另行发布二进制，应针对实际产物核对所用依赖的许可证、声明、源码和重新链接要求，尤其注意 cloudsoda/sddl 与 hashicorp/go-uuid。仅附带此仓库的 MIT 文本不覆盖第三方组件。
- 标准版使用外部客户端。本仓库不包含厂商私有运行库或授权凭据。


### 2.0.2 发行说明

挂载程序使用 cloudsoda/sddl，按 LGPL v3 提供，并使用 hashicorp/go-uuid，按 MPL 2.0 提供。两者均未修改。许可正文见 [模块声明](notices/GO-THIRD-PARTY-NOTICES.txt) 和 [GPL v3](notices/GPL-3.0.txt)。对应模块源码随本版本 Release 的 DependencySources 附件提供，也可从 Go 模块代理按模块表中的精确版本取得。应用源代码及[重新链接、签名和安装步骤](BUILD.md)同时公开。允许为调试库修改而进行逆向工程。

网络文件共享使用 SMBJ、asn-one、Bouncy Castle、MBassador 和 SLF4J，共享列表使用 Rapid7 dcerpc、Apache Commons 和 Guava。各库的版本见构建清单。APK 的 assets/licenses 目录包含基础许可、模块声明和从构建输入中提取的通知。

感谢[皎月连团队](https://www.natpierce.cn/)提供远程组网能力，并授权「玩吗」集成和免费分发皎月连 Android 1.06 组件。该组件仅随内置版 APK 提供，权利归原权利人所有，不在本项目 MIT 许可范围内。仓库提供标准版源码，不含厂商运行库、授权邮件或个人配置。项目由社区独立开发。

2.0.2 的挂载程序沿用原有开源依赖。构建脚本在临时目录中为 go-smb2 增加已协商服务器标识的读取方法，并为 rclone 增加目录身份核对和切换保护。相关改动可见 build_public.py 与 go/route217。按平台建立目录索引的改动见 go/hooks208/index218.go。内置版使用相同的开源挂载工具。仅标准版提供完整的公开构建流程。
