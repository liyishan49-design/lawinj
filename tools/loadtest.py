# -*- coding: utf-8 -*-
"""律衡 RuoYi 并发压测（stdlib，无外部依赖）

用法：
  python loadtest.py                      # 默认 150 并发 × 每个接口 3 轮
  python loadtest.py --users 200 --rounds 5
  python loadtest.py --only law           # 只测法条相关

设计：
  · 先登录一次拿 token，所有线程复用（压测关注服务端吞吐，不是登录并发）
  · 每个接口单独统计：请求数 / 成功数 / 失败数 / p50 / p95 / p99 / RPS
  · 失败样本会打印前 3 条（状态码 + 响应片段），便于定位是限流还是超时
"""
import argparse
import json
import statistics
import sys
import threading
import time
import urllib.error
import urllib.request

BASE = "http://127.0.0.1:18080"


def post_json(path, body, token=None, timeout=60):
    data = json.dumps(body).encode("utf-8")
    req = urllib.request.Request(BASE + path, data=data, method="POST")
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.status, r.read()


def get(path, token=None, timeout=60):
    req = urllib.request.Request(BASE + path)
    if token:
        req.add_header("Authorization", "Bearer " + token)
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.status, r.read()


def login(user="admin", pwd="admin123"):
    code, raw = post_json("/login", {"username": user, "password": pwd})
    j = json.loads(raw.decode("utf-8"))
    if j.get("code") != 200:
        raise SystemExit("登录失败：" + str(j.get("msg")))
    return j["token"]


CASES = {
    "lawst":   ("/lv/law/stats", 8000),
    "law":     ("/lv/law/list?q=%E5%8A%B3%E5%8A%A8%E5%90%88%E5%90%8C%E6%B3%95&pageNum=1&pageSize=20", 120),
    "lawart":  ("/lv/law/173/articles?no=577", 300),
    "lawchk":  ("/lv/law/check?law=%E6%B0%91%E6%B3%95%E5%85%B8&no=577", 300),
    "lawsrch": ("/lv/law/search?q=%E8%BF%9D%E7%BA%A6%E9%87%91&limit=20", 120),
    "contract":("/lv/contract/list?pageNum=1&pageSize=10", 120),
    "review":  ("/lv/review/history?pageNum=1&pageSize=10", 120),
    "caseup":  ("/lv/case/upcoming?days=30", 120),
    "caseconf":("/lv/case/conflict?party=%E5%BC%A0%E4%B8%89", 120),
    "history": ("/lv/history/list?pageNum=1&pageSize=10", 120),
    "quota":   ("/lv/ai/quota", 200),
}


def hit(path, token, errs, stop):
    t0 = time.perf_counter()
    try:
        code, _ = get(path, token, timeout=30)
        dt = time.perf_counter() - t0
        if code == 200:
            return dt
        errs.append("HTTP %d" % code)
    except urllib.error.HTTPError as e:
        errs.append("HTTP %d %s" % (e.code, e.read()[:120]))
    except Exception as e:
        errs.append(type(e).__name__ + ": " + str(e)[:80])
    return None


def run_case(name, path, users, rounds, token):
    samples, errs = [], []
    lock = threading.Lock()

    def worker():
        for _ in range(rounds):
            dt = hit(path, token, errs, None)
            if dt is not None:
                with lock:
                    samples.append(dt)

    t0 = time.perf_counter()
    threads = [threading.Thread(target=worker) for _ in range(users)]
    for t in threads:
        t.start()
    for t in threads:
        t.join()
    wall = time.perf_counter() - t0

    total = users * rounds
    ok = len(samples)
    fail = total - ok
    if samples:
        s = sorted(samples)
        p50 = s[int(len(s) * 0.50)] * 1000
        p95 = s[min(len(s) - 1, int(len(s) * 0.95))] * 1000
        p99 = s[min(len(s) - 1, int(len(s) * 0.99))] * 1000
        avg = statistics.mean(s) * 1000
    else:
        p50 = p95 = p99 = avg = 0.0

    return {
        "name": name, "total": total, "ok": ok, "fail": fail,
        "avg_ms": round(avg, 1), "p50": round(p50, 1), "p95": round(p95, 1), "p99": round(p99, 1),
        "wall_s": round(wall, 2), "rps": round(total / wall, 1) if wall else 0,
        "errs": errs[:3],
    }


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--users", type=int, default=150)
    ap.add_argument("--rounds", type=int, default=3)
    ap.add_argument("--only", default="")
    args = ap.parse_args()

    token = login()
    print("登录成功，token 长度 %d；并发 %d × 每接口 %d 轮\n" % (len(token), args.users, args.rounds))

    rows = []
    for name, (path, _w) in CASES.items():
        if args.only and args.only not in name:
            continue
        r = run_case(name, path, args.users, args.rounds, token)
        rows.append(r)
        flag = "OK " if r["fail"] == 0 else "!! "
        print("%s%-9s 请求 %4d 成功 %4d 失败 %3d | avg %7.1fms p50 %7.1f p95 %7.1f p99 %7.1f | %6.1f req/s"
              % (flag, r["name"], r["total"], r["ok"], r["fail"], r["avg_ms"], r["p50"], r["p95"], r["p99"], r["rps"]))
        for e in r["errs"]:
            print("      失败样本：", e)

    bad = [r for r in rows if r["fail"] > 0]
    slow = [r for r in rows if r["p95"] > 1000]
    print("\n汇总：接口 %d 个，失败 %d 个，p95 超 1s 的 %d 个" % (len(rows), len(bad), len(slow)))
    if bad or slow:
        sys.exit(1)


if __name__ == "__main__":
    main()
