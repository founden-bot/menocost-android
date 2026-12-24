/**
 * The Google Play pictures, from the screens a build's walk kept: node store/render.mjs <dir of screens> <out dir>
 * The icon, the wide picture, the phone's screens under one line each, and the tablet screens as they are.
 */
import { createRequire } from "node:module";
import { existsSync, mkdirSync, readFileSync } from "node:fs";
const TOOLS = `${process.env.HOME}/.founden-tools`;
process.env.PLAYWRIGHT_BROWSERS_PATH ??= `${TOOLS}/browsers`;
const { chromium } = createRequire(`${TOOLS}/node_modules/`)("playwright");
const [raw, out] = process.argv.slice(2);
mkdirSync(out, { recursive: true });
const PLUM = "#9B2F72";
const MARK = "M8 16V8A8 8 0 0 1 16 16Z M16 8H24A8 8 0 0 1 16 16Z M24 16V24A8 8 0 0 1 16 16Z M16 24H8A8 8 0 0 1 16 16Z";
const img = (f) => `data:image/png;base64,${readFileSync(`${raw}/${f}.png`).toString("base64")}`;
const base = `*{margin:0;box-sizing:border-box}body{background:${PLUM};color:#fff;font-family:Roboto,-apple-system,"SF Pro Display",sans-serif;overflow:hidden;-webkit-font-smoothing:antialiased}`;
const phone = (f, words) => `<style>${base}body{width:1080px;height:1920px;text-align:center}h1{height:330px;padding:0 70px;display:flex;align-items:center;justify-content:center;font-size:78px;line-height:1.12;font-weight:600;letter-spacing:-.02em;text-wrap:balance}
.s{width:832px;margin:0 auto;border-radius:52px 52px 0 0;overflow:hidden;box-shadow:0 24px 80px rgba(0,0,0,.28);height:1600px;background:#fff}.s img{width:100%;display:block}</style><h1>${words}</h1><div class=s><img src="${img(f)}"></div>`;
const PHONE = [
  ["today", "Your patch day, and which spot is next"],
  ["refills", "Price and stock today, before you run out"],
  ["symptoms", "Hot flashes before and after a change"],
  ["log", "Log a day in about 20 seconds"],
  ["report", "A report to take to your visit"],
  ["reminder", "Reminders that can keep it private"],
  ["medicine", "Every patch day, and where it was"],
].filter(([f]) => existsSync(`${raw}/${f}.png`));
const pages = [
  ["icon-512", 512, 512, `<style>${base}svg{width:512px;height:512px;display:block}</style><svg viewBox="4 4 24 24"><path fill="#fff" d="${MARK}"/></svg>`],
  ["feature-1024x500", 1024, 500, `<style>${base}body{width:1024px;height:500px;display:flex;align-items:center;padding-left:72px}svg{width:76px;height:76px}.l{width:500px}h1{font-size:58px;line-height:1.08;font-weight:600;letter-spacing:-.02em;margin:22px 0 16px}p{font-size:25px;line-height:1.35;opacity:.92}.p{position:absolute;right:84px;top:56px;width:290px;height:480px;border-radius:26px;overflow:hidden;box-shadow:0 18px 50px rgba(0,0,0,.32)}.p img{width:100%;display:block}</style>
   <div class=l><svg viewBox="8 8 16 16"><path fill="#fff" d="${MARK}"/></svg><h1>Patch days, symptoms and refills</h1><p>A private log for menopause and HRT, with today's refill price</p></div><div class=p><img src="${img("today")}"></div>`],
  ...PHONE.map(([f, words], i) => [`phone-${i + 1}-${f}`, 1080, 1920, phone(f, words)]),
];
const browser = await chromium.launch();
const page = await browser.newPage();
for (const [name, width, height, html] of pages) {
  await page.setViewportSize({ width, height });
  await page.setContent(`<!doctype html><meta charset=utf-8>${html}`, { waitUntil: "load" });
  await page.screenshot(name.startsWith("icon") ? { path: `${out}/${name}.png` } : { path: `${out}/${name}.jpg`, type: "jpeg", quality: 92 });
}
for (const [size, width, height] of [["tablet7", 1200, 1920], ["tablet10", 1600, 2560]]) for (const [i, f] of ["today", "refills", "symptoms"].entries()) {
  if (!existsSync(`${raw}/${size}-${f}.png`)) continue;
  await page.setViewportSize({ width, height });
  await page.setContent(`<body style="margin:0"><img src="${img(`${size}-${f}`)}" style="display:block;width:100%">`, { waitUntil: "load" });
  await page.screenshot({ path: `${out}/${size}-${i + 1}-${f}.jpg`, type: "jpeg", quality: 92 });
}
await browser.close();
console.log(pages.map((p) => p[0]).join(" "));
