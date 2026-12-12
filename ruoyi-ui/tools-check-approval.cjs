/* 审批中心前端自检：SFC 解析 + Vue2 模板编译 + acorn 脚本解析 + sass 样式编译 + 编码检查
 * 用法：D:/lvheng/node18/node.exe D:/lvheng/ruoyi-ui/tools-check-approval.cjs
 */
const fs = require('fs')
const path = require('path')

const ROOT = 'D:/lvheng/ruoyi-ui'
module.paths.unshift(path.join(ROOT, 'node_modules'))

const sfc = require(path.join(ROOT, 'node_modules/@vue/compiler-sfc'))
const vueCompiler = require(path.join(ROOT, 'node_modules/vue-template-compiler'))
const acorn = require(path.join(ROOT, 'node_modules/acorn'))
const sass = require(path.join(ROOT, 'node_modules/sass'))

const BASE = path.join(ROOT, 'src/views/lvheng/approval')
const files = [
  path.join(BASE, 'components/status.js'),
  path.join(ROOT, 'src/api/lvheng/approval.js'),
  path.join(BASE, 'components/ApprovalTable.vue'),
  path.join(BASE, 'components/ApprovalDetail.vue'),
  path.join(BASE, 'components/ApplyDialog.vue'),
  path.join(BASE, 'GroupPage.vue'),
  path.join(BASE, 'My.vue'),
  path.join(BASE, 'Biz.vue'),
  path.join(BASE, 'Hr.vue'),
  path.join(BASE, 'Fin.vue'),
  path.join(BASE, 'Config.vue'),
  path.join(BASE, 'Settings.vue')
]

let fail = 0
const report = []

function checkJs (label, code) {
  try {
    acorn.parse(code, { ecmaVersion: 2020, sourceType: 'module', allowHashBang: false })
    return []
  } catch (e) {
    fail++
    return [label + ' JS 解析失败: ' + e.message]
  }
}

function checkEncoding (file, buf) {
  const problems = []
  if (buf[0] === 0xef && buf[1] === 0xbb && buf[2] === 0xbf) {
    problems.push('含 UTF-8 BOM')
  }
  const text = buf.toString('utf8')
  if (text.indexOf('\r') > -1) {
    problems.push('含 CRLF 换行')
  }
  if (text.length && !text.endsWith('\n')) {
    problems.push('文件末尾无换行')
  }
  if (problems.length) {
    fail++
  }
  return problems
}

files.forEach(function (file) {
  const rel = path.relative(path.join(ROOT, 'src'), file).replace(/\\/g, '/')
  const buf = fs.readFileSync(file)
  const text = buf.toString('utf8')
  const lines = text.split('\n').length
  const entry = { file: rel, bytes: buf.length, lines: lines, errors: [] }
  entry.errors = entry.errors.concat(checkEncoding(file, buf))

  if (file.endsWith('.js')) {
    entry.errors = entry.errors.concat(checkJs(rel, text))
  } else {
    // 1. @vue/compiler-sfc parse
    const parsed = sfc.parse(text, { filename: file })
    if (parsed.errors && parsed.errors.length) {
      parsed.errors.forEach(function (err) {
        entry.errors.push('compiler-sfc parse: ' + (err.message || String(err)))
      })
      fail++
    }
    const descriptor = parsed.descriptor || {}

    // 2. Vue2 模板编译（vue-template-compiler 与运行时同版本 2.6.12）
    if (descriptor.template) {
      const compiled = vueCompiler.compile(descriptor.template.content)
      if (compiled.errors && compiled.errors.length) {
        compiled.errors.forEach(function (err) {
          entry.errors.push('template: ' + err)
        })
        fail++
      }
      compiled.tips.forEach(function (tip) {
        entry.errors.push('template tip: ' + tip)
      })
      // 3. render / staticRenderFns 函数体语法（new Function 只做语法检查，不执行）
      const fns = [compiled.render].concat(compiled.staticRenderFns || [])
      fns.forEach(function (code, idx) {
        if (!code) {
          return
        }
        try {
          /* eslint-disable no-new-func */
          new Function(code)
        } catch (e) {
          entry.errors.push('render[' + idx + '] 语法: ' + e.message)
          fail++
        }
      })
    } else {
      entry.errors.push('缺少 <template>')
      fail++
    }

    // 4. 脚本块
    if (descriptor.script) {
      entry.errors = entry.errors.concat(checkJs(rel + ' <script>', descriptor.script.content))
    } else {
      entry.errors.push('缺少 <script>')
      fail++
    }

    // 5. 样式块（sass 编译，验证 scss 语法）
    const styles = descriptor.styles || []
    if (!styles.length) {
      entry.errors.push('缺少 <style lang="scss" scoped>')
      fail++
    }
    styles.forEach(function (style, i) {
      if (!style.scoped) {
        entry.errors.push('style[' + i + '] 未加 scoped')
        fail++
      }
      if (style.lang !== 'scss') {
        entry.errors.push('style[' + i + '] lang=' + style.lang + '（应为 scss）')
        fail++
      }
      try {
        sass.renderSync({
          data: style.content,
          includePaths: [path.join(ROOT, 'src')],
          outputStyle: 'expanded'
        })
      } catch (e) {
        entry.errors.push('sass: ' + (e.message || String(e)))
        fail++
      }
    })
  }

  report.push(entry)
})

report.forEach(function (entry) {
  const status = entry.errors.length ? 'FAIL' : 'OK  '
  console.log(status + ' ' + entry.file + '  ' + entry.bytes + ' bytes, ' + entry.lines + ' lines')
  entry.errors.forEach(function (err) {
    console.log('     - ' + err)
  })
})

console.log('')
console.log('files=' + report.length + ' fail=' + fail)
process.exit(fail ? 1 : 0)
