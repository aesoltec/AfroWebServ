<?php
// AfroBox : gestionnaire RouterOS par l'API (interface AfroWebServ).
session_start();$_SESSION['box']=true;
$_SESSION['t']=$_SESSION['t']??bin2hex(random_bytes(16));
$lib=glob('*/lib/routeros_api.class.php');require $lib[0];
function h($x){return htmlspecialchars(mb_scrub((string)$x),ENT_QUOTES);}
$ok=hash_equals($_SESSION['t'],(string)($_POST['k']??''));$a=$ok?($_POST['a']??''):'';
if($a==='logout')unset($_SESSION['r']);
if($a==='login')$_SESSION['r']=[trim($_POST['ip']),trim($_POST['user']),$_POST['pass']];
$MENU=['Système'=>['Identité'=>'/system/identity','Ressources'=>'/system/resource','Horloge'=>'/system/clock','Mode'=>'/system/device-mode','Planificateur'=>'/system/scheduler','Scripts'=>'/system/script','Utilisateurs'=>'/user','Paquets'=>'/system/package','Journal'=>'/log','Fichiers'=>'/file'],
'Réseau'=>['Interfaces'=>'/interface','Ethernet'=>'/interface/ethernet','Ponts'=>'/interface/bridge','Ports de pont'=>'/interface/bridge/port','VLAN'=>'/interface/vlan','Wi-Fi'=>'/interface/wifi','Wireless'=>'/interface/wireless','Voisins'=>'/ip/neighbor'],
'IP'=>['Adresses'=>'/ip/address','Routes'=>'/ip/route','ARP'=>'/ip/arp','DNS'=>'/ip/dns','Client DHCP'=>'/ip/dhcp-client','Serveur DHCP'=>'/ip/dhcp-server','Baux DHCP'=>'/ip/dhcp-server/lease','Pools'=>'/ip/pool','Filtre'=>'/ip/firewall/filter','NAT'=>'/ip/firewall/nat','Mangle'=>'/ip/firewall/mangle','Services'=>'/ip/service'],
'Hotspot'=>['Serveurs'=>'/ip/hotspot','Profils serveur'=>'/ip/hotspot/profile','Utilisateurs'=>'/ip/hotspot/user','Profils'=>'/ip/hotspot/user/profile','Actifs'=>'/ip/hotspot/active','Hôtes'=>'/ip/hotspot/host','Liaisons IP'=>'/ip/hotspot/ip-binding','Cookies'=>'/ip/hotspot/cookie','Walled garden'=>'/ip/hotspot/walled-garden'],
'PPP, VPN, débit'=>['Secrets'=>'/ppp/secret','Profils PPP'=>'/ppp/profile','Actifs PPP'=>'/ppp/active','Serveur PPPoE'=>'/interface/pppoe-server/server','L2TP client'=>'/interface/l2tp-client','ZeroTier'=>'/zerotier/interface','Files (queues)'=>'/queue/simple','RADIUS'=>'/radius']];
$paths=array_merge(...array_values($MENU));
$p=(string)($_GET['p']??'');if(!in_array($p,$paths))$p='';
?>
<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>AfroBox</title><link rel="stylesheet" href="/afro.css"><style>.m{display:grid;grid-template-columns:repeat(3,1fr);gap:8px}.m a{background:#fff;border:1px solid #dfe9e4;border-radius:14px;padding:12px 4px;text-align:center;text-decoration:none;font-size:13px}pre{white-space:pre-wrap;font:12px monospace;margin:4px 0}form.i{display:inline}form.i button{display:inline-block;width:auto;padding:8px 11px;font-size:13px;margin:4px 3px 0 0}.del{background:#c0392b!important}textarea{width:100%;border-radius:12px;border:1px solid #cfded6;padding:10px;font:13px monospace}.tb{overflow-x:auto;background:#fff;border:1px solid #dfe9e4;border-radius:12px}table{border-collapse:collapse;font-size:13px;min-width:100%}th{background:#0B6E4F;color:#fff;text-align:left}th,td{padding:9px 8px;white-space:nowrap;border-bottom:1px solid #eef5f2;max-width:220px;overflow:hidden;text-overflow:ellipsis}tr:nth-child(odd) td{background:#f7faf9}.off td{color:#999}</style>
<?php
$K='<input type="hidden" name="k" value="'.$_SESSION['t'].'">';
function btn($a,$label,$extra=[],$class='',$ask=false){global $K;$s='<form method="post" class="i"'.($ask?' onsubmit="return confirm(\'Confirmer ?\')"':'').'>'.$K.'<input type="hidden" name="a" value="'.$a.'">';foreach($extra as $n=>$v)$s.='<input type="hidden" name="'.$n.'" value="'.h($v).'">';return $s.'<button class="'.$class.'">'.$label.'</button></form>';}
$api=null;$err=[];
if(isset($_SESSION['r'])){$api=new RouterosAPI();$api->attempts=1;$api->timeout=10;
 if(!$api->connect(...$_SESSION['r'])){$err[]='Connexion impossible : adresse, identifiants ou service API.';unset($_SESSION['r']);$api=null;}}
if(!$api){ ?>
<h2>AfroBox</h2><?php foreach($err as $e)echo '<div class="r">'.h($e).'</div>';?>
<form method="post" class="c"><?=$K?><input type="hidden" name="a" value="login"><input name="ip" placeholder="Adresse IP du routeur" required><input name="user" placeholder="Utilisateur" value="admin" required><input name="pass" type="password" placeholder="Mot de passe"><button>Se connecter</button><small>Le mot de passe n'est gardé que pendant la session.</small></form>
<button onclick="find()">Chercher les routeurs (MNDP)</button><div id="f"></div>
<script>
function find(){var f=document.getElementById('f'),bc=[];try{JSON.parse(window.Afro.networks()).forEach(function(n){bc.push(n.bc)})}catch(e){}f.textContent='Recherche…';
fetch('/scan.php?op=mndp&bc='+bc.join(',')).then(function(r){return r.json()}).then(function(j){f.textContent=j.error||(j.list.length?'':'Aucun routeur trouvé');(j.list||[]).forEach(function(x){var b=document.createElement('button');b.type='button';b.textContent=x.name+' · '+x.ip;b.onclick=function(){document.querySelector('[name=ip]').value=x.ip};f.appendChild(b)})})}
</script>
<?php exit;}
function run($c,$x=[]){global $api,$err;$r=$api->comm($c,$x);if(isset($r['!trap'])){$err[]=$r['!trap'][0]['message']??'Refusé';return [];}return is_array($r)?$r:[];}
$out=null;$msg='';
// « clé=valeur clé2="v w" » vers un tableau
function args($s){preg_match_all('/([.\w-]+)=("(?:[^"\\\\]|\\\\.)*"|\S*)/',$s,$m,PREG_SET_ORDER);$x=[];foreach($m as $v)$x[$v[1]]=($v[2][0]??'')==='"'?stripslashes(substr($v[2],1,-1)):$v[2];return $x;}
$id=(string)($_POST['id']??'');
if($p&&in_array($a,['enable','disable','remove'])){run("$p/$a",['.id'=>$id]);if(!$err)$msg='Fait.';}
if($p&&$a==='set'){$d=[];foreach((array)($_POST['v']??[]) as $n=>$v)if($v!==($_POST['o'][$n]??null))$d[$n]=$v;if($d){if($id!=='')$d['.id']=$id;run("$p/set",$d);if(!$err)$msg='Modifié.';}}
if($p&&$a==='add'){run("$p/add",args($_POST['args']??''));if(!$err)$msg='Ajouté.';}
if($a==='cmd'){$line=trim($_POST['line']??'');$pos=preg_match('/\s[.\w-]+=/',$line,$m,PREG_OFFSET_CAPTURE)?$m[0][1]:strlen($line);
 $c=preg_replace('#[ /]+#','/',trim(substr($line,0,$pos)));if($c===''||$c[0]!=='/')$err[]='Commencez par / , ex. /ip address print';else $out=run($c,args(substr($line,$pos)));}
if($a==='ping'&&($ip=trim($_POST['ip']??''))!=='')$out=run('/ping',['address'=>$ip,'count'=>'4']);
if($a==='backup'){run('/system/backup/save',['name'=>'afrobox-'.date('Ymd-Hi')]);if(!$err)$msg='Sauvegarde créée dans Fichiers.';}
if($a==='reboot'){$api->write('/system/reboot');unset($_SESSION['r']);$msg='Redémarrage demandé.';}
$res=$p===''?(run('/system/resource/print')[0]??[]):[];$name=run('/system/identity/print')[0]['name']??'?';
echo '<a href="afrobox.php">⌂ Menu</a> · '.btn('logout','Déconnexion').'<h2>'.h($name).'</h2>';
if($msg)echo '<div class="r">'.h($msg).'</div>';foreach($err as $e)echo '<div class="r">⚠ '.h($e).'</div>';
if($out!==null){echo '<div class="c"><pre>';foreach($out as $r)echo h(implode('  ',array_map(fn($k,$v)=>"$k=$v",array_keys($r),$r)))."\n";if(!$out)echo 'Aucune ligne.';echo '</pre></div>';}
if($p===''){echo '<div class="c"><small>'.h(($res['board-name']??'').' · RouterOS '.($res['version']??'').' · CPU '.($res['cpu-load']??'?').' % · mémoire libre '.round(($res['free-memory']??0)/1048576).' Mio · actif depuis '.($res['uptime']??'')).'</small></div>';
 foreach($MENU as $g=>$l){echo '<h3>'.h($g).'</h3><div class="m">';foreach($l as $n=>$path)echo '<a href="?p='.h(urlencode($path)).'">'.h($n).'</a>';echo '</div>';}
 echo '<h3>Outils</h3><form method="post" class="c">'.$K.'<input type="hidden" name="a" value="cmd"><input name="line" placeholder="/ip address print" autocapitalize="none"><button>Exécuter la commande</button></form><form method="post" class="c">'.$K.'<input type="hidden" name="a" value="ping"><input name="ip" placeholder="Adresse à tester, ex. 8.8.8.8"><button>Ping</button></form>'.btn('backup','Sauvegarder le routeur',[],'',true).btn('reboot','Redémarrer le routeur',[],'del',true);
}else{
 $rows=run("$p/print");if($p==='/log')$rows=array_reverse(array_slice($rows,-300));
 $hide=['password','secret','passphrase'];
 $COLS=['/ip/hotspot/user'=>['name','profile','uptime','limit-uptime','bytes-out','comment'],'/ip/hotspot'=>['name','interface','address-pool','profile'],'/ip/hotspot/active'=>['user','address','uptime','session-time-left','mac-address'],'/ip/hotspot/host'=>['mac-address','address','to-address','uptime'],
  '/ppp/secret'=>['name','service','profile','remote-address','last-logged-out'],'/ppp/active'=>['name','address','uptime','caller-id'],'/interface'=>['name','type','mtu','rx-byte','tx-byte'],'/ip/address'=>['address','network','interface'],'/ip/route'=>['dst-address','gateway','distance'],
  '/ip/firewall/filter'=>['chain','action','in-interface','out-interface','bytes','comment'],'/ip/firewall/nat'=>['chain','action','out-interface','bytes','comment'],'/ip/firewall/mangle'=>['chain','action','out-interface','new-ttl','comment'],'/ip/dhcp-server/lease'=>['address','mac-address','host-name','status'],'/log'=>['time','topics','message']];
 $LABEL=['name'=>'Nom','profile'=>'Profil','uptime'=>'Durée','limit-uptime'=>'Limite','bytes-out'=>'Téléchargé','comment'=>'Commentaire','interface'=>'Interface','address'=>'Adresse','mac-address'=>'MAC','user'=>'Utilisateur','time'=>'Heure','message'=>'Message','chain'=>'Chaîne','action'=>'Action','type'=>'Type','rx-byte'=>'Reçu','tx-byte'=>'Envoyé','bytes'=>'Octets','gateway'=>'Passerelle','dst-address'=>'Destination','status'=>'État','host-name'=>'Appareil','service'=>'Service','session-time-left'=>'Restant'];
 $fmt=function($k,$v){if(preg_match('/^(bytes|bytes-in|bytes-out|rx-byte|tx-byte)$/',$k)&&ctype_digit((string)$v)){$u=['o','Kio','Mio','Gio','Tio'];$n=(float)$v;$i=0;while($n>=1024&&$i<4){$n/=1024;$i++;}return round($n,1).' '.$u[$i];}return $v;};
 $url=fn($x=[])=>'?'.http_build_query(['p'=>$p]+$x);
 $q=(string)($_GET['q']??'');$e=(string)($_GET['e']??'');
 echo '<h3>'.h(array_search($p,$paths)).' ('.count($rows).')</h3>';
 if($e!==''){
  $r=null;foreach($rows as $x)if(($x['.id']??'0')===$e)$r=$x;
  echo '<a href="'.h($url()).'">← Liste</a>';
  if($r===null)echo '<p>Élément introuvable.</p>';else{
   $rid=$r['.id']??'';$off=($r['disabled']??'')==='true';
   $lists=['profile'=>['/ip/hotspot/user'=>'/ip/hotspot/user/profile','/ppp/secret'=>'/ppp/profile','/ip/hotspot'=>'/ip/hotspot/profile'],'interface'=>['/ip/hotspot'=>'/interface','/ip/address'=>'/interface','/ip/dhcp-server'=>'/interface','/interface/bridge/port'=>'/interface']];
   echo '<form method="post" class="c" action="'.h($url()).'">'.$K.'<input type="hidden" name="a" value="set"><input type="hidden" name="id" value="'.h($rid).'">';
   foreach($r as $k=>$v){if($k[0]==='.')continue;echo '<small>'.h($k).'</small>';
    if(in_array($k,['dynamic','running','invalid','default','uptime','bytes','packets','bytes-in','bytes-out','packets-in','packets-out','rx-byte','tx-byte','proxy-status','ip-of-dns-name','HTTPS'])){echo '<div>'.h($fmt($k,$v)).'</div>';continue;}
    echo '<input type="hidden" name="o['.h($k).']" value="'.h($v).'">';
    if(isset($lists[$k][$p])){$opts=array_column(run($lists[$k][$p].'/print'),'name');if(!in_array($v,$opts))$opts[]=$v;echo '<select name="v['.h($k).']">';foreach($opts as $o)echo '<option'.($o===$v?' selected':'').'>'.h($o).'</option>';echo '</select>';}
    else echo '<input name="v['.h($k).']" type="'.(in_array($k,$hide)?'password':'text').'" value="'.h($v).'" autocapitalize="none">';}
   echo '<button>Appliquer</button></form>';
   if($rid!==''){if(isset($r['disabled']))echo btn($off?'enable':'disable',$off?'Activer':'Désactiver',['id'=>$rid],'',true);echo btn('remove','Supprimer',['id'=>$rid],'del',true);}
  }
 }else{
  if($q!=='')$rows=array_values(array_filter($rows,fn($r)=>stripos(implode(' ',array_diff_key($r,array_flip($hide))),$q)!==false));
  $total=count($rows);$size=100;$pages=max(1,(int)ceil($total/$size));$pg=max(1,min($pages,(int)($_GET['n']??1)));$view=array_slice($rows,($pg-1)*$size,$size);
  echo '<form><input type="hidden" name="p" value="'.h($p).'"><input name="q" placeholder="Rechercher" value="'.h($q).'"></form>';
  $cols=$COLS[$p]??[];if(!$cols&&$view)$cols=array_slice(array_values(array_filter(array_keys($view[0]),fn($k)=>$k[0]!=='.'&&!in_array($k,$hide))),0,6);
  echo '<div class="tb"><table><tr><th></th>';foreach($cols as $c)echo '<th>'.h($LABEL[$c]??$c).'</th>';echo '</tr>';
  foreach($view as $r){$link=$url(['e'=>$r['.id']??'0']);$flag=($r['disabled']??'')==='true'?'X':(($r['dynamic']??'')==='true'?'D':(($r['running']??'')==='true'?'R':''));
   echo '<tr'.($p==='/log'?'':' onclick="location.href=this.dataset.u" data-u="'.h($link).'"').($flag==='X'?' class="off"':'').'><td><b>'.$flag.'</b></td>';
   foreach($cols as $c)echo '<td>'.h($fmt($c,$r[$c]??'')).'</td>';echo '</tr>';}
  echo '</table></div><small>Touchez une ligne pour l’ouvrir. X désactivé · D dynamique · R actif. Glissez le tableau pour voir les autres colonnes.</small>';
  if($pages>1){echo '<p>';if($pg>1)echo '<a href="'.h($url(['q'=>$q,'n'=>$pg-1])).'">← Précédent</a> · ';echo "Page $pg / $pages";if($pg<$pages)echo ' · <a href="'.h($url(['q'=>$q,'n'=>$pg+1])).'">Suivant →</a>';echo '</p>';}
  if($p!=='/log')echo '<form method="post" class="c">'.$K.'<input type="hidden" name="a" value="add"><b>Ajouter</b><textarea name="args" rows="3" placeholder="name=exemple comment=&quot;texte avec espaces&quot;"></textarea><button>Ajouter</button></form>';
 }
}
