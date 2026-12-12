/* 律衡 · 真 Word 修订稿命令行工具
 *
 * 读取审查结果 JSON，生成带 w:ins / w:del 修订痕迹的 .docx。
 * 浏览器端复用同一份生成器（ruoyi-ui/public/lvheng/js/docx-writer.js），
 * 保证「页面导出」和「命令行导出」产物结构一致。
 *
 * 用法：
 *   node tools\docx-revision.js --in review.json --out 修订稿.docx
 *   node tools\docx-revision.js --selftest
 *
 * 输入 JSON：{ title?, author?, text, findings:[{name,clauseLabel,level,excerpt,advice,why}] }
 */
const fs = require('fs');
const path = require('path');
const LvDocx = require(path.join(__dirname, '..', 'ruoyi-ui', 'public', 'lvheng', 'js', 'docx-writer.js'));

function arg(name, def) {
  const i = process.argv.indexOf('--' + name);
  return i >= 0 && process.argv[i + 1] ? process.argv[i + 1] : def;
}

async function writeDocx(payload, out) {
  const blob = LvDocx.buildRevisionDocx(payload);
  const buf = Buffer.from(await blob.arrayBuffer());
  fs.mkdirSync(path.dirname(path.resolve(out)), { recursive: true });
  fs.writeFileSync(out, buf);
  return buf.length;
}

async function main() {
  if (process.argv.includes('--selftest')) {
    const payload = {
      title: '自检 · 合同审查修订稿',
      text: '第一条 本合同租赁期限为一年。\n第二条 乙方应在收到货物后 30 日内付款。\n第三条 争议由甲方所在地法院管辖。',
      findings: [
        { name: '租期约定不明', clauseLabel: '第一条', level: 'mid', excerpt: '租赁期限为一年', advice: '租赁期限自 2026 年 12 月 1 日起至 2027 年 11 月 30 日止，共十二个月', why: '起止日不明易生争议' },
        { name: '付款期限过长', clauseLabel: '第二条', level: 'high', excerpt: '收到货物后 30 日内付款', advice: '收到货物并验收合格后 10 日内付款', why: '回款周期过长' },
      ],
    };
    const out = path.join(__dirname, '..', '_buildtemp', 'docx-selftest.docx');
    const size = await writeDocx(payload, out);
    console.log('SELFTEST_OK', out, size);
    return;
  }

  const inFile = arg('in');
  const outFile = arg('out', path.join(__dirname, '..', '_buildtemp', '合同修订稿.docx'));
  if (!inFile) {
    console.error('缺少 --in review.json（或使用 --selftest）');
    process.exit(2);
  }
  const payload = JSON.parse(fs.readFileSync(inFile, 'utf8'));
  const size = await writeDocx(payload, outFile);
  console.log('DOCX_OK', outFile, size, 'findings=' + ((payload.findings || []).length));
}

main().catch((e) => {
  console.error('DOCX_FAIL', e && e.stack ? e.stack : e);
  process.exit(1);
});
