<?php session_start(); if(!isset($_SESSION['mikhmon'])){$g=basename($_GET['v']??'');if(!is_file("$g/admin.php"))$g=basename(dirname(glob('*/admin.php')[0]??''));header('Location: /'.rawurlencode($g).'/admin.php?id=login');exit;} ?>
<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Scan des routeurs</title>
<link rel="stylesheet" href="/afro.css">
<a href="javascript:history.back()">← Retour</a><h2>Scan des routeurs</h2>
<div class="row"><button data-op="mndp"><b>📡</b>MNDP</button><button data-op="tcp"><b>🔌</b>API</button><button data-op="neighbors"><b>🌐</b>IP</button><button data-op="romon"><b>🔗</b>RoMON</button></div>
<div class="c"><b>Plages pour API (VPN / ZeroTier)</b><input id="range" placeholder="172.26.98.0/24, 10.147.17.0/24"><b>Routeur relais pour IP et RoMON</b><select id="agent"></select><small>MNDP écoute pendant 60 s sur le réseau local.</small></div>
<button id="stop" hidden>Arrêter</button><h3 id="msg"></h3><div id="list"></div>
<script>
var v=new URLSearchParams(location.search).get('v')||'',$=function(i){return document.getElementById(i)},found={},bc=[],stop=false;
try{var nets=JSON.parse(window.Afro.networks());bc=nets.map(function(n){return n.bc});$('range').value=nets.map(function(n){return n.net}).join(', ')}catch(e){}
function get(q){return fetch('/scan.php?v='+encodeURIComponent(v)+'&'+q).then(function(r){return r.json()}).catch(function(){return{error:'Échec de la recherche'}})}
get('op=agents').then(function(j){(j.agents||[]).forEach(function(a){$('agent').add(new Option(a,a))})});
function el(t,s,p){var e=document.createElement(t);e.textContent=s;p.appendChild(e);return e}
function add(x){var k=x.mac||x.ip;Object.keys(found).forEach(function(o){if(x.ip&&found[o].ip===x.ip&&(!x.mac||!found[o].mac)){if(x.mac)delete found[o];else k=null}});if(k)found[k]=x}
function draw(){var l=$('list');l.textContent='';var a=Object.values(found);$('msg').textContent=a.length+' routeur(s)';
a.forEach(function(x){var d=el('div','',l);d.className='r';el('b',x.name,d);el('div',[x.via,x.ip,x.mac,x.info].filter(Boolean).join(' · '),d);
if(!/^[0-9.]+$/.test(x.ip)){el('small','Sans adresse IPv4 : connexion directe impossible',d);return}
var b=el('a','Ajouter ce routeur',d);b.className='b';b.href='/'+encodeURIComponent(v)+'/admin.php?id=settings&router=new-'+Math.floor(1000+Math.random()*9000);
b.onclick=function(){sessionStorage.setItem('afscan',JSON.stringify({ip:x.ip,name:x.name,t:Date.now()}))}})}
async function run(op){var all=document.querySelectorAll('[data-op]');all.forEach(function(b){b.disabled=true});stop=false;$('stop').hidden=false;
var qs=op=='tcp'?$('range').value.split(',').filter(function(s){return s.trim()}):op=='mndp'?Array(12).fill(''):[''];
for(var i=0;i<qs.length&&!stop;i++){$('msg').textContent='Recherche '+(i+1)+'/'+qs.length+'… '+Object.keys(found).length+' trouvé(s)';
var j=await get('op='+op+'&bc='+bc.join(',')+'&range='+encodeURIComponent(qs[i].trim())+'&s='+encodeURIComponent($('agent').value));
if(j.error){alert(j.error);break}j.list.forEach(add);draw()}
draw();all.forEach(function(b){b.disabled=false});$('stop').hidden=true}
document.querySelectorAll('[data-op]').forEach(function(b){b.onclick=function(){run(b.dataset.op)}});$('stop').onclick=function(){stop=true};
</script>
