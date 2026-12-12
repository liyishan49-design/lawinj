# -*- coding: utf-8 -*-
"""从律衡 SQLite 全量法条库（data/flk_full.db）生成 MySQL 导入脚本。
用法：python import_laws.py  ->  生成 tools/sql/lv_law_data.sql
然后：mysql -ulvheng -p... lvheng < lv_law_data.sql
"""
import io
import os
import sqlite3

SRC = r"D:\律衡-法务工作台\data\flk_full.db"
OUT = r"D:\律衡\tools\sql\lv_law_data.sql"

MAP_TYPE = {
    "法律": "law",
    "行政法规": "regulation",
    "司法解释": "judicial",
    "地方性法规": "local",
    "部门规章": "regulation",
    "行业规定": "regulation",
}


def esc(s):
    if s is None:
        return "NULL"
    s = str(s)
    s = s.replace("\\", "\\\\").replace("'", "''")
    s = s.replace("\r\n", "\\n").replace("\n", "\\n").replace("\r", "\\n")
    s = s.replace("\x00", "")
    return "'" + s + "'"


def num(s):
    if s is None or str(s).strip() == "":
        return "NULL"
    return str(s).strip()


def main():
    if not os.path.exists(SRC):
        raise SystemExit("找不到源库: " + SRC)
    con = sqlite3.connect(SRC)
    con.text_factory = str
    cur = con.cursor()

    laws = cur.execute(
        "SELECT bbbs, title, short, kind, org, publish, implement, url, articles FROM laws"
    ).fetchall()
    retired = cur.execute(
        "SELECT bbbs, title, kind, publish, implement, replaced, removed FROM retired"
    ).fetchall()

    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with io.open(OUT, "w", encoding="utf-8", newline="\n") as f:
        w = f.write
        w("SET NAMES utf8mb4;\n")
        w("SET FOREIGN_KEY_CHECKS=0;\n")
        w("SET UNIQUE_CHECKS=0;\n")
        w("SET autocommit=0;\n")
        w("TRUNCATE TABLE lv_law_article;\n")
        w("DELETE FROM lv_law;\n")
        w("ALTER TABLE lv_law AUTO_INCREMENT=1;\n")
        w("ALTER TABLE lv_law_article AUTO_INCREMENT=1;\n")

        # 1) 现行法律
        law_id = {}
        nid = 0
        rows = []
        for bbbs, title, short, kind, org, publish, implement, url, cnt in laws:
            nid += 1
            law_id[bbbs] = nid
            rows.append(
                "(%s,%s,%s,%s,'in_force','','',%s,%s,'flk_full',%s)"
                % (
                    num(nid),
                    esc(title)[:300],
                    esc(short or ""),
                    esc(MAP_TYPE.get((kind or "").strip(), "law")),
                    ("%s" % esc(implement)) if implement else "NULL",
                    num(cnt or 0),
                    esc(("全国人大法规库导入 " + url if url else "全国人大法规库导入")[:1400]),
                )
            )
        for i in range(0, len(rows), 300):
            w(
                "INSERT INTO lv_law (id,name,short_name,law_type,status,retired_law,replace_by,"
                "effective_date,article_count,source,remark) VALUES\n"
                + ",\n".join(rows[i : i + 300])
                + ";\n"
            )
        print("laws inserted:", len(rows))

        # 2) 已废止/被替代
        rrows = []
        for bbbs, title, kind, publish, implement, replaced, removed in retired:
            nid += 1
            rrows.append(
                "(%s,%s,%s,%s,'retired',%s,%s,%s,0,'flk_full',%s)"
                % (
                    num(nid),
                    esc(title),
                    esc((title or "")[:40]),
                    esc(MAP_TYPE.get((kind or "").strip(), "law")),
                    esc(replaced or ""),
                    esc(""),
                    ("%s" % esc(implement)) if implement else "NULL",
                    esc("已废止 " + (removed or "")),
                )
            )
        if rrows:
            for i in range(0, len(rrows), 300):
                w(
                    "INSERT INTO lv_law (id,name,short_name,law_type,status,retired_law,replace_by,"
                    "effective_date,article_count,source,remark) VALUES\n"
                    + ",\n".join(rrows[i : i + 300])
                    + ";\n"
                )
        print("retired inserted:", len(rrows))

        # 3) 法条
        cur2 = con.cursor()
        cur2.execute("SELECT bbbs, no, label, text FROM articles ORDER BY id")
        buf = []
        total = 0
        skipped = 0
        while True:
            chunk = cur2.fetchmany(2000)
            if not chunk:
                break
            for bbbs, no, label, text in chunk:
                lid = law_id.get(bbbs)
                if not lid or not text:
                    skipped += 1
                    continue
                lab = str(label or "").strip()
                body = str(text).strip()
                if lab and not body.startswith(lab):
                    body = lab + " " + body
                buf.append("(%d,%s,%s)" % (lid, esc(str(no or "")), esc(body)))
                if len(buf) >= 500:
                    w("INSERT INTO lv_law_article (law_id,no,content) VALUES " + ",".join(buf) + ";\n")
                    total += len(buf)
                    buf = []
        if buf:
            w("INSERT INTO lv_law_article (law_id,no,content) VALUES " + ",".join(buf) + ";\n")
            total += len(buf)
        print("articles inserted:", total, "skipped:", skipped)

        w("COMMIT;\n")
        w("SET UNIQUE_CHECKS=1;\n")
        w("SET FOREIGN_KEY_CHECKS=1;\n")

    size = os.path.getsize(OUT)
    print("output:", OUT, size, "bytes")


if __name__ == "__main__":
    main()
