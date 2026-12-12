# 真 Word 修订稿（.docx，w:ins / w:del）

> 日期：2026-11-21 ｜ 对应冲刺收窄后的功能项①
> 目标：合同审查的「修改清单」导出真正的 `.docx`，用 OOXML 修订标记表达改动，
> 在 Word「审阅」里可以逐条接受/拒绝，而不是把 HTML 改后缀成 `.doc`。

## 一、做成了什么

合同审查页 →「修改清单」标签 → 新增按钮 **「导出修订稿 .docx」**：

- 正文按合同原文逐段输出；命中的风险点就地插入
  `<w:del>`（原文，红色删除线）+ `<w:ins>`（建议，蓝色下划线），形成真修订痕迹。
- 文末附「修改清单（共 N 条）」：每条都带原文删除 + 建议插入 + 理由，
  正文里没定位到的条目（跨段、找不到原文）也一定在清单里出现，不会漏。
- 文件是标准 OOXML ZIP 包，含 `[Content_Types].xml`、`word/document.xml`、
  `word/styles.xml`、`word/settings.xml`、`docProps/core.xml` 等部件；
  `settings.xml` 打开 `w:trackRevisions`，后续在 Word 里改字也会继续留痕。

## 二、为什么放在前端（而不是后端接口）

- **隐私**：合同正文只存在浏览器内存里，导出不经过服务器；与页面现有口径
  「合同正文只存在本机浏览器里，不上传」一致。
- **交付不被服务占用阻塞**：当前 8080 由 Windows 服务加载 `ruoyi-admin.jar`，
  该 jar 被系统进程锁定、本会话无管理员权限，无法替换/重启；前端产物走
  `dist` 静态发布，不需要重启后端，今晚就能用。
- 生成器是纯 JS，无新依赖，不引入第三方库；命令行工具复用同一份代码。

## 三、文件与入口

| 文件 | 作用 |
|---|---|
| `ruoyi-ui/public/lvheng/js/docx-writer.js` | 生成器（ZIP + WordprocessingML），浏览器挂 `window.LvDocx`，Node 可 `require` |
| `ruoyi-ui/public/lvheng/js/review_plus.js` | 「修改清单」工具栏新增按钮与导出逻辑 |
| `ruoyi-ui/public/index.html` | 在 `review_plus.js` 之前加载 `docx-writer.js` |
| `tools/docx-revision.js` | 命令行：读取审查 JSON → 写 `.docx`；`--selftest` 自检 |

## 四、怎么验的（命令与数字）

```powershell
# 1) 语法
D:\律衡\node18\node.exe --check ruoyi-ui\public\lvheng\js\docx-writer.js
D:\律衡\node18\node.exe --check ruoyi-ui\public\lvheng\js\review_plus.js
D:\律衡\node18\node.exe --check tools\docx-revision.js
# 三条均 exit 0

# 2) 生成自检件
D:\律衡\node18\node.exe tools\docx-revision.js --selftest
# SELFTEST_OK D:\律衡\_buildtemp\docx-selftest.docx 12095 字节

# 3) ZIP 完整性 + XML + 修订标记
# BADZIP None；7 个部件；<w:ins> 4 个、<w:del> 4 个、<w:delText> 4 个；
# settings.xml 含 trackRevisions；全部 XML 可解析。

# 4) 用 Apache POI 6.0.0 真打开（证明是合法 OOXML，不是 HTML 改后缀）
# POI_OK paragraphs=15 textChars=410，exit 0
```

## 五、边界与后续

- 正文就地修订按「段落内含原文摘录」匹配；跨段落的摘录不会硬拼，
  只在文末修改清单中出现。这样不会把不相关的段落删掉。
- 同一风险点可能在「正文就地修订」和「文末清单」各出现一次，
  这是有意的汇总设计（正文给位置，清单给全量）。
- Word 默认可能是「简单标记」视图，点「审阅 → 所有标记」即可看到全部痕迹；
  修订数据本身完整。
- 导出件仍需律师逐条确认，不替代人工判断。

## 六、命令行用法（给批处理/回归用）

```powershell
D:\律衡\node18\node.exe tools\docx-revision.js --in review.json --out 修订稿.docx
```

`review.json` 结构：

```json
{
  "title": "合同审查修订稿",
  "text": "合同全文……",
  "findings": [
    { "name": "风险名", "clauseLabel": "第一条", "level": "high",
      "excerpt": "被替换的原文", "advice": "建议改成的内容", "why": "理由" }
  ]
}
```

## 七、2026-11-22 发布与线上复验（受限会话内完成）

昨晚遗留的问题是：`public` 下三个文件比 `dist` 新，线上 8081 仍是旧脚本，「导出修订稿 .docx」按钮没生效。今晚已发布并复验：

- **发布方式**：本会话子进程对 `D:\律衡\ruoyi-ui` 子目录无写权限，`npm run build` 写不了 `dist`；改为逐文件同步 `public` 静态资源——`docx-writer.js` 写入 `dist\lvheng\js`，`review_plus.js` 补上按钮/监听/函数两处，`dist\index.html` 在 `review_plus.js` 之前插入 `docx-writer.js`。同步后 SHA256 与 `public` 完全一致：
  - `review_plus.js`：`D09A22DBC2807DBD4BE110C16E92644E25D69E48135BA2A68EBFC7855429CD25`
  - `docx-writer.js`：`036815A9FAAD22B7D4A7E9ACF424591AC2183A2C9FAE0DB50CE4DEBEB688AA90`
- **8081 实测**：首页返回 **15 个引擎脚本**，逐个请求 **15/15 为 200 + `application/javascript`，坏 0**；`docx-writer.js` 确实在 `review_plus.js` 之前；线上响应里能查到 `btnReviseDocx`、`exportReviseDocx`。
- **破缓存**：静态资源带 7 天缓存，而引擎 JS 文件名不带哈希。`dist\index.html`（no-cache）里两个改动脚本改成 `?v=20261122`，带参请求实测 200 + JS。以后每次改 `public\lvheng\js` 都要换版本号（或让构建产物带哈希），否则老用户会继续用缓存里的旧脚本。注意：`public\index.html` 没有加这个参数，下次完整构建会用 `public\index.html` 覆盖 `dist\index.html`，参数随之消失；构建后若要让老用户立刻看到引擎脚本改动，仍需补一次版本号或强刷。
- **生成复验（用 dist 发布版生成器）**：`_buildtemp\revision-dist-test.docx` **16,532 B**；ZIP **7 个部件 / `testzip=None`**；`<w:ins>` **7**、`<w:del>` **7**、`<w:delText>` **7**；`settings.xml` 含 `w:trackRevisions`；正文没定位到的第 4 条仍出现在文末清单；Apache POI 6.0.0 打开 **`POI_OK paragraphs=23 textChars=541`**。
- **没跑成的**：Word COM 自动打开在低权限会话下进程挂起（已清理，没有残留）；Chrome 仍因命名管道 `mojo ... Access denied` 起不来。所以「用 Word 肉眼点开看修订」这一条由 POI + XML 计数替代，未声称人工看过。
- **仍未做**：完整 `npm run build`（Vue 源码今晚未改，`dist` 其余产物仍是 11/20 21:51 构建；本次只同步了 `public` 静态资源）。权限恢复后仍建议重建一次，保证 `dist` 由构建产出而不是手工同步。
