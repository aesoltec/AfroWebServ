<?php
session_start();
$v=basename($_GET['v']??'');$s=(string)($_GET['s']??'');$t=(string)($_GET['t']??'abonnes');
if(!isset($_SESSION['mikhmon'])){$g=is_file("$v/admin.php")?$v:basename(dirname(glob('*/admin.php')[0]??''));header('Location: /'.rawurlencode($g).'/admin.php?id=login');exit;}
if(!is_file("$v/include/config.php"))exit('Dossier inconnu');
require "$v/include/config.php";require "$v/lib/routeros_api.class.php";
$_SESSION['t']=$_SESSION['t']??bin2hex(random_bytes(16));
function h($x){return htmlspecialchars(mb_scrub((string)$x),ENT_QUOTES);}
function u($t,$x=[]){global $v,$s;return 'afro.php?'.http_build_query(['v'=>$v,'s'=>$s,'t'=>$t]+$x);}
function meta($c){preg_match('/exp:(\d{4}-\d\d-\d\d)/',$c,$e);preg_match('/tel:(\d{8,15})/',$c,$p);return[$e[1]??'',$p[1]??'',trim(preg_replace('/(exp|tel|auto):\S+/','',$c)),str_contains_auto($c)];}
function str_contains_auto($c){return strpos($c,'auto:1')!==false;}
function comment($e,$p,$n,$au=false){return trim(($e?"exp:$e ":'').($au&&$e?'auto:1 ':'').($p?"tel:$p ":'').$n);}
function head(){echo '<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>PPP</title><link rel="stylesheet" href="/afro.css"><style>.tabs{display:flex;overflow-x:auto;gap:6px}.tabs a{background:#fff;border:1px solid #dfe9e4;border-radius:20px;padding:9px 13px;text-decoration:none;white-space:nowrap}.tabs a.on{background:#0B6E4F;color:#fff}.g{display:grid;grid-template-columns:repeat(3,1fr);gap:8px}.g div{background:#fff;border-radius:14px;padding:10px;text-align:center}.g b{font-size:22px;display:block}form.i{display:inline}form.i button{display:inline-block;width:auto;padding:8px 11px;font-size:13px;margin:4px 3px 0 0}.del{background:#c0392b!important}@media print{.tabs,.no{display:none}}</style>';}
head();
if(!isset($data[$s])||$s==='mikhmon'){echo '<h2>Choisissez un routeur</h2>';foreach($data as $k=>$d)if($k!=='mikhmon')echo '<a class="b" href="'.h('afro.php?'.http_build_query(['v'=>$v,'s'=>$k])).'">'.h($k).'</a>';exit;}
$back='/'.rawurlencode($v).'/?session='.rawurlencode($s);
$f=fn($i)=>explode(['','!','@|@','#|#'][$i],$data[$s][$i])[1]??'';
$api=new RouterosAPI();$api->attempts=1;$api->timeout=10;
if(!$api->connect($f(1),$f(2),decrypt($f(3))))exit('<div class="c">Connexion impossible à '.h($f(1)).'. Vérifiez le VPN et le service API.</div><a href="'.h($back).'">Retour</a>');
$errors=[];
function run($c,$a=[]){global $api,$errors;$r=$api->comm($c,$a);if(isset($r['!trap'])){$errors[]=$r['!trap'][0]['message']??'Refusé par le routeur';return false;}return $r;}
function rows($c,$a=[]){$r=run($c,$a);return is_array($r)?$r:[];}
// Tâche du routeur : suspend chaque heure les abonnés « auto:1 » dont la date est dépassée (RouterOS 6 et 7).
const TASK='afro-ppp-expire';
const SCRIPT=<<<'ROS'
:local d [/system clock get date];
:local today "";
:if ([:pick $d 4 5] = "-") do={
 :set today ([:pick $d 0 4] . [:pick $d 5 7] . [:pick $d 8 10])
} else={
 :local months {"jan"="01";"feb"="02";"mar"="03";"apr"="04";"may"="05";"jun"="06";"jul"="07";"aug"="08";"sep"="09";"oct"="10";"nov"="11";"dec"="12"};
 :set today ([:pick $d 7 11] . ($months->[:pick $d 0 3]) . [:pick $d 4 6])
}
:foreach i in=[/ppp secret find where comment~"auto:1" disabled=no] do={
 :local c [/ppp secret get $i comment];
 :local p [:find $c "exp:"];
 :if ([:typeof $p] = "num") do={
  :local e ([:pick $c ($p+4) ($p+8)] . [:pick $c ($p+9) ($p+11)] . [:pick $c ($p+12) ($p+14)]);
  :if ([:tonum $e] < [:tonum $today]) do={
   :local n [/ppp secret get $i name];
   /ppp secret disable $i;
   /ppp active remove [find where name=$n];
   :log warning ("PPP expire: " . $n);
  }
 }
}
ROS;
function task(){return rows('/system/scheduler/print',['?name'=>TASK])[0]??null;}
function install(){$x=task();$d=['name'=>TASK,'interval'=>'1h','on-event'=>SCRIPT,'policy'=>'read,write,policy,test','disabled'=>'no','comment'=>'AfroWebServ : expiration PPP'];
 return run($x?'/system/scheduler/set':'/system/scheduler/add',$x?$d+['.id'=>$x['.id']]:$d+['start-time'=>'startup'])!==false;}
$msg='';$lot=[];
if($_SERVER['REQUEST_METHOD']==='POST'&&hash_equals($_SESSION['t'],(string)($_POST['k']??''))){
 $P=array_map(fn($x)=>trim((string)$x),$_POST);$a=$P['a']??'';$id=$P['id']??'';
 $date=preg_match('/^\d{4}-\d\d-\d\d$/',$P['exp']??'')?$P['exp']:'';$tel=preg_replace('/\D/','',$P['tel']??'');
 $kick=function($n){foreach(rows('/ppp/active/print',['?name'=>$n]) as $x)run('/ppp/active/remove',['.id'=>$x['.id']]);};
 $auto=!empty($P['auto']);
 if($auto&&in_array($a,['save','bulk'])){if($date==='')$errors[]='Choisissez une date pour l’expiration automatique.';elseif(!install())$errors[]='Tâche non installée : le compte API doit avoir les droits write et policy.';}
 $one=$id?(rows('/ppp/secret/print',['?.id'=>$id])[0]??null):null;
 if($a==='save'){
  if($errors){}elseif(($P['name']??'')===''||($id===''&&($P['password']??'')===''))$errors[]='Nom et mot de passe obligatoires.';
  else{$d=['name'=>$P['name'],'profile'=>$P['profile'],'service'=>$P['service'],'comment'=>comment($date,$tel,$P['note']??'',$auto)];
   if($P['password']!=='')$d['password']=$P['password'];
   if($P['remote']!==''){if(filter_var($P['remote'],FILTER_VALIDATE_IP))$d['remote-address']=$P['remote'];else $errors[]='Adresse IP distante invalide.';}
   if(!$errors&&run($id?'/ppp/secret/set':'/ppp/secret/add',$id?$d+['.id'=>$id]:$d)!==false)$msg='Abonné enregistré.';}
 }elseif($a==='off'&&$one){if(run('/ppp/secret/set',['.id'=>$id,'disabled'=>'yes'])!==false){$kick($one['name']);$msg='Abonné suspendu et déconnecté.';}}
 elseif($a==='on'&&$one){if(run('/ppp/secret/set',['.id'=>$id,'disabled'=>'no'])!==false)$msg='Abonné réactivé.';}
 elseif($a==='renew'&&$one){[$e,$p,$n,$au]=meta($one['comment']??'');$new=date('Y-m-d',strtotime('+30 days',max(time(),$e?strtotime($e):0)));
  if(run('/ppp/secret/set',['.id'=>$id,'comment'=>comment($new,$p,$n,$au),'disabled'=>'no'])!==false)$msg="Renouvelé jusqu'au $new.";}
 elseif($a==='del'&&$one){if(run('/ppp/secret/remove',['.id'=>$id])!==false){$kick($one['name']);$msg='Abonné supprimé.';}}
 elseif($a==='kick'){if(run('/ppp/active/remove',['.id'=>$id])!==false)$msg='Session fermée.';}
 elseif($a==='suspend'){$n=0;foreach(rows('/ppp/secret/print') as $x){[$e]=meta($x['comment']??'');if($e&&$e<date('Y-m-d')&&($x['disabled']??'')!=='true'&&run('/ppp/secret/set',['.id'=>$x['.id'],'disabled'=>'yes'])!==false){$kick($x['name']);$n++;}}$msg="$n abonné(s) expiré(s) suspendu(s).";}
 elseif($a==='taskoff'){$x=task();if($x&&run('/system/scheduler/remove',['.id'=>$x['.id']])!==false)$msg='Expiration automatique retirée du routeur.';}
 elseif($a==='bulk'&&!$errors){$n=max(1,min(100,(int)$P['count']));$pre=preg_replace('/[^A-Za-z0-9_-]/','',$P['prefix'])?:'abo';
  $taken=array_flip(array_column(rows('/ppp/secret/print'),'name'));
  for($i=0;$i<$n;$i++){do{$name=$pre.random_int(10000,99999);}while(isset($taken[$name]));$taken[$name]=true;$pw=(string)random_int(100000,999999);
   if(run('/ppp/secret/add',['name'=>$name,'password'=>$pw,'profile'=>$P['profile'],'service'=>'pppoe','comment'=>comment($date,'','lot '.date('Y-m-d'),$auto)])!==false)$lot[]=[$name,$pw];}
  $msg=count($lot).' compte(s) créé(s). Imprimez maintenant : les mots de passe ne seront plus affichés.';}
 elseif($a==='profile'){$rate=$P['rate'];
  if($rate!==''&&!preg_match('#^[0-9]+[kMG]?/[0-9]+[kMG]?( [0-9kMGs/ ]+)?$#',$rate))$errors[]='Débit attendu : envoi/réception, ex. 2M/10M';
  else{$d=array_filter(['name'=>$P['name'],'local-address'=>$P['local'],'remote-address'=>$P['remote'],'dns-server'=>$P['dns'],'rate-limit'=>$rate,'only-one'=>$P['only']],'strlen');
   $old=$id?(rows('/ppp/profile/print',['?.id'=>$id])[0]??[]):[];
   if(run($id?'/ppp/profile/set':'/ppp/profile/add',$id?$d+['.id'=>$id]:$d)!==false){$msg='Profil enregistré.';
    foreach(['local'=>'local-address','remote'=>'remote-address','dns'=>'dns-server','rate'=>'rate-limit'] as $f=>$prop)if($id&&($P[$f]??'')===''&&($old[$prop]??'')!=='')run('/ppp/profile/unset',['.id'=>$id,'value-name'=>$prop]);}}}
 elseif($a==='pdel'){if(run('/ppp/profile/remove',['.id'=>$id])!==false)$msg='Profil supprimé.';}
 elseif($a==='srv'){if(run('/interface/pppoe-server/server/set',['.id'=>$id,'disabled'=>$P['dis']==='yes'?'yes':'no'])!==false)$msg='Serveur mis à jour.';}
 elseif($a==='srvadd'){if(run('/interface/pppoe-server/server/add',['service-name'=>$P['name'],'interface'=>$P['iface'],'default-profile'=>$P['profile'],'one-session-per-host'=>'yes','disabled'=>'no'])!==false)$msg='Serveur PPPoE créé.';}
}
function form($a,$id,$label,$class='',$ask=true,$extra=''){return '<form method="post" class="i"'.($ask?' onsubmit="return confirm(\'Confirmer ?\')"':'').'><input type="hidden" name="k" value="'.$_SESSION['t'].'"><input type="hidden" name="a" value="'.$a.'"><input type="hidden" name="id" value="'.h($id).'">'.$extra.'<button class="'.$class.'">'.$label.'</button></form>';}
function open($a,$id=''){echo '<form method="post" class="c"><input type="hidden" name="k" value="'.$_SESSION['t'].'"><input type="hidden" name="a" value="'.$a.'"><input type="hidden" name="id" value="'.h($id).'">';}
function sel($n,$opts,$cur=''){echo '<select name="'.$n.'">';if($cur!==''&&!in_array($cur,$opts))$opts[]=$cur;foreach($opts as $o)echo '<option'.($o===$cur?' selected':'').'>'.h($o).'</option>';echo '</select>';}
function in($n,$label,$val='',$type='text'){echo '<small>'.$label.'</small><input type="'.$type.'" name="'.$n.'" value="'.h($val).'">';}

$secrets=rows('/ppp/secret/print');$active=rows('/ppp/active/print');$profiles=rows('/ppp/profile/print');
$names=array_column($profiles,'name');$online=array_column($active,null,'name');
$today=date('Y-m-d');$soon=date('Y-m-d',strtotime('+7 days'));$off=$exp=$near=0;
foreach($secrets as $x){[$e]=meta($x['comment']??'');if(($x['disabled']??'')==='true')$off++;if($e&&$e<$today)$exp++;elseif($e&&$e<=$soon)$near++;}
echo '<a href="'.h($back).'">← Retour</a><h2>PPP / PPPoE · '.h($s).'</h2><div class="g">';
foreach(['Abonnés'=>count($secrets),'Connectés'=>count($active),'Suspendus'=>$off,'Expirés'=>$exp,'Expirent ≤ 7 j'=>$near,'Profils'=>count($profiles)] as $k=>$n)echo "<div><b>$n</b>$k</div>";
echo '</div><p class="tabs">';foreach(['abonnes'=>'Abonnés','edit'=>'+ Nouveau','actifs'=>'Connectés','profils'=>'Profils','lot'=>'En lot','serveurs'=>'Serveurs'] as $k=>$l)echo '<a class="'.($t===$k?'on':'').'" href="'.h(u($k)).'">'.$l.'</a>';echo '</p>';
if($msg)echo '<div class="r">'.h($msg).'</div>';foreach($errors as $e)echo '<div class="r">⚠ '.h($e).'</div>';
if($t==='edit'){$x=[];foreach($secrets as $y)if($y['.id']===($_GET['id']??''))$x=$y;[$e,$p,$n,$au]=meta($x['comment']??'');
 open('save',$x['.id']??'');in('name','Nom',$x['name']??'');in('password',$x?'Mot de passe (vide = inchangé)':'Mot de passe');
 echo '<small>Profil</small>';sel('profile',$names,$x['profile']??'default');echo '<small>Service</small>';sel('service',['pppoe','any','pptp','l2tp','sstp','ovpn'],$x['service']??'pppoe');
 in('remote','IP fixe (facultatif)',$x['remote-address']??'');in('exp','Expire le',$e,'date');echo '<label><input type="checkbox" name="auto" value="1"'.($au?' checked':'').'> Expiration automatique par le routeur</label>';in('tel','WhatsApp avec indicatif, ex. 22670000000',$p,'tel');in('note','Note',$n);echo '<button>Enregistrer</button></form>';
}elseif($t==='actifs'){foreach($active as $x)echo '<div class="r"><b>'.h($x['name']??'').'</b> 🟢<small>'.h(($x['address']??'').' · '.($x['caller-id']??'').' · '.($x['uptime']??'')).'</small>'.form('kick',$x['.id'],'Déconnecter','del').'</div>';if(!$active)echo '<p>Aucune session.</p>';
}elseif($t==='profils'){$x=[];foreach($profiles as $y)if($y['.id']===($_GET['id']??''))$x=$y;
 foreach($profiles as $y)echo '<div class="r"><b>'.h($y['name']).'</b><small>Débit : '.h($y['rate-limit']??'illimité').' · IP : '.h($y['remote-address']??'-').'</small><a href="'.h(u('profils',['id'=>$y['.id']])).'">Modifier</a> '.(($y['default']??'')==='true'?'':form('pdel',$y['.id'],'Supprimer','del')).'</div>';
 open('profile',$x['.id']??'');echo '<b>'.($x?'Modifier le profil':'Nouveau profil').'</b>';in('name','Nom',$x['name']??'');in('rate','Débit envoi/réception client, ex. 2M/10M',$x['rate-limit']??'');in('local','Adresse locale (IP ou pool)',$x['local-address']??'');in('remote','Adresses clients (pool)',$x['remote-address']??'');in('dns','DNS',$x['dns-server']??'');echo '<small>Une seule session par compte</small>';sel('only',['default','yes','no'],$x['only-one']??'default');echo '<button>Enregistrer</button></form>';
}elseif($t==='lot'){open('bulk');in('prefix','Préfixe','abo');in('count','Nombre (1 à 100)','10','number');echo '<small>Profil</small>';sel('profile',$names,'default');in('exp','Expire le (facultatif)','','date');echo '<label><input type="checkbox" name="auto" value="1"'.(false?' checked':'').'> Expiration automatique par le routeur</label>';echo '<button>Créer les comptes</button></form>';
 if($lot){echo '<div class="g">';foreach($lot as $c)echo '<div>'.h($c[0]).'<b>'.h($c[1]).'</b></div>';echo '</div><button class="no" onclick="print()">Imprimer</button>';}
}elseif($t==='serveurs'){$k=task();echo '<div class="r"><b>Expiration automatique</b><small>'.($k?'Active : vérification chaque heure.':'Non installée sur ce routeur.').'</small>'.($k?form('taskoff','','Retirer du routeur','del'):'').'</div>';foreach(rows('/interface/pppoe-server/server/print') as $x){$d=($x['disabled']??'')==='true';echo '<div class="r"><b>'.h($x['service-name']??'').'</b> '.($d?'🔴':'🟢').'<small>'.h(($x['interface']??'').' · '.($x['default-profile']??'')).'</small>'.form('srv',$x['.id'],$d?'Activer':'Désactiver','',true,'<input type="hidden" name="dis" value="'.($d?'no':'yes').'">').'</div>';}
 open('srvadd');echo '<b>Nouveau serveur PPPoE</b>';in('name','Nom du service','pppoe');echo '<small>Interface</small>';sel('iface',array_column(rows('/interface/print'),'name'));echo '<small>Profil par défaut</small>';sel('profile',$names,'default');echo '<button>Créer</button></form>';
}else{
 $q=(string)($_GET['q']??'');$only=(string)($_GET['f']??'');
 echo '<form class="c"><input type="hidden" name="v" value="'.h($v).'"><input type="hidden" name="s" value="'.h($s).'"><input name="q" placeholder="Rechercher nom, note, téléphone" value="'.h($q).'"><select name="f" onchange="this.form.submit()">';foreach([''=>'Tous','on'=>'Connectés','off'=>'Suspendus','exp'=>'Expirés','near'=>'Expirent bientôt'] as $k=>$l)echo '<option value="'.$k.'"'.($only===$k?' selected':'').'>'.$l.'</option>';echo '</select><button>Filtrer</button></form>';
 if($exp)echo form('suspend','',"Suspendre les expirés ($exp)",'del');
 $shown=0;foreach($secrets as $x){[$e,$p,$n,$au]=meta($x['comment']??'');$d=($x['disabled']??'')==='true';$on=isset($online[$x['name']]);
  if($q!==''&&stripos($x['name'].' '.($x['comment']??''),$q)===false)continue;
  if(($only==='on'&&!$on)||($only==='off'&&!$d)||($only==='exp'&&!($e&&$e<$today))||($only==='near'&&!($e&&$e>=$today&&$e<=$soon)))continue;
  if(++$shown>200){echo '<p>200 premiers affichés : précisez la recherche.</p>';break;}
  echo '<div class="r"><b>'.h($x['name']).'</b> '.($d?'⛔':($on?'🟢':'⚪')).'<small>'.h(($x['profile']??'').($e?" · expire le $e".($au?' (auto)':''):'').($n?" · $n":'')).(!$on&&!empty($x['last-logged-out'])?' · vu : '.h($x['last-logged-out']):'').'</small><a href="'.h(u('edit',['id'=>$x['.id']])).'">Modifier</a> ';
  if($p)echo ' · <a href="'.h('https://wa.me/'.$p.'?text='.rawurlencode("Bonjour, votre abonnement Internet ".$x['name'].($e?" expire le $e.":'.'))).'">Rappel WhatsApp</a>';
  echo '<br>'.form('renew',$x['.id'],'+30 jours').form($d?'on':'off',$x['.id'],$d?'Réactiver':'Suspendre').form('del',$x['.id'],'Supprimer','del').'</div>';}
 $csv="Nom;Profil;Expire;Telephone;Etat\n";foreach($secrets as $x){[$e,$p]=meta($x['comment']??'');$csv.=preg_replace('/^[=+\-@]/',"'$0",str_replace([';',"\n"],' ',$x['name'])).';'.($x['profile']??'').";$e;$p;".(($x['disabled']??'')==='true'?'suspendu':'actif')."\n";}
 echo '<button onclick=\'window.Afro?Afro.save("abonnes.csv",'.json_encode($csv,JSON_HEX_APOS|JSON_HEX_TAG|JSON_HEX_AMP|JSON_INVALID_UTF8_SUBSTITUTE).'):0\'>Exporter la liste (CSV)</button>';
}
