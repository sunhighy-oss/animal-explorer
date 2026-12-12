# 架构

`MainActivity`组织首页、分类、图卡、家长页、两个找动物玩法、视频和休息页。`MediaLibrary`与`ActivityVideoLibrary`读取本应用内媒体索引，逐文件校验SHA256；`ParentApprovals`将开放绑定动物稳定ID和文件摘要。

`ExplorerCollections`约束本次动物、收藏与最近看过；`ExplorationClock`累计前台儿童时间；`SettingsBackup`负责128KB以内版本化文本备份的完整校验。音频、名称与视频互斥，后台停止；全屏保留横屏处理。

`catalog/`是可阅读的148种目录；实际运行目录由`AnimalCatalog.java`提供。`android/app/src/main/assets/`只包含本次可公开的成品及脱敏索引；源码与原动物App逻辑相同，发行包名及构建入口独立。

`tools/build.py`使用现成Android SDK直接编译、打包并生成本机调试签名；`tools/verify_repository.py`检查清单、文件摘要、素材许可字段和隐私禁入项；`tests/`编译真正的Java模型验证边界。构建、检查均不修改参考项目或私人封板安装。
