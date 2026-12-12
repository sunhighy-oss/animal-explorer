# 独立分发版验证

0.35.0-oss1在本机独立目录完成22项测试：16项实际Java模型测试、6项分发与完整性测试。使用已有SDK Platform35、Build Tools35.0.0与本机JDK直接构建成功；不依赖原项目`.android-tools`约定目录，SDK/JDK位置由参数提供。

APK包名local.animal.explorer.opensource，版本0.35.0-oss1/code37，最低API21；启动类与签名检查通过，使用新建本机调试签名，与私人封板版签名不同。全部298份分发媒体（146图、8叫声、144视频）摘要与署名索引核对通过；无Android联网或存储权限声明。

APK摘要：`781dd61e038bc65911c44a9e0143526ff935638d059b3dba8cb3a54e05b9e6df`。

当前未在手机安装开源版；与私人版不同的包名及媒体范围需要实际体验核对。GitHub Actions尚未运行，不能用本机通过代替远端CI结果。源私人版216项历史检查与用户正常反馈保留为来源背景，不计入本仓库22项测试。

机器可读结果见[VALIDATION.json](VALIDATION.json)。
