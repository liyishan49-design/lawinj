#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
律衡（lvheng）软件授权文件生成 / 校验工具
============================================

纯 Python 标准库实现，签名算法与后端
com.ruoyi.lvheng.service.LvLicenseService 完全一致：

    签名串 = v|customer|machine|seats|edition|issued|expire|features
    sig    = HMAC-SHA256(签名串, SECRET) 的小写十六进制

用法
----
1) 生成授权文件（打印到屏幕）：
   python keygen.py --customer "浙江某某律师事务所" \
       --machine ABCD-EFGH-IJKL-MNOP --seats 30 --edition enterprise \
       --expire 2027-11-19 --features contract,approval,client

2) 生成并写入 .lic 文件（UTF-8 无 BOM）：
   python keygen.py --customer "浙江某某律师事务所" \
       --machine ABCD-EFGH-IJKL-MNOP --seats 30 --edition enterprise \
       --expire 2027-11-19 --features contract,approval,client --out 浙江某某.lic

3) 站点授权（不绑机器，machine 用 *）：
   python keygen.py --customer "某某律所（所内站点授权）" \
       --machine "*" --seats 50 --edition enterprise \
       --expire 2027-12-31 --features contract,approval,client,presence --out site.lic

4) 校验一个 .lic 文件（签名 + 版本 + 到期）：
   python keygen.py --check 浙江某某.lic

5) 打印本机机器码（开发自测用；正式申请请以 GET /lv/license/machine 返回为准）：
   python keygen.py --machine-code

注意
----
* SECRET 必须与后端 LvLicenseService.SECRET 保持一致，改一边就等于所有旧授权全部失效。
* machine 里只能出现大写十六进制与连字符，形如 ABCD-EFGH-IJKL-MNOP；"*" 表示不绑机器。
* issued / expire 都是本地日期 yyyy-MM-dd；后端按「到期日不早于今天」判有效。
"""

import argparse
import hashlib
import hmac
import json
import os
import re
import socket
import sys
import uuid
from datetime import date, datetime, timedelta

# ===== 与 Java 端必须一致 =====
SECRET = os.environ.get("LVHENG_LICENSE_SECRET", "")
VERSION = 1

DATE_FMT = "%Y-%m-%d"
# 形状：XXXX-XXXX-XXXX-XXXX。真实机器码只会是 0-9A-F，但文档里的占位符
# ABCD-EFGH-IJKL-MNOP（含 I/J/K/L/M/N/O/P）也允许写进来，只提示不报错。
MACHINE_RE = re.compile(r"^[0-9A-Z]{4}(-[0-9A-Z]{4}){3}$")
MACHINE_HEX_RE = re.compile(r"^[0-9A-F]{4}(-[0-9A-F]{4}){3}$")


# ---------------------------------------------------------------------------
# 签名
# ---------------------------------------------------------------------------
def signing_payload(v, customer, machine, seats, edition, issued, expire, features):
    """拼签名串：v|customer|machine|seats|edition|issued|expire|features(逗号连接)"""
    feature_text = ",".join(features or [])
    return "|".join([
        str(v),
        customer or "",
        machine or "",
        str(seats),
        edition or "",
        issued or "",
        expire or "",
        feature_text,
    ])


def sign(v, customer, machine, seats, edition, issued, expire, features):
    payload = signing_payload(v, customer, machine, seats, edition, issued, expire, features)
    return hmac.new(SECRET.encode("utf-8"), payload.encode("utf-8"), hashlib.sha256).hexdigest()


# ---------------------------------------------------------------------------
# 机器码（与 Java 端同算法：host + "|" + MAC + "|" + PROCESSOR_IDENTIFIER）
# ---------------------------------------------------------------------------
def machine_hash_16(input_text):
    """SHA-256 十六进制大写前 16 位，每 4 位加连字符"""
    hex_digest = hashlib.sha256(input_text.encode("utf-8")).hexdigest().upper()
    short = hex_digest[:16]
    return "-".join(short[i:i + 4] for i in range(0, 16, 4))


def local_machine_info():
    """
    返回 (machine, candidates)。

    说明：Python 标准库（uuid.getnode）只能取到一块网卡的 MAC，
    而 Java 端会枚举所有非回环网卡的 MAC 并生成 N+1 个候选。
    所以这里算出的是「单网卡候选」，一定能命中 Java 端候选集合中的一个；
    多网卡/虚拟机宿主上可能与 Java 的「合算机器码」不同，
    正式申请请以 GET /lv/license/machine 返回的 machine 为准。
    """
    host = (socket.gethostname() or "").strip().lower()
    node = uuid.getnode()
    mac = "%012X" % node
    processor = os.environ.get("PROCESSOR_IDENTIFIER", "") or ""
    combined = machine_hash_16(host + "|" + mac + "|" + processor)
    return combined, [combined], mac


# ---------------------------------------------------------------------------
# 生成
# ---------------------------------------------------------------------------
def build_license(args):
    customer = (args.customer or "").strip()
    machine = (args.machine or "").strip().upper()
    edition = (args.edition or "").strip()
    issued = (args.issued or date.today().strftime(DATE_FMT)).strip()
    expire = (args.expire or "").strip()

    if not customer:
        raise SystemExit("错误：--customer 不能为空")
    if not machine:
        raise SystemExit("错误：--machine 不能为空（站点授权请传 \"*\"）")
    if machine != "*" and not MACHINE_RE.match(machine):
        raise SystemExit(
            "错误：--machine 格式应为 ABCD-EFGH-IJKL-MNOP（16 位大写字母数字，每 4 位加连字符），"
            "站点授权用 \"*\"；收到：%r" % args.machine
        )
    if machine != "*" and not MACHINE_HEX_RE.match(machine):
        print("提示：机器码 %s 含非十六进制字符。真实机器码只会是 0-9A-F，"
              "若这是文档占位符则导入后不会匹配任何机器。" % machine, file=sys.stderr)
    if args.seats is None or args.seats < 1:
        raise SystemExit("错误：--seats 必须是大于 0 的整数")
    if not edition:
        raise SystemExit("错误：--edition 不能为空（如 enterprise / standard / basic）")
    if not expire:
        raise SystemExit("错误：--expire 不能为空（yyyy-MM-dd）")

    try:
        datetime.strptime(issued, DATE_FMT)
    except ValueError:
        raise SystemExit("错误：--issued 格式应为 yyyy-MM-dd，收到：%r" % issued)
    try:
        expire_date = datetime.strptime(expire, DATE_FMT).date()
    except ValueError:
        raise SystemExit("错误：--expire 格式应为 yyyy-MM-dd，收到：%r" % expire)

    if expire_date < date.today():
        print("警告：--expire 已经早于今天（%s），这份授权导入后立即处于「已到期只读」状态。"
              % date.today().strftime(DATE_FMT), file=sys.stderr)

    features = []
    for one in (args.features or "").split(","):
        one = one.strip()
        if one:
            features.append(one)

    sig = sign(VERSION, customer, machine, args.seats, edition, issued, expire, features)
    return {
        "v": VERSION,
        "customer": customer,
        "machine": machine,
        "seats": int(args.seats),
        "edition": edition,
        "issued": issued,
        "expire": expire,
        "features": features,
        "sig": sig,
    }


def write_license_file(path, lic):
    text = json.dumps(lic, ensure_ascii=False, separators=(",", ":"))
    with open(path, "wb") as fp:          # 二进制写入 => 保证 UTF-8 且无 BOM
        fp.write(text.encode("utf-8"))
        fp.write(b"\n")
    return text


# ---------------------------------------------------------------------------
# 校验
# ---------------------------------------------------------------------------
def check_license(path):
    """返回 (ok: bool, lines: list[str])"""
    lines = []
    try:
        with open(path, "rb") as fp:
            raw = fp.read()
    except OSError as exc:
        return False, ["读取文件失败：%s" % exc]

    try:
        text = raw.decode("utf-8-sig")
        lic = json.loads(text)
    except (UnicodeDecodeError, json.JSONDecodeError) as exc:
        return False, ["授权文件格式不对（不是合法 UTF-8 JSON）：%s" % exc]

    if not isinstance(lic, dict):
        return False, ["授权文件格式不对（JSON 顶层应为对象）"]

    ok = True
    v = lic.get("v")
    if v != VERSION:
        lines.append("[失败] 版本号 v=%r，应为 %d" % (v, VERSION))
        ok = False

    customer = lic.get("customer") or ""
    machine = lic.get("machine") or ""
    seats = lic.get("seats")
    edition = lic.get("edition") or ""
    issued = lic.get("issued") or ""
    expire = lic.get("expire") or ""
    features = lic.get("features") or []
    sig = lic.get("sig") or ""

    if not isinstance(features, list):
        lines.append("[失败] features 应为数组")
        ok = False
        features = []

    lines.append("客户    ：%s" % (customer or "（空）"))
    lines.append("机器码  ：%s%s" % (machine or "（空）", "  （站点授权，不限机器）" if machine == "*" else ""))
    lines.append("席位    ：%s" % seats)
    lines.append("版本    ：%s" % (edition or "（空）"))
    lines.append("签发/到期：%s ~ %s" % (issued or "（空）", expire or "（空）"))
    lines.append("功能    ：%s" % (",".join(map(str, features)) if features else "（无）"))

    # 1) 签名
    try:
        seats_int = int(seats)
    except (TypeError, ValueError):
        lines.append("[失败] seats 不是整数")
        return False, lines

    expected = sign(VERSION, customer, machine, seats_int, edition, issued, expire, features)
    if hmac.compare_digest(expected, str(sig).strip().lower()):
        lines.append("签名    ：正确")
    else:
        lines.append("签名    ：不正确（文件可能被改过，或 SECRET 不匹配）")
        ok = False

    # 2) 到期
    try:
        expire_date = datetime.strptime(expire, DATE_FMT).date()
    except ValueError:
        lines.append("到期    ：日期格式不对，应为 yyyy-MM-dd")
        return False, lines

    today = date.today()
    days_left = (expire_date - today).days
    if days_left < 0:
        lines.append("有效期  ：已过期 %d 天（后端会进入只读模式）" % (-days_left))
        ok = False
    else:
        lines.append("有效期  ：未到期，剩 %d 天" % days_left)

    # 3) 机器码格式
    if machine != "*" and isinstance(machine, str) and not MACHINE_RE.match(machine):
        lines.append("机器码  ：格式不合法，应为 ABCD-EFGH-IJKL-MNOP")
        ok = False

    lines.append("")
    lines.append("结论    ：" + ("授权文件有效，可以导入。" if ok else "授权文件无效，不要导入。"))
    return ok, lines


# ---------------------------------------------------------------------------
# 入口
# ---------------------------------------------------------------------------
def main(argv=None):
    # Windows 控制台/重定向下尽量用 UTF-8，避免中文报 UnicodeEncodeError
    for stream in (sys.stdout, sys.stderr):
        try:
            stream.reconfigure(encoding="utf-8", errors="replace")
        except Exception:
            pass

    parser = argparse.ArgumentParser(
        prog="keygen.py",
        description="律衡（lvheng）软件授权文件生成 / 校验工具",
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog=(
            "示例：\n"
            "  python keygen.py --customer \"浙江某某律师事务所\" --machine ABCD-EFGH-IJKL-MNOP "
            "--seats 30 --edition enterprise --expire 2027-11-19 --features contract,approval,client\n"
            "  python keygen.py --customer \"某某律所\" --machine \"*\" --seats 50 --edition enterprise "
            "--expire 2027-12-31 --out site.lic\n"
            "  python keygen.py --check site.lic\n"
            "  python keygen.py --machine-code\n"
        ),
    )
    parser.add_argument("--customer", help="客户名称（律所名），如 浙江某某律师事务所")
    parser.add_argument("--machine", help="机器码，形如 ABCD-EFGH-IJKL-MNOP；站点授权传 \"*\"")
    parser.add_argument("--seats", type=int, help="授权席位（启用账号上限），如 30")
    parser.add_argument("--edition", help="版本：enterprise / standard / basic")
    parser.add_argument("--expire", help="到期日期 yyyy-MM-dd，如 2027-11-19")
    parser.add_argument("--issued", help="签发日期 yyyy-MM-dd，默认今天")
    parser.add_argument("--features", default="", help="功能点，逗号分隔：contract,approval,client,presence")
    parser.add_argument("--out", help="写入 .lic 文件（UTF-8 无 BOM）；不传则打印到屏幕")
    parser.add_argument("--check", metavar="FILE", help="校验一个 .lic 文件（签名 + 到期）")
    parser.add_argument("--machine-code", action="store_true", help="打印本机机器码（开发自测用）")
    args = parser.parse_args(argv)

    if args.check:
        print("校验文件：%s" % args.check)
        print("-" * 60)
        ok, lines = check_license(args.check)
        for line in lines:
            print(line)
        return 0 if ok else 1

    if args.machine_code:
        machine, candidates, mac = local_machine_info()
        print("本机机器码：%s" % machine)
        print("候选集合  ：%s" % ", ".join(candidates))
        print("（本工具用 uuid.getnode() 取单块网卡 %s；多网卡/虚拟网卡宿主上"
              "请以 GET /lv/license/machine 返回为准）" % mac)
        return 0

    if not (args.customer or args.machine or args.seats or args.expire):
        parser.print_help()
        return 2

    lic = build_license(args)
    text = json.dumps(lic, ensure_ascii=False, separators=(",", ":"))
    if args.out:
        write_license_file(args.out, lic)
        print("已写入授权文件：%s" % os.path.abspath(args.out))
        print("机器码：%s%s" % (lic["machine"], "（站点授权）" if lic["machine"] == "*" else ""))
        print("客户  ：%s" % lic["customer"])
        print("席位  ：%d    到期：%s" % (lic["seats"], lic["expire"]))
        print("签名  ：%s" % lic["sig"])
        print()
        print("文件内容（单行 JSON）：")
        print(text)
    else:
        print(text)
    return 0


if __name__ == "__main__":
    sys.exit(main())
