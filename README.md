# 动物大探索 · Animal Explorer

![项目介绍图](docs/images/overview.png)

*介绍图为原创图形与CC0猫照片组合，并非手机截图；照片署名见素材清单。*

把旧Android手机变成可离线使用的动物探索盒。适合家长陪同幼儿看真实照片、听名称和叫声、看活动视频、玩两图识别。

本仓库从一期封板版 **0.35.0** 整理，开源发行版本 **0.35.0-oss1**。默认使用独立包名`local.animal.explorer.opensource`，可以与原私人安装共存；不会使用原签名或读取原App数据。

## 我为什么做这个项目

我有一个不到两岁、喜欢音乐又爱探索的小孙子。我想亲手做一个能互动、听到声音、看见动物活动、由家长陪伴的玩具。于是，我和AI这个开发伙伴一起，用旧手机搭起了身边的动物博物馆。初步家庭试用后，我觉得他挺喜欢，也更想把这类DIY继续做下去。

我会逐步分享这些项目的体会、经验和相关代码，欢迎一起参与。旧设备适配、开放素材与音画同步，是这一系列的重要经验；完整背景、成本口径和后续方向见[开发者的故事](docs/DEVELOPMENT_STORY.md)。

## 开发过程节目

[观看YouTube：我和AI把旧手机改成身边的动物博物馆](https://www.youtube.com/watch?v=2I8KIMYicQU)。以开发者第一人称分享为小孙子动手制作的缘起、旧设备适配，以及开放素材和音画同步的难题。

## 已有功能

- 七类动物和地下专题的图片化浏览；148种目录。
- 名称使用系统离线普通话语音；没有可用语音时显示家长陪读文字。
- 独立真实叫声、两图找动物、听声音找动物。
- 活动短视频、暂停、双击横屏全屏；部分无声视频明确标注。
- 家长逐项开放、静音、可选的50字内介绍。
- 家长选择本次动物、前台时长与休息提醒。
- 收藏、最近看过，以及系统文件选择器导出/恢复设置。

首次使用需要家长看图、听叫声、完整看视频后分别开放；技术审核不会代替家长确认。

## 开源包内容与边界

|内容|私人封板基线|本仓库分发|
|---|---:|---:|
|动物目录|148|148|
|真实照片|148|146|
|独立叫声|8|8|
|活动视频|146|144|

红鲑和奇努克鲑对应的两张图片、两段视频署名仍含待核文字，本仓库暂不携带。中华鳖、加州王蛇原本就没有合适活动视频。未携带素材的目录不能当作已开放内容。完整逐项清单见[素材署名](media/ATTRIBUTION.md)。

源代码与新写文档采用[Apache-2.0](LICENSE)。第三方媒体保留逐文件原许可，包括CC BY、CC BY-SA、CC0与经原页面标注的公有领域；不统一改成Apache或CC0。没有上传原件、私聊、手机序列号、私人设置或签名密钥。

## 快速检查

已有Python 3.10+与JDK 17+时：

```sh
python3 tools/verify_repository.py
python3 tools/run_tests.py
```

测试会编译实际Java规则模型；不依赖Android设备，不下载模型或调用云服务。原私人项目的216项检查是历史基线，不能替代本仓库的独立测试或GitHub CI结果。

## 构建Android安装包

准备JDK 17+、Android SDK Platform 35及Build Tools 35.0.0；SDK工具首次安装需要自行从官方渠道取得。构建本身不使用Gradle，也不下载依赖。

```sh
export ANDROID_SDK_ROOT=/path/to/Android/Sdk
export JAVA_HOME=/path/to/jdk
python3 tools/build.py
```

输出`dist/animal-explorer-oss-debug.apk`及SHA256。构建时在被忽略的`build/`创建本机调试签名；不使用原项目签名。已有Gradle 8.9时也可在`android/`运行`gradle assembleDebug`，首次配置需要联网；仓库未伪造Gradle Wrapper。

安装与首次开放、备份和常见问题见[使用说明](docs/USAGE.md)；结构见[架构](docs/ARCHITECTURE.md)，许可边界见[许可清单](docs/LICENSE_INVENTORY.md)，当前验证见[验证记录](docs/VALIDATION.md)。

## 当前发布状态

目标仓库名为`sunhighy-oss/animal-explorer`。是否已公开、真实链接和版本标签以[OPEN_SOURCE_STATUS.json](OPEN_SOURCE_STATUS.json)为准；本地目录与候选地址不等于GitHub已发布。

项目是离线探索工具，无账号、广告、联网识别、儿童成绩评分或云同步。遇到问题请按[贡献说明](CONTRIBUTING.md)报告，并删除设备标识与私人备份。
