#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""期限计算逻辑的运行时验证：抽出 Deadline.vue 的 <script>，在 node 里实例化组件并调用 calc()，
对比页面算出的到期日与预期值（含周末顺延）。仅用于自检，不参与构建。"""
import json
import os
import re
import subprocess
import sys
import tempfile

UI = os.path.dirname(os.path.abspath(__file__))
UI = os.path.join(UI, '..', 'ruoyi-ui')
VUE = os.path.join(UI, 'src', 'views', 'lvheng', 'case', 'Deadline.vue')
NODE = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'node18', 'node.exe')
NODE = os.path.abspath(NODE)

src = open(VUE, encoding='utf-8').read()
m = re.search(r'<script>(.*?)</script>', src, re.S)
script = m.group(1)
body = '\n'.join(l for l in script.splitlines() if not l.strip().startswith('import '))
body = body.replace('export default', 'return', 1)

JS = r"""
const component = (function(){ %s })();
const vm = Object.assign({}, component.data());
vm.$message = { success(){}, error(){} };
vm.$set = (o,k,v) => { o[k] = v; };
for (const k of Object.keys(component.methods || {})) vm[k] = component.methods[k];
for (const k of Object.keys(component.computed || {})) {
  Object.defineProperty(vm, k, { get: component.computed[k], configurable: true });
}
function run(start, type, nextDay, days) {
  vm.form.start = start; vm.form.type = type; vm.form.nextDay = nextDay;
  if (days != null) vm.form.days = days;
  vm.calc();
  return { due: vm.result && vm.result.due, raw: vm.result && vm.result.rawDue,
           shift: vm.result && vm.result.shiftDays, left: vm.leftDays, level: vm.leftLevel,
           total: vm.result && vm.result.total };
}
const cases = [
  ['2026-11-19', 'appealJudge', true, null],
  ['2026-11-20', 'appealJudge', true, null],
  ['2026-11-20', 'appealJudge', false, null],
  ['2026-11-19', 'appealOrder', true, null],
  ['2026-11-13', 'answer', true, null],
  ['2026-11-19', 'evidence', true, 7],
  ['2026-11-19', 'enforce', false, null],
  ['2026-11-01', 'custom', true, 40]
];
console.log(JSON.stringify(cases.map(c => Object.assign({ in: c }, run(c[0], c[1], c[2], c[3])))));
""" % body

fd, path = tempfile.mkstemp(suffix='.js')
os.close(fd)
open(path, 'w', encoding='utf-8').write(JS)
try:
    out = subprocess.run([NODE, path], capture_output=True, text=True, encoding='utf-8')
finally:
    os.unlink(path)
if out.returncode != 0:
    print('NODE FAIL rc=%s' % out.returncode)
    print(out.stdout)
    print(out.stderr[:4000])
    sys.exit(1)
rows = json.loads(out.stdout.strip().splitlines()[-1])
expect = {
    ('appealJudge', '2026-11-19', True): ('2026-12-04', '2026-12-04', 0),
    ('appealJudge', '2026-11-20', True): ('2026-12-07', '2026-12-05', 2),
    ('appealJudge', '2026-11-20', False): ('2026-12-04', '2026-12-04', 0),
}
fail = 0
for r in rows:
    key = (r['in'][1], r['in'][0], r['in'][2])
    mark = ''
    if key in expect:
        due, raw, shift = expect[key]
        ok = (r['due'], r['raw'], r['shift']) == (due, raw, shift)
        mark = 'OK' if ok else 'MISMATCH(exp %s/%s/%s)' % (due, raw, shift)
        fail += 0 if ok else 1
    print('%-12s %s next=%s days=%s -> raw=%s due=%s shift=%s left=%s %s %s'
          % (r['in'][1], r['in'][0], r['in'][2], r['in'][3], r['raw'], r['due'],
             r['shift'], r['left'], r['level'], mark))
print('RESULT:', 'OK' if fail == 0 else 'FAIL(%d)' % fail)
sys.exit(0 if fail == 0 else 1)
