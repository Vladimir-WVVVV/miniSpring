# 交付材料生成工具

该工具由 D 维护，用于整理已有成果、保留真实测试证据和生成待审交付包，不代写其他成员的个人总结。封面信息保存在 `team.json`，未提供的信息使用待确认占位。

使用已安装的 Python 3.10+（python-docx、Pillow）；Codex环境优先使用共享运行环境解释器，不要求安装项目依赖。Maven构建仍只要求JDK21/Maven；Python只生成交付材料。

```powershell
python -X utf8 docs/delivery/build_release.py snapshot --reports-from <已完整构建的源码目录>
python -X utf8 docs/delivery/build_release.py source
python -X utf8 docs/delivery/build_release.py verify
python -X utf8 docs/delivery/build_release.py report
```

snapshot从真实完整Surefire XML整理当前157项证据、需求/断言映射和模式矩阵；source按工作区明确根目录白名单建源码ZIP，包含未提交和未跟踪源文件；verify解压精确ZIP，全量构建、依赖树和两业务复现，保留完整XML；report复用原任务书封面与五份个人材料，生成13章DOCX并嵌入15张实际设计图。生产/测试/POM不参与生成器修改。

如果本机需要额外 Maven 参数，可在 verify 后追加 `--settings <临时settings.xml> --repository <本机仓库>`；参数仅用于验证，不修改项目或用户配置。默认输出到忽略的 `.verification/delivery`。source 会覆盖输出目录内同名 ZIP；verify 每次新建独立解压目录，不递归删除已有目录。

DOCX取原任务书末页封面，保留段落及run格式。身份/教师由用户确认；B/D已有总结已获确认，A/C/E缺失学习体会仅为待本人审核草稿；贡献率不以计划值代填。原始个人材料均保留，复用/差异清单见`个人材料检查与终版补充.md`。

设计图复用A/B Mermaid语义，按最终源码校正；`draw_diagrams.py`与`docs/figures/diagram-specs.json`保留可编辑源，15张PNG实际嵌入。4张必交核心图分别为01—04。Word可用时，运行`render_word.ps1 -Docx <报告路径> -OutputDirectory <渲染目录>`更新原生目录/页码并导出PDF及逐页PNG；逐页人工视觉核对后，重新调用`render_report.bundle_report(root,out)`打包已保存的最终DOCX。没有视觉检查不能称已检查。

source 使用 Git 已跟踪及未忽略候选文件，过滤缓存、IDE、敏感路径和生成物，对常见凭据模式做有限检查。源码清单和 SHA-256 保存于输出目录。verify 核对 ZIP 全部文件与解压副本的 SHA-256，记录构建、依赖检查、场地演示命令和退出码；失败会停止，不生成虚假的通过记录。

材料确认后重新snapshot→source→verify→report。图/脚本/文档修改须发生在最终source/verify之前；如修改了源码包输入，应重新打包并验证。报告渲染更新后只重建外层ZIP，不更换已验证源码ZIP。总ZIP根恰好为`MiniSpring 项目设计文档.docx`和`MiniSpring 源代码.zip`。现存图书T18已通过，不能继续输出“图书未验收”的旧结论；贡献率或新增学习体会未确认时仍为待审核。

`audit_delivery.py --baseline <本轮开始前冻结目录> --out <输出目录>`只读校验Java/POM、原材料、暂存区、Stash、HEAD/分支和ZIP中冻结代码。基线需在文档编辑前记录。个人环境、缓存、历史ZIP、密钥、Office临时文件均不入包；不执行任何Git写操作。
