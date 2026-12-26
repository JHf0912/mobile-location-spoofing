# 文档附件解析（v0.2.4 候选）

处理用户反馈 #9：聊天附件不只要显示文件名，AI 还要能读正文。

## 支持范围

| 类型 | 处理方式 |
|---|---|
| PDF | `android.graphics.pdf.PdfRenderer` 逐页渲染为白底 JPEG，长边 1600px、质量 80，每页作为 `image_url` 多模态输入发送给 LLM。常规 PDF 全部页面都发；避免超长文件拖垮内存/上下文，页数 >60 或累计 data URL 字符 >24MB 时给出「请拆分后再发」的可读错误。 |
| Word（.docx） | 本地 ZipFile 读取 `word/document.xml`，按 OOXML 段落、`w:t`、`w:tab`、`w:br` 提取文本，最多 8000 字。 |
| Excel（.xlsx） | 本地读取 `xl/sharedStrings.xml`、`xl/workbook.xml` 和 `xl/_rels/workbook.xml.rels`，按 rels 定位 worksheet，按行输出 sheet/单元格文本，最多 8000 字。 |
| Markdown / TXT | 原有 UTF-8 文本读取，最多 8000 字。 |

全部处理在 App 本地完成，不上传原文件。PDF 图片通过现有 OpenAI 兼容多模态 `image_url` 请求发给 LLM（当前网关 `deepseek-chat` 只支持 text+image，不支持原生 PDF file 输入）。

## 实现位置

- `app/src/main/java/com/snake/mobilespoofing/ui/chat/PdfPageRenderer.kt`
- `app/src/main/java/com/snake/mobilespoofing/ui/chat/DocumentTextExtractor.kt`
- `app/src/main/java/com/snake/mobilespoofing/ui/chat/AttachmentStore.kt`
- `app/src/main/java/com/snake/mobilespoofing/ui/chat/ChatAttachment.kt`
- `app/src/main/java/com/snake/mobilespoofing/ui/chat/ChatPrompts.kt`
- `app/src/main/java/com/snake/mobilespoofing/ui/MainViewModel.kt`

## 验证

- `gradlew verify lint`：通过
- 全模块单元测试：756 / 0 failures / 0 errors
- `gradlew :app:assembleRelease`：通过
- 候选 APK：44,517,166 B，SHA256 `62EF59E36B8F12D7065A4E3BF9C563D30A3E641E9A704E4964ED9152A1FFA334`（versionCode 14 / 0.2.4）
