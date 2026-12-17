import { chromium } from 'playwright';
const video = process.argv[2];
const browser = await chromium.launch({ executablePath: '/usr/local/bin/google-chrome' });
const ctx = await browser.newContext({ viewport: { width: 1400, height: 760 }, ...(video ? { recordVideo: { dir: video, size: { width: 1400, height: 760 } } } : {}) });
const page = await ctx.newPage();
await page.goto('http://127.0.0.1:8093/terminal.html'); await page.waitForTimeout(1500);
const msg = async (label) => {
  const f = await page.evaluate(() => window.__last ? window.__last.fields : {});
  const tx = await page.textContent('#tx'); console.log(`[${label}] ${tx} :: info="${(f.INFOMSG||'').trim()}" err="${(f.ERRMSG||'').trim()}"`);
};
const move = async (sel) => { const b = await page.locator(sel).boundingBox(); await page.mouse.move(b.x + b.width / 2, b.y + b.height / 2, { steps: 15 }); await page.waitForTimeout(250); };
const type = async (name, text) => { await move('#in-' + name); await page.click('#in-' + name); await page.fill('#in-' + name, ''); await page.type('#in-' + name, text, { delay: 120 }); await page.waitForTimeout(400); };
const key = async (k) => { await move('#k-' + k); await page.click('#k-' + k); await page.waitForTimeout(1500); };
await msg('start');
await type('TRTSEL6', 'U'); await key('ENTER'); await msg('U on 06');
const desc = await page.$('#in-TRTDSC6') ? 'TRTDSC6' : (await page.$('#in-TRTYPD6') ? 'TRTYPD6' : null); console.log('desc field', desc);
if (desc) { await type(desc, 'REVERSAL'); await key('ENTER'); await msg('edited'); await key('PF10'); await msg('PF10 save'); }
await type('TRTSEL7', 'D'); await key('ENTER'); await msg('D on 07'); await key('PF10'); await msg('PF10 delete');
await key('PF2'); await msg('PF2 add');
await type('TRTYPCD', '08'); await key('ENTER'); await msg('08 enter');
await key('PF5'); await msg('PF5 add');
if (await page.$('#in-TRTYDSC')) { await type('TRTYDSC', 'CASH BACK REWARD'); await key('ENTER'); await msg('desc enter'); await key('PF5'); await msg('PF5 save'); }
await key('PF3'); await msg('PF3');
await type('TRTYPE', '08'); await key('ENTER'); await msg('filter 08');
await page.waitForTimeout(1500);
await page.screenshot({ path: '/tmp/demo-end.png' });
await ctx.close(); await browser.close();
if (video) console.log('video', await page.video().path());
