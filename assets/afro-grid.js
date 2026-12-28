window.addEventListener('load',function(){setTimeout(function(){
var v=[].slice.call(document.querySelectorAll('table.voucher'));if(!v.length)return;
var st=document.createElement('style');st.textContent='@page{size:A4;margin:5mm}body{margin:0;background:#fff}.pg{width:194mm;height:284mm;display:grid;overflow:hidden;page-break-after:always;margin:auto}.cel{overflow:hidden}#bar{padding:10px;background:#0B6E4F;color:#fff;font:16px sans-serif}#bar *{font-size:16px;padding:6px}@media print{#bar{display:none}}';document.head.appendChild(st);
var sizes=v.map(function(t){return[t.offsetWidth,t.offsetHeight]});
var bar=document.createElement('div');bar.id='bar';bar.innerHTML='Tickets par page : <select><option value="5,10">50</option><option value="4,8">32</option><option value="5,13">65</option><option value="3,7">21</option></select> <button>Imprimer</button> <span></span>';
var box=document.createElement('div');document.body.innerHTML='';document.body.appendChild(bar);document.body.appendChild(box);
var s=bar.querySelector('select');
function draw(){var a=s.value.split(','),c=+a[0],r=+a[1],n=c*r,pg;box.innerHTML='';
v.forEach(function(t,i){if(i%n==0){pg=document.createElement('div');pg.className='pg';pg.style.gridTemplateColumns='repeat('+c+',1fr)';pg.style.gridTemplateRows='repeat('+r+',1fr)';box.appendChild(pg)}
var d=document.createElement('div');d.className='cel';pg.appendChild(d);d.appendChild(t);
var k=Math.min((194*3.78/c-4)/sizes[i][0],(284*3.78/r-4)/sizes[i][1]);t.style.zoom=k});
bar.querySelector('span').textContent=v.length+' tickets, '+Math.ceil(v.length/n)+' page(s)'}
s.onchange=draw;bar.querySelector('button').onclick=function(){window.print()};draw()},900)});
