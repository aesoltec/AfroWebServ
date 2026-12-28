(function(){var a=document.querySelector('a[href*="router=new-"]');if(!a||document.getElementById('afscan'))return;
var v=location.pathname.split('/')[1],s=new URLSearchParams(location.search).get('session');
function link(id,href,icon,text){var l=document.createElement('a');l.id=id;l.href=href;l.className='menu';l.innerHTML='<i class="fa fa-'+icon+'"></i> '+text;a.parentNode.insertBefore(l,a.nextSibling)}
if(!document.querySelector('a[href*="ppp="]'))link('afppp','/afro.php?v='+encodeURIComponent(v)+(s?'&s='+encodeURIComponent(s):''),'users','PPP / PPPoE');
link('afwiz','/wizard.php','magic','Configurer un MikroTik');
link('afrouters','/routers.php?v='+encodeURIComponent(v),'exchange','Importer / Exporter');
link('afscan','/scanner.php?v='+encodeURIComponent(v),'search','Scan')})();
