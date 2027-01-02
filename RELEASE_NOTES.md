## 1.0.2 - 2027-01-02

- 运行时与路径：syscall-shim 补齐 xattr（`set/get/list/remove` 及 `l*` 变体）与 `fchmodat2` 路径翻译，修复这些调用落到宿主根导致 ENOENT/路径泄漏的问题，同步更新运行时文档。
- 界面与马赛克：「更小」档错误卡改为与工具/思考同尺寸的马赛克块（红图标、失败角标、正文预览、点击进详情、长按分享）；`role=error` 与 `assistant.error` 会并入相邻卡片网格流，不再单独占行。
- Markdown：链接颜色统一跟随主题色 `primary`（深浅色一致）；新增常见 HTML 兜底解析（`details/summary`、`br/hr`、标题、列表、链接、图片、格式标签、`pre/code`、基础表格与 HTML 实体），保护代码块和行内代码，支持 `~~~` 围栏和表格 `\|` 转义；新增单元测试。
- 详情卡翻页：改用 `HorizontalPager` 跟手拖动与弹簧回弹，相邻页缩放过渡且拖动只更新图层不重组正文；底部马赛克改为静态页面指示器，去掉独立滑动与缩放动画，避免标题/正文闪动。
- CI 精简：PR/手动触发只构建 UI debug 做快速编译检查，移除 push main 的三 flavor 重复构建/工具链下载/advisory 检查；Android setup 抽成共享 composite action 供 CI 与 Release 复用；`packs.yml` 每日检测仍只在 opencode 更新时构建，Dependabot 无配置不再引入。
- 发版前检查：版本号 1.0.2（versionCode 10002），`opencode.version` 为 2.7.0。
