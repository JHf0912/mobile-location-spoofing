# tmp/（本机临时目录）

这里只放**本机临时文件**，不进入版本库：

- `logs/`：本轮构建/验证日志（如 `tools/build.ps1` 自动写入），可随时整目录清空
- 截图、一次性导出、调试数据库副本、临时解包文件

清理规则：保留本 README，其余内容可由 `tools/clean-project.ps1` 或手工删除。

不要把发布产物放这里；需要保留的 APK / mapping 请放 `artifacts/<version>/`（同样不提交）。
