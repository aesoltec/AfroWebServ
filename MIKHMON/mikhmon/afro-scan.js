(function(){var f=document.querySelector('input[name=ipmik]');if(!f)return;
function q(n){return document.querySelector('[name='+n+']')}
function set(n,v){var e=q(n);if(e&&v&&!e.value)e.value=v}
function clean(s){return s.replace(/[^A-Za-z0-9-]+/g,'-').replace(/^-|-$/g,'')}
var d=null;try{d=JSON.parse(sessionStorage.getItem('afscan'))}catch(e){}
// Uniquement sur un formulaire vierge : un routeur existant n'est jamais modifié.
if(d&&Date.now()-d.t<300000&&!f.value){f.value=d.ip;set('usermik','admin');if(d.name!==d.ip){set('sessname',clean(d.name));set('hotspotname',d.name)}
 var s=q('save');if(s)s.addEventListener('click',function(){sessionStorage.removeItem('afscan')})}
var b=document.createElement('button');b.type='button';b.textContent='Lire les infos du routeur (identité, SSID, DNS)';
b.style.cssText='width:100%;margin:8px 0;padding:11px;border:0;border-radius:20px;background:#0B6E4F;color:#fff';
var card=f.closest('.card')||f.parentNode;(card.querySelector('.card-body')||card).appendChild(b);
b.onclick=function(){var p=q('passmik'),u=q('usermik');if(!f.value||!u.value){alert('Saisissez l’IP, l’utilisateur et le mot de passe.');return}
 b.disabled=true;var body=new URLSearchParams({ip:f.value,user:u.value,pass:p.value});
 fetch('/scan.php?op=info',{method:'POST',body:body}).then(function(r){return r.json()}).then(function(j){b.disabled=false;if(j.error){alert(j.error);return}
  var name=j.ssid||j.identity;set('sessname',clean(j.identity||name));
  var h=q('hotspotname');if(h&&name)h.value=name;var n=q('dnsname');if(n&&j.dns)n.value=j.dns;
  alert('Identité : '+(j.identity||'-')+'\nSSID : '+(j.ssid||'-')+'\nDNS : '+(j.dns||'-')+'\nVérifiez puis touchez Save.')}).catch(function(){b.disabled=false;alert('Lecture impossible')})}
})();
