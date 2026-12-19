const {chromium}=require('playwright');const D='/tmp/claude-0/s/026085062371/scratchpad';
(async()=>{const b=await chromium.launch();const p=await b.newPage();
p.on('pageerror',e=>console.log('ERR',e.message));
await p.route(/fonts\.g/,r=>r.abort());
await p.goto('file://'+D+'/pdf/die_exp.html');await p.waitForTimeout(800);
const info=await p.evaluate(()=>{const g=DIE.G;
  // лист 1: чертёж с размерами, 1:1
  const svg1=DIE.svgFlat(g,true);
  // лист 2: только рез и биговка для плоттера/штанцмейкера, 1:1, поле 10 мм
  const m=10, W=g.X+2*m, H=g.Y+2*m, ox=g.W+m, oy=g.top+m;
  const ln=(l,c,d)=>`<line x1="${(l[0]+ox).toFixed(2)}" y1="${(l[1]+oy).toFixed(2)}" x2="${(l[2]+ox).toFixed(2)}" y2="${(l[3]+oy).toFixed(2)}" stroke="${c}" stroke-width="0.3"${d?' stroke-dasharray="4 2"':''} stroke-linecap="round"/>`;
  const svg2=`<svg xmlns="http://www.w3.org/2000/svg" width="${W}mm" height="${H}mm" viewBox="0 0 ${W} ${H}">${g.cr.map(l=>ln(l,'#00a0e0',1)).join('')}${g.cut.map(l=>ln(l,'#e3001b',0)).join('')}</svg>`;
  return {svg1,svg2,X:g.X,Y:g.Y,W,H,L:g.L,Wd:g.W,Hh:g.H};});
const mm=v=>v.toFixed(2)+'mm';
const head=(w,h)=>`<!doctype html><html><head><meta charset="utf-8"><style>@page{size:${mm(w)} ${mm(h)};margin:0}html,body{margin:0}svg{display:block}.t{position:absolute;font:12px Arial,sans-serif;color:#13242e}</style></head><body>`;
const m1=info.svg1.match(/viewBox="0 0 ([\d.]+) ([\d.]+)"/); const w1=+m1[1],h1=+m1[2]+16;
const stamp=`<div class="t" style="left:10mm;top:${(+m1[2]+2).toFixed(1)}mm">Штамп папки для тетрадей ёжика · развёртка ${info.X} × ${info.Y} мм · внутри ${info.L} × ${info.Wd} × ${info.Hh} мм · гофрокартон E 1,5 мм · масштаб 1:1 · чёрный — рез, малиновый пунктир — биговка</div>`;
await p.setContent(head(w1,h1)+info.svg1+stamp+'</body></html>');await p.waitForTimeout(300);
await p.pdf({path:D+'/pdf/p1.pdf',width:mm(w1),height:mm(h1),printBackground:true});
await p.setContent(head(info.W,info.H)+info.svg2+'</body></html>');await p.waitForTimeout(300);
await p.pdf({path:D+'/pdf/p2.pdf',width:mm(info.W),height:mm(info.H),printBackground:true});
console.log(JSON.stringify({X:info.X,Y:info.Y,w1,h1,W:info.W,H:info.H}));await b.close()})();
