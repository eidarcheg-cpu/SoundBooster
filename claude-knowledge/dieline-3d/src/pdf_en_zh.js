const {chromium}=require('playwright');const D='/tmp/claude-0/s/026085062371/scratchpad';
const lang=process.argv[2];
const TX={
 en:{f1:(i)=>`Die line · folder for 4 “Hedgehog Notebook” workbooks 197 × 260 mm · flat size ${i.X} × ${i.Y} mm · inside ${i.L} × ${i.Wd} × ${i.Hh} mm · E-flute corrugated board 1.5 mm · scale 1:1 · black = cut, magenta dashed = crease · hinge corner: creases C–Q and C–P at 45°, cut P–Q, slits above Q and below C`,
     f2:(i)=>`Scale 1:1 · flat size ${i.X} × ${i.Y} mm · red = cut · blue dashed = crease`},
 zh:{f1:(i)=>`刀版图 · 4本“刺猬练习册”(197 × 260 毫米)收纳文件夹 · 展开尺寸 ${i.X} × ${i.Y} 毫米 · 内尺寸 ${i.L} × ${i.Wd} × ${i.Hh} 毫米 · E瓦楞纸板 1.5 毫米 · 比例 1:1 · 黑色实线 = 切线,品红虚线 = 压痕线 · 铰链角:C–Q 与 C–P 为 45° 压痕线,P–Q 为切线,Q 点以上及 C 点以下为切缝`,
     f2:(i)=>`比例 1:1 · 展开尺寸 ${i.X} × ${i.Y} 毫米 · 红色 = 切线 · 蓝色虚线 = 压痕线`}}[lang];
(async()=>{const b=await chromium.launch();const p=await b.newPage();
p.on('pageerror',e=>console.log('ERR',e.message));
await p.route(/fonts\.g/,r=>r.abort());
await p.goto(`file://${D}/pdf/die_${lang}.html`);await p.waitForTimeout(800);
const info=await p.evaluate(()=>{const g=DIE.G;const svg1=DIE.svgFlat(g,true);
  const m=10, W=g.X+2*m, H=g.Y+2*m+6, ox=g.W+m, oy=g.top+m;
  const ln=(l,c,d)=>`<line x1="${(l[0]+ox).toFixed(2)}" y1="${(l[1]+oy).toFixed(2)}" x2="${(l[2]+ox).toFixed(2)}" y2="${(l[3]+oy).toFixed(2)}" stroke="${c}" stroke-width="0.3"${d?' stroke-dasharray="4 2"':''} stroke-linecap="round"/>`;
  const svg2=`<svg xmlns="http://www.w3.org/2000/svg" width="${W}mm" height="${H}mm" viewBox="0 0 ${W} ${H}">${g.cr.map(l=>ln(l,'#00a0e0',1)).join('')}${g.cut.map(l=>ln(l,'#e3001b',0)).join('')}</svg>`;
  return {svg1,svg2,X:g.X,Y:g.Y,W,H,L:g.L,Wd:g.W,Hh:g.H};});
const mm=v=>v.toFixed(2)+'mm';
const head=(w,h)=>`<!doctype html><html><head><meta charset="utf-8"><style>@page{size:${mm(w)} ${mm(h)};margin:0}html,body{margin:0}svg{display:block}.t{position:absolute;font:13px Arial,'WenQuanYi Zen Hei',sans-serif;color:#13242e}</style></head><body>`;
const m1=info.svg1.match(/viewBox="0 0 ([\d.]+) ([\d.]+)"/); const w1=+m1[1],h1=+m1[2]+16;
await p.setContent(head(w1,h1)+info.svg1+`<div class="t" style="left:10mm;right:10mm;top:${(+m1[2]+2).toFixed(1)}mm">${TX.f1(info)}</div></body></html>`);await p.waitForTimeout(400);
await p.pdf({path:`${D}/pdf/${lang}1.pdf`,width:mm(w1),height:mm(h1),printBackground:true});
await p.setContent(head(info.W,info.H)+info.svg2+`<div class="t" style="left:10mm;top:${(info.H-7).toFixed(1)}mm">${TX.f2(info)}</div></body></html>`);await p.waitForTimeout(400);
await p.pdf({path:`${D}/pdf/${lang}2.pdf`,width:mm(info.W),height:mm(info.H),printBackground:true});
await b.close()})();
