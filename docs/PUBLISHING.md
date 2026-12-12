# 发布流程

1. 运行仓库检查、Java模型测试及Android构建，查看当前验证记录。
2. 阅读`media/ATTRIBUTION.md`和未分发清单，核对公开范围；原件、设备标识、用户导出与密钥不能入库。
3. 在自己的GitHub账号建立空仓库`animal-explorer`，不要用README覆盖本地内容。
4. 本地仓库检查通过后，将`main`与`v0.35.0-oss1`推送到已确认的仓库。脚本不会强推或覆盖远端历史。
5. 用GitHub网页核对真实URL、标签和CI运行状态，再更新`OPEN_SOURCE_STATUS.json`与节目说明。没有实测网络结果时保持public_url为空。
6. 视频上传与YouTube排期独立进行，需要作者最终核听、封面和公开资料确认；仓库已推送也不等于节目已上传。
