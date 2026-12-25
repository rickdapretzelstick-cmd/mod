// Looks at clips in the built viewer page (tools/build_anim_viewer.py writes build/anim_viewer.html), without opening it:
//   node tools/anim_viewer/sheet.js <group/name> <out.png> [ms,ms,...|-] [views] [--dist 6] [--before]
//   node tools/anim_viewer/sheet.js --check <prefix>
const { chromium } = require('playwright');
const fs = require('fs'), path = require('path');
(async () => {
  const args = process.argv.slice(2), take = f => { const i = args.indexOf(f); return i < 0 ? null : args.splice(i, 2)[1]; };
  const flag = f => { const i = args.indexOf(f); if (i >= 0) args.splice(i, 1); return i >= 0; };
  const dist = +(take('--dist') || 0), html = take('--html') || path.join(__dirname, '../../build/anim_viewer.html'), before = flag('--before'), checks = flag('--check');
  const browser = await chromium.launch({ args: ['--use-gl=swiftshader', '--enable-webgl', '--ignore-gpu-blocklist'] });
  try {
    const page = await browser.newPage({ viewport: { width: 900, height: 700 } });
    page.on('pageerror', e => { console.error('page error:', e.message); process.exitCode = 1; });
    await page.goto('file://' + path.resolve(html));
    await page.waitForFunction(() => window.jjkSheet, null, { timeout: 20000 });
    if (checks) {
      for (const c of await page.evaluate(q => jjkCheck(q).map(c => ({ id: c.id, issues: c.issues.map(i => `${Math.round(i.from)}-${Math.round(i.to)} ${i.text}`) })), args[0] || ''))
        console.log(c.id + (c.issues.length ? '\n    ' + c.issues.join('\n    ') : '  ok'));
      return;
    }
    const [id, out, times, views] = args;
    if (before) await page.evaluate(() => { state.before = true; });  // (the old clip in red glass, where it differs)
    const url = await page.evaluate(([id, t, v, d]) => jjkSheet(id, t, v, 300, d),
      [id, times && times !== '-' ? times.split(',').map(Number) : null, (views || '34,front,side,top').split(','), dist]);
    if (!url) throw new Error('no clip ' + id);
    fs.writeFileSync(out, Buffer.from(url.split(',')[1], 'base64'));
  } finally { await browser.close(); }
})().catch(e => { console.error(e.message); process.exit(1); });
