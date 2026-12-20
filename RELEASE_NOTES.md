## 0.9.3 - 2026-12-20

- 对齐 OpenCode 2.6.5：`opencode.version` 升到 `2.6.5`，保持现有接口兼容。
- 上下文压缩精简：压缩中/完成不再弹顶部状态卡或占用「思考中」状态行，只保留消息里的上下文压缩产物卡片；压缩事件不再写入 `statusNotice/statusLine/sending`，避免跨会话残留，仅失败时提示。
- Shell 胶囊后台状态：前台「正在运行」点击弹确认框后「置于后台」；移到后台显示大角标「后台运行」（黄）/「后台完成」（绿），角标高度占满一行，浅色背景用略暗的黄绿配白字、深色背景用略浅的黄绿配黑字；按 `shellID` 查询 `/api/shell/:id` 与输出，并解析服务端 synthetic 完成通知回填最终结果，即使 `/api/shell/:id` 已因保留上限 404 也能显示真实输出；聊天胶囊/详情不再展示 `Command moved to the background…` 提示文本。
- 聊天字号与详情排版：胶囊正文/标题/角标统一放大（`AndrocTextSize.Card*`，行高 21dp）；点开后的工具详情、思考、Git diff、编辑/Write/文件文本统一使用 `AndrocTextSize.Detail`（13sp/19sp）与 `onSurface` 主文字色；Git diff、编辑 diff、Write 正文自动换行；胶囊分隔线改为 `AndrocColor.CapsuleDivider` 变量；Edit 报错文字同步放大。
- 预览竞态修复：`PreviewActivity` 增加 `activePreviewToken`，快速返回再打开时旧页面晚销毁不会清掉新预览的加载状态或取消下载任务；`MediaActivity` 不再误清正在使用的预览；加载中明确显示「正在下载/读取 …」，路径解析失败进入错误态可重试。
- 版本号 0.9.3（versionCode 24）。
