/**
 * 单文件 .vue 结构自检：解析 SFC + 编译 template + 抽出 style lang 检查
 * 用法：D:\律衡\node18\node.exe tools/check-vue.js src/views/lvheng/approval/My.vue [...]
 */
const fs = require('fs')
const path = require('path')
const compiler = require('@vue/compiler-sfc')
const tpl = require('vue-template-compiler')

let bad = 0
for (const rel of process.argv.slice(2)) {
  const file = path.resolve(process.cwd(), rel)
  const src = fs.readFileSync(file, 'utf8')
  const out = { file: rel }
  try {
    const { descriptor, errors } = compiler.parse(src, { filename: file })
    if (errors && errors.length) throw new Error('SFC 解析：' + errors.map(e => e.message || e).join('; '))
    if (!descriptor.template) throw new Error('没有 template')
    const compiled = tpl.compile(descriptor.template.content)
    if (compiled.errors && compiled.errors.length) throw new Error('模板编译：' + compiled.errors.join('; '))
    out.templateOk = true
    out.styleLangs = (descriptor.styles || []).map(s => s.lang || 'css')
    out.hasScript = !!descriptor.script
    out.lines = src.split('\n').length
    out.ok = true
  } catch (e) {
    out.ok = false
    out.error = String(e.message || e)
    bad++
  }
  console.log(JSON.stringify(out))
}
process.exit(bad ? 1 : 0)
