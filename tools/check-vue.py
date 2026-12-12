#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""SFC self-check for the Lvheng Vue pages.

Checks a .vue single-file component:
  1. file is UTF-8 without BOM
  2. <template> / <script> / <style> blocks are balanced, in order, and the SFC
     starts with <template>
  3. the <script> body parses as JavaScript (import/export lines stripped, then
     evaluated by `new Function(...)` inside node) -- syntax only, never run
  4. optional: the <template> body compiles with vue-template-compiler

Usage:
  D:\\律衡\\runtime\\python\\python.exe tools\\check-vue.py
  D:\\律衡\\runtime\\python\\python.exe tools\\check-vue.py ruoyi-ui\\src\\views\\...\\Deadline.vue

Exit code 0 = all checks passed.
"""
import os
import re
import subprocess
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
NODE = os.path.join(ROOT, 'node18', 'node.exe')
VTC = os.path.join(ROOT, 'ruoyi-ui', 'node_modules', 'vue-template-compiler')
DEFAULT_VUE = os.path.join(ROOT, 'ruoyi-ui', 'src', 'views', 'lvheng', 'case', 'Deadline.vue')

RUNNER_JS = r"""
const fs = require('fs');
const scriptFile = process.argv[2];
const sfcFile = process.argv[3];
const compilerDir = process.argv[4];
const body = fs.readFileSync(scriptFile, 'utf8');
try {
  new Function(body);
  console.log('JS_PARSE_OK');
} catch (e) {
  console.log('JS_PARSE_FAIL ' + e.message);
  process.exit(2);
}
try {
  const compiler = require(compilerDir);
  const sfc = fs.readFileSync(sfcFile, 'utf8');
  const parsed = compiler.parseComponent(sfc);
  if (!parsed.template) {
    console.log('TEMPLATE_MISSING');
    process.exit(3);
  }
  const res = compiler.compile(parsed.template.content);
  if (res.errors && res.errors.length) {
    console.log('TEMPLATE_FAIL ' + res.errors.join(' | '));
    process.exit(4);
  }
  console.log('TEMPLATE_OK');
} catch (e) {
  console.log('TEMPLATE_SKIP ' + e.message);
}
"""


def count_tag(text, name):
    opens = len(re.findall(r'<%s(?=[\s>])' % name, text))
    closes = len(re.findall(r'</%s>' % name, text))
    return opens, closes


def check_script(path):
    """Parse the <script> body as JS. Returns (ok, message)."""
    with open(path, 'rb') as fh:
        raw = fh.read()
    if raw.startswith(b'\xef\xbb\xbf'):
        return False, 'script has BOM'
    text = raw.decode('utf-8')
    match = re.search(r'<script[^>]*>(.*?)</script>', text, re.S)
    if not match:
        return False, 'script block missing'
    body = match.group(1)
    # ES module syntax is not valid inside new Function(); a .vue script body
    # only needs these two shapes stripped for a syntax-only parse.
    lines = [ln for ln in body.splitlines() if not ln.lstrip().startswith('import ')]
    body = '\n'.join(lines).replace('export default', 'const __sfcDefault =')
    tmp = tempfile.mkdtemp(prefix='lv-vue-check-')
    script_path = os.path.join(tmp, 'script.js')
    runner_path = os.path.join(tmp, 'runner.js')
    with open(script_path, 'w', encoding='utf-8') as fh:
        fh.write(body)
    with open(runner_path, 'w', encoding='utf-8') as fh:
        fh.write(RUNNER_JS)
    try:
        proc = subprocess.run(
            [NODE, runner_path, script_path, path, VTC],
            capture_output=True, text=True, encoding='utf-8', timeout=120
        )
    except OSError as exc:
        return False, 'node not runnable: %s' % exc
    out = ((proc.stdout or '') + '\n' + (proc.stderr or '')).strip()
    lines = [ln.strip() for ln in out.splitlines() if ln.strip()]
    js_line = next((ln for ln in lines if ln.startswith('JS_PARSE_')), out)
    tpl_line = next((ln for ln in lines if ln.startswith('TEMPLATE_')), '')
    ok = proc.returncode == 0 and 'JS_PARSE_OK' in out
    return ok, js_line, tpl_line


def check_file(path):
    print('=== %s ===' % path)
    problems = []
    with open(path, 'rb') as fh:
        raw = fh.read()
    if raw.startswith(b'\xef\xbb\xbf'):
        problems.append('file starts with UTF-8 BOM')
    try:
        text = raw.decode('utf-8')
    except UnicodeDecodeError as exc:
        problems.append('not valid UTF-8: %s' % exc)
        text = raw.decode('utf-8', 'replace')

    stripped = text.strip()
    if not stripped.startswith('<template>'):
        problems.append('SFC does not start with <template>')

    offsets = {}
    for name in ('template', 'script', 'style'):
        opens, closes = count_tag(text, name)
        offsets[name] = text.find('<%s' % name)
        if opens != closes:
            problems.append('<%s> unbalanced: %d open / %d close' % (name, opens, closes))
        if opens == 0:
            problems.append('<%s> block missing' % name)
    order = [offsets['template'], offsets['script'], offsets['style']]
    if order != sorted(order) or min(order) < 0:
        problems.append('block order should be template -> script -> style')

    print('  utf8-no-bom : %s' % ('PASS' if not any('BOM' in p for p in problems) else 'FAIL'))
    print('  blocks      : %s (template/script/style balanced=%s)'
          % ('PASS' if not any('block' in p or 'unbalanced' in p for p in problems) else 'FAIL',
             not any('unbalanced' in p or 'missing' in p for p in problems)))

    js_ok, js_line, tpl_line = check_script(path)
    print('  script js   : %s -> %s' % ('PASS' if js_ok else 'FAIL', js_line))
    if tpl_line:
        print('  template    : %s -> %s' % ('FAIL' if 'FAIL' in tpl_line or 'MISSING' in tpl_line else 'PASS', tpl_line))
    if not js_ok:
        problems.append('script does not parse: %s' % js_line)
    if 'FAIL' in tpl_line or 'MISSING' in tpl_line:
        problems.append('template does not compile: %s' % tpl_line)

    print('  RESULT      : %s' % ('OK' if not problems else 'FAILED'))
    for item in problems:
        print('    - %s' % item)
    return not problems


def main(argv):
    targets = argv[1:] or [DEFAULT_VUE]
    if not os.path.exists(NODE):
        print('node not found at %s' % NODE)
        return 3
    ok = True
    for item in targets:
        path = item if os.path.isabs(item) else os.path.join(ROOT, item)
        if not os.path.exists(path):
            print('missing file: %s' % path)
            ok = False
            continue
        ok = check_file(path) and ok
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main(sys.argv))
