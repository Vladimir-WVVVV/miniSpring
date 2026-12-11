# 交付材料生成工具

该工具由 D 维护，用于整理已有成果、保留真实测试证据和生成待审交付包，不代写其他成员的个人总结。封面信息保存在 `team.json`，未提供的信息使用待确认占位。

在项目根目录执行 `python -m pip install python-docx pillow`，或把依赖安装至忽略的 `.verification/python`。要求 Python 3.10 及以上。Maven 构建仍只要求 JDK 21 和 Maven，Python 仅用于生成报告。

```powershell
python -X utf8 docs/delivery/build_release.py snapshot
python -X utf8 docs/delivery/build_release.py source
python -X utf8 docs/delivery/build_release.py verify
python -X utf8 docs/delivery/build_release.py report
```

snapshot 从完整构建的 Surefire XML 整理执行记录与需求映射；source 建立无生成物的源码 ZIP；verify 对 ZIP 独立解压后运行完整 Maven 验证及依赖检查；report 使用解压验证结果生成四张图、DOCX 和总 ZIP。

如果本机需要额外 Maven 参数，可在 verify 后追加 `--settings <临时settings.xml> --repository <本机仓库>`；参数仅用于验证，不修改项目或用户配置。默认输出到忽略的 `.verification/delivery`。source 会覆盖输出目录内同名 ZIP；verify 每次新建独立解压目录，不递归删除已有目录。

DOCX 取原始任务书末尾封面为模板，汇总已有设计素材及 D 说明，附实际执行结果、逐项测试映射和缺口。四图依据现有接口、实现及 A/B 既有图整理，须由相应负责人确认；待审内容不写成全组认可。

source 使用 Git 已跟踪及未忽略候选文件，过滤缓存、IDE、敏感路径和生成物，对常见凭据模式做有限检查。源码清单和 SHA-256 保存于输出目录。verify 核对 ZIP 全部文件与解压副本的 SHA-256，记录构建、依赖检查、场地演示命令和退出码；失败会停止，不生成虚假的通过记录。

材料确认后重新 snapshot → source → verify → report。总 ZIP 根目录恰好为 `MiniSpring项目设计文档.docx` 和 `MiniSpring源代码.zip`。身份、贡献和个人总结待确认，或图书容器证据缺失时，总包始终标为待审。
