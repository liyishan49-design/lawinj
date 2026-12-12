# -*- coding: utf-8 -*-
"""扫描后端 fat jar、前端 node_modules、运行时组件，产出 SBOM 原始数据 sbom.json。"""
import json
import os
import re
import zipfile
from pathlib import Path

ROOT = Path(r'D:\律衡')
M2 = ROOT / 'm2repo'
FATJAR = ROOT / 'ruoyi' / 'ruoyi-admin' / 'target' / 'ruoyi-admin.jar'
UI = ROOT / 'ruoyi-ui'
OUT = ROOT / 'tools' / 'sbom.json'

PERMISSIVE = ('mit', 'apache', 'bsd', 'eclipse public license', 'epl', 'isc', 'public domain',
              'creative commons', 'cc0', 'unlicense', 'zlib', 'wtfpl', 'mpl')
COPYLEFT = ('gpl', 'lgpl', 'agpl', 'sspl', 'rsal', 'epl-1.0', 'cddl')

# 本地仓库 pom 未声明 <licenses> 的常见组件，按官方仓库公开声明补齐（以官方仓库为准）
CURATED = {
    'commons-codec': 'Apache-2.0', 'commons-collections4': 'Apache-2.0',
    'commons-compress': 'Apache-2.0', 'commons-io': 'Apache-2.0',
    'commons-lang3': 'Apache-2.0', 'commons-logging': 'Apache-2.0',
    'commons-math3': 'Apache-2.0', 'commons-pool2': 'Apache-2.0',
    'jackson-dataformat-yaml': 'Apache-2.0', 'jackson-datatype-jsr310': 'Apache-2.0',
    'jakarta.xml.bind-api': 'EDL 1.0（BSD 类）',
    'jjwt-api': 'Apache-2.0', 'jjwt-impl': 'Apache-2.0', 'jjwt-jackson': 'Apache-2.0',
    'jul-to-slf4j': 'MIT', 'slf4j-api': 'MIT',
    'logback-classic': 'EPL-1.0 / LGPL-2.1', 'logback-core': 'EPL-1.0 / LGPL-2.1',
    'mybatis': 'Apache-2.0', 'mybatis-spring': 'Apache-2.0',
    'mybatis-spring-boot-autoconfigure': 'Apache-2.0', 'mybatis-spring-boot-starter': 'Apache-2.0',
    'netty-buffer': 'Apache-2.0', 'netty-codec-base': 'Apache-2.0', 'netty-codec-dns': 'Apache-2.0',
    'netty-common': 'Apache-2.0', 'netty-handler': 'Apache-2.0', 'netty-resolver': 'Apache-2.0',
    'netty-resolver-dns': 'Apache-2.0', 'netty-transport': 'Apache-2.0',
    'netty-transport-native-unix-common': 'Apache-2.0',
    'oshi-common': 'Apache-2.0', 'oshi-core': 'Apache-2.0',
    'ruoyi-common': 'MIT', 'ruoyi-framework': 'MIT', 'ruoyi-generator': 'MIT',
    'ruoyi-quartz': 'MIT', 'ruoyi-system': 'MIT',
    'spring-boot-jarmode-tools': 'Apache-2.0', 'spring-data-commons': 'Apache-2.0',
    'spring-data-keyvalue': 'Apache-2.0', 'spring-data-redis': 'Apache-2.0',
    'springdoc-openapi-starter-common': 'Apache-2.0',
    'springdoc-openapi-starter-webmvc-api': 'Apache-2.0',
    'springdoc-openapi-starter-webmvc-ui': 'Apache-2.0',
    'swagger-annotations-jakarta': 'Apache-2.0', 'swagger-core-jakarta': 'Apache-2.0',
    'swagger-models-jakarta': 'Apache-2.0', 'velocity-engine-core': 'Apache-2.0',
}



def family(license_text):
    t = (license_text or '').lower()
    if not t:
        return 'unknown'
    if 'affero' in t or 'agpl' in t:
        return 'AGPL 系（强传染，需重点确认）'
    if 'lgpl' in t or 'lesser general' in t:
        return 'LGPL 系（弱传染，动态链接可用）'
    if 'gpl' in t:
        return 'GPL 系（强传染，需确认）'
    if 'sspl' in t or 'server side public' in t or 'rsal' in t:
        return 'SSPL/RSAL（商用受限）'
    if 'eclipse public license' in t or 'epl' in t:
        return 'EPL 系（弱传染）'
    if 'mozilla' in t or 'mpl' in t:
        return 'MPL 系（文件级传染）'
    if 'apache' in t:
        return 'Apache-2.0'
    if 'mit' in t:
        return 'MIT'
    if 'bsd' in t:
        return 'BSD'
    if 'cddl' in t:
        return 'CDDL'
    if 'edl' in t:
        return 'EDL 1.0（BSD 类，宽松）'
    if 'isc' in t:
        return 'ISC（宽松）'
    if 'public domain' in t or 'cc0' in t or 'unlicense' in t:
        return '公共领域'
    return '其他'


def index_m2():
    idx = {}
    for dirpath, _dirnames, filenames in os.walk(M2):
        for fn in filenames:
            if fn.endswith('.jar') or fn.endswith('.pom'):
                idx.setdefault(fn, os.path.join(dirpath, fn))
    return idx


def pom_licenses(pom_path):
    try:
        import re as _re
        text = Path(pom_path).read_text(encoding='utf-8', errors='ignore')
    except Exception:
        return '', ''
    block = _re.search(r'<licenses>(.*?)</licenses>', text, _re.S)
    if not block:
        parent = _re.search(r'<parent>(.*?)</parent>', text, _re.S)
        return ('', '')
    names = _re.findall(r'<name>\s*(.*?)\s*</name>', block.group(1), _re.S)
    urls = _re.findall(r'<url>\s*(.*?)\s*</url>', block.group(1), _re.S)
    return (names[0] if names else ''), (urls[0] if urls else '')


def scan_backend():
    z = zipfile.ZipFile(FATJAR)
    libs = sorted({n.split('/')[-1] for n in z.namelist()
                   if n.startswith('BOOT-INF/lib/') and n.endswith('.jar')})
    idx = index_m2()
    rows = []
    for lib in libs:
        path = idx.get(lib, '')
        artifact = version = group = ''
        lic_name = lic_url = ''
        if path:
            p = Path(path)
            version = p.parent.name
            artifact = p.parent.parent.name
            try:
                rel = p.parent.parent.parent.relative_to(M2)
                group = '.'.join(rel.parts)
            except Exception:
                group = ''
            pom = p.parent / ('%s-%s.pom' % (artifact, version))
            if pom.exists():
                lic_name, lic_url = pom_licenses(pom)
        if not artifact:
            m = re.match(r'^(.*?)-(\d[\w.\-]*)$', lib[:-4])
            if m:
                artifact, version = m.group(1), m.group(2)
        if not lic_name and artifact in CURATED:
            lic_name = CURATED[artifact]
        rows.append({
            'jar': lib, 'group': group, 'artifact': artifact, 'version': version,
            'license': lic_name, 'licenseUrl': lic_url, 'family': family(lic_name),
            'scope': 'backend',
        })
    return rows


def scan_frontend():
    pkg_path = UI / 'package.json'
    pkg = json.loads(pkg_path.read_text(encoding='utf-8'))
    deps = {}
    for key in ('dependencies', 'devDependencies'):
        for name, ver in (pkg.get(key) or {}).items():
            deps[name] = {'version': ver, 'kind': key}
    rows = []
    for name, meta in sorted(deps.items()):
        pj = UI / 'node_modules' / name / 'package.json'
        lic = ''
        real_ver = meta['version']
        if pj.exists():
            try:
                data = json.loads(pj.read_text(encoding='utf-8'))
                lic = data.get('license') or ''
                if isinstance(lic, dict):
                    lic = lic.get('type', '')
                if not lic and data.get('licenses'):
                    first = data['licenses'][0]
                    lic = first.get('type', '') if isinstance(first, dict) else str(first)
                real_ver = data.get('version', real_ver)
            except Exception:
                pass
        rows.append({
            'name': name, 'version': real_ver, 'license': lic, 'family': family(lic),
            'scope': meta['kind'], 'installed': pj.exists(),
        })
    return rows


def scan_runtime():
    return [
        {'name': 'RuoYi-Vue（若依后台框架）', 'version': '3.9.2', 'license': 'MIT',
         'use': '后端基础框架（权限、菜单、代码生成）', 'note': '保留原版权声明即可商用'},
        {'name': 'Element UI', 'version': '2.15.x', 'license': 'MIT',
         'use': '前端组件库', 'note': '随前端打包，无须开源自有代码'},
        {'name': 'Vue.js', 'version': '2.7.x', 'license': 'MIT', 'use': '前端框架', 'note': ''},
        {'name': 'OpenJDK 17 (Temurin)', 'version': '17.0.12', 'license': 'GPLv2 + Classpath Exception',
         'use': 'Java 运行时', 'note': 'CE 例外允许随应用分发，无须开源业务代码'},
        {'name': 'MySQL Community Server', 'version': '8.0.40', 'license': 'GPLv2',
         'use': '数据库服务', 'note': '★ 随包分发即属分发 GPL 软件；建议由买方自行安装或另购商业授权'},
        {'name': 'MySQL Connector/J', 'version': '9.7.0', 'license': 'GPLv2 + FOSS Exception',
         'use': 'JDBC 驱动', 'note': 'FOSS 例外允许随开源/商业应用分发，通常无须开源业务代码，但需保留声明'},
        {'name': 'Redis', 'version': '5.0.14', 'license': 'BSD-3-Clause', 'use': '缓存与会话',
         'note': '5.x 为 BSD；7.4 起改为 RSALv2/SSPL，升级需注意'},
        {'name': 'Microsoft Edge WebView2 Runtime', 'version': '系统自带', 'license': 'Microsoft 可再分发许可',
         'use': '客户端内嵌浏览器', 'note': '随 Windows 分发需遵守微软再分发条款'},
        {'name': 'Microsoft.Web.WebView2 SDK', 'version': '1.0.4370.26', 'license': 'Microsoft 许可',
         'use': '客户端 SDK（DLL）', 'note': '允许随应用分发'},
    ]


if __name__ == '__main__':
    be = scan_backend()
    fe = scan_frontend()
    rt = scan_runtime()
    data = {'backend': be, 'frontend': fe, 'runtime': rt}
    OUT.write_text(json.dumps(data, ensure_ascii=False, indent=1), encoding='utf-8')
    print('backend', len(be), 'frontend', len(fe), 'runtime', len(rt))
    from collections import Counter
    print('BE licenses:', Counter(r['family'] for r in be).most_common())
    print('FE licenses:', Counter(r['family'] for r in fe).most_common())
    print('BE unknown:', [r['jar'] for r in be if r['family'] == 'unknown'])
    print('FE unknown:', [r['name'] for r in fe if r['family'] == 'unknown'])
