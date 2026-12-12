# -*- coding: utf-8 -*-
"""生成第三方许可声明，并把 GPLv2 全文与声明一并追加进交付包（不重打整包）。"""
import io
import os
import shutil
import zipfile
from pathlib import Path

ROOT = Path(r'D:\律衡')
SRC_LICENSE = ROOT / 'mysql' / 'LICENSE'
OUTDIR = ROOT / '交付包' / '第三方许可声明'
ZIP = ROOT / '交付包' / '律衡-法务工作台-ruoyi-v10.zip'

OUTDIR.mkdir(parents=True, exist_ok=True)

text = SRC_LICENSE.read_text(encoding='utf-8', errors='ignore')
start = text.find('GNU GENERAL PUBLIC LICENSE')
assert start > 0, '未找到 GPL 全文起点'
end = text.find('END OF TERMS AND CONDITIONS', start)
assert end > start, '未找到 GPL 全文终点'
end = text.find('\n', end) + 1
gpl = text[start:end]

header = ('GNU GENERAL PUBLIC LICENSE\n'
          'Version 2, June 1991\n'
          '（本文件摘自 MySQL 8.0.40 官方发行包内 LICENSE 文件，为 GPLv2 完整正文）\n\n')
(OUTDIR / 'COPYING-GPL-2.0.txt').write_text(header + gpl, encoding='utf-8')
shutil.copyfile(SRC_LICENSE, OUTDIR / 'MySQL-8.0.40-LICENSE.txt')

notice = '''# 第三方组件与许可证声明

本交付包内含第三方软件组件。本文件依相关许可证要求，列明组件、许可证、
版权声明与获取对应源码的方式。本软件自有代码的著作权归交付方所有，不受
以下第三方许可约束。

## 一、MySQL Community Server 8.0.40（GPLv2）

- 许可证：GNU General Public License version 2（全文见本目录 `COPYING-GPL-2.0.txt`，
  官方发行包原始许可文件见 `MySQL-8.0.40-LICENSE.txt`）。
- 分发依据：GPLv2 第 3 条，本包已随附完整许可证文本。
- **对应源码获取方式**：MySQL 为无修改的官方发行版，其对应源码可从官方地址获取
  ——https://dev.mysql.com/downloads/mysql/ （选择 8.0.40 的 Source Code 包），
  或向交付方书面索取，交付方将在收到请求后 30 日内提供官方源码包或可用的下载途径。
- 提示：接收方如不希望受 GPLv2 约束，可不使用本包内 MySQL，改为自行安装并
  单独取得 Oracle 的商业授权。

## 二、MySQL Connector/J 9.7.0（GPLv2 + Universal FOSS Exception）

- 本组件仅以 JDBC 驱动方式被调用，未作任何修改，以独立 jar 形式随包分发。
- 对应源码：https://dev.mysql.com/downloads/connector/j/

## 三、LGPL / EPL 组件（弱传染，未修改，可替换）

| 组件 | 版本 | 许可证 | 说明 |
|---|---|---|---|
| jsqlparser | 4.7 | LGPL-2.1 | 未修改，jar 形式动态调用；如需替换，可用同版本官方 jar 直接替换 |
| JNA（jna-jpms / jna-platform-jpms） | 5.19.1 | LGPL-2.1-or-later | 同上 |
| aspectjweaver | 1.9.25.1 | EPL-2.0 | 未修改，保留声明即可 |
| jakarta.annotation-api | 3.0.0 | EPL-2.0 | 标准 API 包 |
| jakarta.servlet-api | 6.1.0 | EPL-2.0 | 标准 API 包 |
| logback-classic / logback-core | 1.5.38 | EPL-1.0 / LGPL-2.1（双许可） | 未修改 |

以上组件的替换方式：以相同版本的官方 jar 覆盖 `ruoyi-admin.jar` 内对应
`BOOT-INF/lib/` 条目，或按《运维手册》重新构建后替换。

## 四、其他宽松许可组件

其余第三方组件均为 Apache-2.0、MIT、BSD、ISC、EDL 等宽松许可证，允许闭源
商用与再分发，仅需保留其版权与许可声明。完整清单（含版本、许可证、数量）见
《开源组件清单（SBOM）》。

## 五、运行时组件

| 组件 | 许可证 | 说明 |
|---|---|---|
| OpenJDK 17 (Temurin) | GPLv2 + Classpath Exception | Classpath 例外允许随应用分发 |
| Redis 5.0.14 | BSD-3-Clause | 可直接随包分发 |
| Microsoft Edge WebView2 | Microsoft 可再分发许可 | 随客户端分发须遵守微软再分发条款 |

---

交付方：________________　接收方：________________

日期：______ 年 ____ 月 ____ 日
'''
(OUTDIR / '第三方组件与许可证声明.md').write_text(notice, encoding='utf-8', newline='\n')

files = ['COPYING-GPL-2.0.txt', 'MySQL-8.0.40-LICENSE.txt', '第三方组件与许可证声明.md']
print('== 本地产物 ==')
for f in files:
    print(f, (OUTDIR / f).stat().st_size)

# 追加进交付包（不重打整包）
before = ZIP.stat().st_size
with zipfile.ZipFile(ZIP, 'a', zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
    existing = set(zf.namelist())
    for f in files:
        arc = '律衡-法务工作台/第三方许可/' + f
        if arc in existing:
            print('已存在，跳过', arc)
            continue
        zf.write(OUTDIR / f, arc)
after = ZIP.stat().st_size
print('zip: %d -> %d bytes (+%d)' % (before, after, after - before))

z = zipfile.ZipFile(ZIP)
print('testzip', z.testzip())
names = z.namelist()
print('entries', len(names))
for f in files:
    print('in-zip', f, ('律衡-法务工作台/第三方许可/' + f) in names)
