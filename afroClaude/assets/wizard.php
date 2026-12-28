<?php
$cli=PHP_SAPI==='cli';
if(!$cli){session_start();
if(!isset($_SESSION['mikhmon'])){header('Location: /'.rawurlencode(basename(dirname(glob('*/admin.php')[0]??''))).'/admin.php?id=login');exit;}}
else{$_SESSION=['t'=>'cli'];$_POST=(array)json_decode(stream_get_contents(STDIN),true);$_POST['k']='cli';}
require __DIR__.'/hotspot.php';
$lib=glob('*/lib/routeros_api.class.php');require $lib[0];
$_SESSION['t']=$_SESSION['t']??bin2hex(random_bytes(16));
$P=array_map(fn($x)=>is_array($x)?$x:trim($x),$_POST);$ok=hash_equals($_SESSION['t'],(string)($P['k']??''));$a=$ok?($P['a']??''):'';
function h($x){return htmlspecialchars((string)$x,ENT_QUOTES);}
function q($x){return '"'.addcslashes($x,"\\\"$").'"';}
function v($k,$d=''){global $P;return is_string($P[$k]??null)&&$P[$k]!==''?$P[$k]:$d;}
function c($k){global $P;return !empty($P[$k]);}

function ap_script(&$err){$ssid=v('ssid','WIFI-ZONE');$wk=v('wkey');$ip=v('apip');$gw=v('apgw');
 if($wk!==''&&(strlen($wk)<8||strlen($wk)>63))$err[]='Clé Wi-Fi : 8 à 63 caractères.';
 if($ip!==''&&(!preg_match('#^([\d.]+)/(\d|[12]\d|3[0-2])$#',$ip,$mm)||!filter_var($mm[1],FILTER_VALIDATE_IP,FILTER_FLAG_IPV4)))$err[]='IP fixe attendue : 10.10.10.2/24';
 if($ip!==''&&!filter_var($gw,FILTER_VALIDATE_IP))$err[]='Passerelle invalide.';
 if(preg_match('/[\r\n]/',$ssid.$wk.v('host')))$err[]='Valeur invalide.';if($err)return '';
 $L=['# AfroWebServ - point d acces',':delay 3s'];
 $t=function($c)use(&$L){$stop=preg_match('#^/interface bridge add#',$c)?'; :error "stop"':'';$L[]=':do { :local f [:parse '.q($c).']; $f } on-error={ :log warning "AfroSetup echec"'.$stop.' }';};
 $t('/system backup save name=avant-afro');$t('/system identity set name='.q(v('host','AP-1')));
 foreach(['/ip hotspot','/ip dhcp-server','/ip dhcp-client','/ip address','/ip firewall filter','/ip firewall nat','/interface bridge port','/interface bridge'] as $x)$t(":foreach i in=[$x find] do={ :do { $x remove \$i } on-error={} }");
 $t('/interface bridge add name=bridge1');
 foreach(['ethernet','wifi','wireless'] as $k)$t(":foreach i in=[/interface $k find] do={ /interface bridge port add bridge=bridge1 interface=\$i }");
 $sec=$wk===''?'security.authentication-types=""':'security.authentication-types=wpa2-psk security.passphrase='.q($wk);
 $t('/interface wifi set [find] configuration.mode=ap configuration.ssid='.q($ssid).' '.$sec.' disabled=no');
 if($wk!=='')$t('/interface wireless security-profiles set [find default=yes] mode=dynamic-keys authentication-types=wpa2-psk wpa2-pre-shared-key='.q($wk));
 $t('/interface wireless set [find] mode=ap-bridge ssid='.q($ssid).' disabled=no');
 if($ip==='')$t('/ip dhcp-client add interface=bridge1 disabled=no');
 else{$t("/ip address add address=$ip interface=bridge1");$t("/ip route add gateway=$gw");$t("/ip dns set servers=$gw,8.8.8.8");}
 return implode("\r\n",$L)."\r\n";}
function script(&$err){global $P;
 if(!empty($P['apmode']))return ap_script($err);
 $wan=v('wan','ether1');$lan=array_values(array_diff((array)($P['lan']??[]),[$wan]));
 foreach(array_merge([$wan],$lan) as $i)if(!preg_match('/^[A-Za-z0-9._-]{1,30}$/',$i))$err[]='Port invalide';
 if(!$lan&&!c('wifi'))$err[]='Choisissez au moins un port LAN ou le Wi-Fi.';
 [$ip,$m]=array_pad(explode('/',v('net','10.10.10.1/24')),2,'24');$m=(int)$m;
 if(!filter_var($ip,FILTER_VALIDATE_IP,FILTER_FLAG_IPV4)||$m<16||$m>29)$err[]='Adressage attendu : 10.10.10.1/24 (masque /16 à /29).';
 $br=v('bridge','bridge1');if(!preg_match('/^[A-Za-z0-9_-]{1,30}$/',$br))$err[]='Nom du pont invalide.';
 foreach(['user','pass','hsuser','hspass','wkey','ip','host','ssid','dns','admin','radip','radsec','zt','vpn','vpnu','vpnp','sid'] as $k)if(strlen(v($k))>64||preg_match('/[\r\n]/',v($k)))$err[]="Champ $k invalide";
 if($err)return '';
 $size=1<<(32-$m);$n=ip2long($ip)&~($size-1);$netw=long2ip($n);$pool=long2ip($n+2).'-'.long2ip($n+$size-2);
 if(ip2long($ip)!==$n+1){$err[]='La passerelle doit être la première adresse du réseau, ex. '.long2ip($n+1)."/$m";return '';}
 $L=[];$t=function($cmd)use(&$L){$label=strtok($cmd,'=');$L[]=':onerror afroError in={ :local afroCommand [:parse '.q($cmd).']; $afroCommand } do={ :set afroFailed true; :log error '.q('AfroSetup échec: '.$label).'; :log error $afroError }';};
 $L[]='# AfroWebServ - configuration initiale';$L[]=':global afroFailed false';$L[]=':delay 3s';
 $t('/system backup save name=avant-afro');
 $t('/system identity set name='.q(v('host','MikroTik')));
 if(c('wipe'))foreach(['/ip hotspot','/ip dhcp-server','/ip dhcp-server network','/ip dhcp-client','/ip address','/ip pool','/ip firewall filter','/ip firewall nat','/ip firewall mangle','/interface bridge port','/interface bridge'] as $s)$t(":foreach i in=[$s find] do={ :do { $s remove \$i } on-error={} }");
  $t("/interface bridge add name=$br");foreach($lan as $i)$t("/interface bridge port add bridge=$br interface=$i");
 if(c('wifi')){$ssid=q(v('ssid','WIFI-ZONE'));
  $t("/interface wifi set [find] configuration.mode=ap configuration.ssid=$ssid security.authentication-types=\"\" disabled=no");
  $t(":foreach i in=[/interface wifi find] do={ /interface bridge port add bridge=$br interface=\$i }");
  $t("/interface wireless set [find] mode=ap-bridge ssid=$ssid disabled=no");
  if(($wk=v('wkey'))!==''){if(strlen($wk)<8||strlen($wk)>63)$err[]='Clé Wi-Fi : 8 à 63 caractères.';
   $t('/interface wifi set [find] security.authentication-types=wpa2-psk security.passphrase='.q($wk));
   $t('/interface wireless security-profiles set [find default=yes] mode=dynamic-keys authentication-types=wpa2-psk wpa2-pre-shared-key='.q($wk));}
  $t(":foreach i in=[/interface wireless find] do={ /interface bridge port add bridge=$br interface=\$i }");}
 $t("/ip dhcp-client add interface=$wan disabled=no");
 $t("/ip address add address=$ip/$m interface=$br");
 $t("/ip pool add name=pool-lan ranges=$pool");
 $t("/ip dhcp-server add name=dhcp-lan interface=$br address-pool=pool-lan lease-time=1h disabled=no");
 $t("/ip dhcp-server network add address=$netw/$m gateway=$ip dns-server=$ip,8.8.8.8 ntp-server=$ip");
 $t('/ip dns set allow-remote-requests=yes servers=8.8.8.8,1.1.1.1');
 $t("/ip firewall nat add chain=srcnat out-interface=$wan action=masquerade");
 $t('/ip firewall filter add chain=input connection-state=established,related action=accept');
 $t('/ip firewall filter add chain=input connection-state=invalid action=drop');
 $t("/ip firewall filter add chain=input in-interface=$wan protocol=icmp action=accept");
 $t("/ip firewall filter add chain=input in-interface=$wan action=drop comment=\"bloque l acces depuis Internet\"");
 $tz=v('tz','manual');$off=v('off','+00:00');
 if(!preg_match('#^[+-](0\d|1[0-4]):[0-5]\d$#',$off)||!preg_match('#^(manual|[A-Za-z_]+/[A-Za-z_]+)$#',$tz))$err[]='Fuseau horaire invalide.';
 $t("/system clock set time-zone-autodetect=no time-zone-name=$tz");
 if($tz==='manual')$t("/system clock manual set time-zone=$off");
 $t('/system ntp client set enabled=yes servers=pool.ntp.org,time.google.com');
 $t('/system ntp client set enabled=yes primary-ntp=162.159.200.1 secondary-ntp=216.239.35.0');
 $t('/system ntp server set enabled=yes');
 $t('/interface list add name=LAN-AFRO');$t("/interface list member add list=LAN-AFRO interface=$br");
 if(c('secure')){foreach(['telnet','ftp','api-ssl'] as $x)$t("/ip service set $x disabled=yes");
  $t('/ip neighbor discovery-settings set discover-interface-list=LAN-AFRO');$t('/tool mac-server set allowed-interface-list=LAN-AFRO');$t('/tool mac-server mac-winbox set allowed-interface-list=LAN-AFRO');}
 if(($hr=v('reboot'))!==''){if(!preg_match('/^([01]\d|2[0-3]):[0-5]\d$/',$hr))$err[]='Heure de redémarrage : HH:MM';
  $t("/system scheduler add name=afro-reboot start-time=$hr:00 interval=1d on-event=\"/system reboot\"");}
 if(c('radius'))$t('/radius add service=hotspot,ppp address='.q(v('radip')).' secret='.q(v('radsec')));
 if(c('hotspot')){$dns=q(v('dns','zone.wifi'));$by=array_values(array_intersect((array)($P['by']??[]),['http-chap','http-pap','cookie','mac','mac-cookie','https','trial']))?:['http-chap','cookie'];
  if(in_array('https',$by)){$t("/certificate add name=hs-cert common-name=$dns days-valid=3650");$t('/certificate sign hs-cert');}
  $t("/ip hotspot profile add name=hsprof hotspot-address=$ip dns-name=$dns login-by=".implode(',',$by).(in_array('https',$by)?' ssl-certificate=hs-cert':'').(c('radius')?' use-radius=yes':''));
  $apm=max(1,min(10,(int)v('apm','2')));$t("/ip hotspot add name=hotspot1 interface=$br address-pool=pool-lan profile=hsprof addresses-per-mac=$apm disabled=no");}
 if(c('hotspot')){$rate=v('rate');$sh=max(1,min(50,(int)v('shared','1')));
  if($rate!==''&&!preg_match('#^[0-9]+[kM]?/[0-9]+[kM]?$#',$rate))$err[]='Débit : envoi/réception, ex. 2M/5M';
  $t("/ip hotspot user profile set [find default=yes] shared-users=$sh".($rate!==''?' rate-limit='.$rate:'').' keepalive-timeout=2m idle-timeout=5m');
  $t('/ip hotspot profile set hsprof http-cookie-lifetime=1d');
  foreach(array_filter(array_map('trim',explode(',',v('garden')))) as $g){if(preg_match('/^[A-Za-z0-9.*-]{3,60}$/',$g))$t("/ip hotspot walled-garden add dst-host=$g action=allow");else $err[]='Domaine autorisé invalide';}}
 if(c('hotspot')&&($hu=v('hsuser'))!==''){if(strlen($hu)>32||strlen(v('hspass'))<4||strlen(v('hspass'))>64)$err[]='Premier utilisateur : mot de passe de 4 caractères minimum.';
  $t('/ip hotspot user add name='.q($hu).' password='.q(v('hspass')).' profile=default comment="premier utilisateur"');}
 if(c('ttl'))$t("/ip firewall mangle add chain=postrouting out-interface=$br action=change-ttl new-ttl=set:1 passthrough=yes comment=\"anti-partage\"");
 if(c('ppp')){$t('/ip pool add name=pool-ppp ranges=10.20.0.2-10.20.3.254');
  $t('/ppp profile add name=pppoe local-address=10.20.0.1 remote-address=pool-ppp dns-server=1.1.1.1,8.8.8.8 only-one=yes');
  $t('/interface pppoe-server server add service-name='.q(v('sid','pppoe'))." interface=$br default-profile=pppoe one-session-per-host=yes disabled=no");
  if(c('radius'))$t('/ppp aaa set use-radius=yes');}
 if(v('zt')!==''){if(!preg_match('/^[0-9a-f]{16}$/i',v('zt')))$err[]='ID ZeroTier : 16 caractères.';
  $t('/zerotier enable zt1');$t('/zerotier interface add name=zerotier1 instance=zt1 network='.v('zt'));}
 if(v('vpn')!=='')$t('/interface l2tp-client add name=l2tp-out1 connect-to='.q(v('vpn')).' user='.q(v('vpnu')).' password='.q(v('vpnp')).' disabled=no');
 $t('/ip service set api disabled=no');
 if(v('admin')!==''){if(strlen(v('admin'))<8)$err[]='Mot de passe admin : 8 caractères minimum.';$t('/user set [find name='.q(v('user','admin')).'] password='.q(v('admin')));}
 $L[]=':if ($afroFailed) do={ :log error "AfroSetup terminé avec erreurs : consulter le journal" } else={ :log info "AfroSetup terminé avec succès" }';
 return $err?'':implode("\r\n",$L)."\r\n";
}
$err=[];$msg='';$info=null;$rsc='';$api=null;$files=null;
if($a!==''&&preg_match('/[\r\n]/',v('user').v('pass').v('ip'))){$err[]='Identifiants invalides.';$a='';}
if($a!==''){
 if($a==='files')$files=hs_files($P);
 if(in_array($a,['check','mode','apply','verify','pages','audit'])){$api=new RouterosAPI();$api->attempts=1;$api->timeout=8;
  if(!$api->connect(v('ip'),v('user','admin'),v('pass'))){$err[]='Connexion impossible : IP, utilisateur, mot de passe ou service API.';$api=null;}}
 $get=function($c)use(&$api){$r=$api->comm($c);return is_array($r)&&!isset($r['!trap'])?$r:[];};
 if($api&&$a==='check'){$res=$get('/system/resource/print')[0]??[];$dm=$get('/system/device-mode/print')[0]??[];
  $pk=array_column($get('/system/package/print'),'name');$arch=$res['architecture-name']??'?';
  $_SESSION['ports']=array_values(array_filter(array_column(array_merge($get('/interface/ethernet/print'),$get('/interface/wifi/print'),$get('/interface/wireless/print')),'name'),fn($x)=>preg_match('/^[A-Za-z0-9._-]{1,30}$/',$x)));
  $radios=count(preg_grep('/^(wlan|wifi)/',$_SESSION['ports']));
  $info=['Wi-Fi intégré'=>$radios?"$radios radio(s), même SSID sur chacune":'aucune carte : utilisez un point d’accès sur un port LAN coché','Planificateur (expiration des tickets)'=>in_array($dm['scheduler']??'',['false','no'],true)?'BLOQUÉ : activez le mode avancé':'autorisé','Modèle'=>$res['board-name']??'?','RouterOS'=>$res['version']??'?','Architecture'=>$arch,'Ports'=>implode(', ',array_column($get('/interface/ethernet/print'),'name')),
   'Mode'=>$dm['mode']??'non géré (RouterOS ancien)','Hotspot autorisé'=>($dm['hotspot']??'true')==='false'||($dm['hotspot']??'')==='no'?'NON : activez le mode avancé':'oui',
   'ZeroTier'=>!preg_match('/^arm/',$arch)?'non pris en charge sur cette architecture':(in_array('zerotier',$pk)?'paquet installé':'compatible, paquet à installer'),'L2TP / VPN'=>'disponible'];}
 if($api&&$a==='verify'){$clk=$get('/system/clock/print')[0]??[];$ntp=$get('/system/ntp/client/print')[0]??[];$dns=$get('/ip/dns/print')[0]??[];
  $ok_=fn($b,$x)=>($b?'✅ ':'❌ ').$x;
  $info=['Heure'=>$ok_(!preg_match('#1970#',$clk['date']??'1970'),($clk['date']??'?').' '.($clk['time']??'').' '.($clk['time-zone-name']??'')),
   'NTP'=>$ok_(in_array($ntp['status']??'',['synchronized','using-local-clock'])||!empty($ntp['active-server']),$ntp['status']??$ntp['active-server']??'non synchronisé'),
   'DNS'=>$ok_(($dns['allow-remote-requests']??'')==='true'||($dns['allow-remote-requests']??'')==='yes',$dns['servers']??''),
   'DHCP'=>$ok_(count($get('/ip/dhcp-server/print'))>0,'serveur DHCP'),'NAT'=>$ok_(count($get('/ip/firewall/nat/print'))>0,'masquerade'),
   'Hotspot'=>$ok_(count($get('/ip/hotspot/print'))>0,'serveur hotspot'),'PPPoE'=>$ok_(count($get('/interface/pppoe-server/server/print'))>0,'serveur PPPoE (si demandé)'),
   'Internet (client DHCP WAN)'=>$ok_(($get('/ip/dhcp-client/print')[0]['status']??'')==='bound','adresse WAN')];}
 if($api&&$a==='pages'){$flash=false;foreach($get('/file/print') as $x)if(($x['name']??'')==='flash')$flash=true;$dir=($flash?'flash/':'').'aes-hotspot';
  $ftp=null;foreach($get('/ip/service/print') as $x)if(($x['name']??'')==='ftp')$ftp=$x;
  if($ftp)$api->comm('/ip/service/set',['.id'=>$ftp['.id'],'disabled'=>'no']);
  $e=hs_upload(v('ip'),v('user','admin'),v('pass'),$dir,hs_files($P));
  if($ftp&&($ftp['disabled']??'')==='true')$api->comm('/ip/service/set',['.id'=>$ftp['.id'],'disabled'=>'yes']);
  $n=0;if(!$e)foreach($get('/ip/hotspot/profile/print') as $x){$r=$api->comm('/ip/hotspot/profile/set',['.id'=>$x['.id'],'html-directory'=>$dir]);if(!isset($r['!trap']))$n++;}
  if($e)$err[]=$e;else $msg="Pages envoyées dans $dir et appliquées à $n profil(s) hotspot.";}
 if($api&&$a==='audit'){$sv=[];foreach($get('/ip/service/print') as $x)if(($x['disabled']??'')!=='true'&&in_array($x['name']??'',['telnet','ftp','www','api'])&&empty($x['address']))$sv[$x['name']]=$x['name'];
  $drop=array_filter($get('/ip/firewall/filter/print'),fn($x)=>($x['chain']??'')==='input'&&($x['action']??'')==='drop'&&($x['disabled']??'')!=='true');
  $ver=$get('/system/resource/print')[0]['version']??'?';
  $info=['RouterOS'=>$ver,
   'Pare-feu en entrée'=>$drop?'✅ règle de blocage présente':'❌ aucune règle drop : routeur exposé',
   'Services sans restriction'=>$sv?'⚠ '.implode(', ',$sv):'✅ aucun parmi telnet, ftp, www, api',
   'Compte admin'=>in_array('admin',array_column($get('/user/print'),'name'),true)?'⚠ le compte « admin » existe : mot de passe fort obligatoire':'✅ renommé',
   'Hotspot existants'=>(string)count($get('/ip/hotspot/print')),'Serveurs DHCP'=>(string)count($get('/ip/dhcp-server/print')),'Ponts'=>implode(', ',array_column($get('/interface/bridge/print'),'name'))?:'aucun'];}
 if($api&&$a==='mode'){$api->timeout=3;$r=$api->comm('/system/device-mode/update',['mode'=>'advanced','activation-timeout'=>'5m']);
  if(isset($r['!trap']))$r=$api->comm('/system/device-mode/update',['mode'=>'enterprise','activation-timeout'=>'5m']);
  if(isset($r['!trap']))$err[]=$r['!trap'][0]['message']??'Refusé';
  else $msg='Demande envoyée. Dans les 5 minutes : DÉBRANCHEZ l’alimentation puis rebranchez, ou appuyez brièvement sur le bouton Mode/Reset. Un redémarrage logiciel annule la demande.';}
 if($a==='preview'||$a==='apply'||$a==='download')$rsc=script($err);
 if($a==='download'&&$rsc){header('Content-Type: text/plain');header('Content-Disposition: attachment; filename="config-mikrotik.rsc"');echo $rsc;exit;}
 if($api&&$a==='apply'&&$rsc){
  if(!c('sure'))$err[]='Cochez la confirmation de remplacement.';
  elseif(($dm=$get('/system/device-mode/print'))&&isset($dm[0])&&(in_array(strtolower((string)($dm[0]['scheduler']??'yes')),['false','no'],true)||(c('hotspot')&&in_array(strtolower((string)($dm[0]['hotspot']??'yes')),['false','no'],true))))$err[]='RouterOS bloque le planificateur ou le Hotspot dans le Device Mode. Activez le mode avancé, confirmez physiquement le changement dans les 5 minutes, puis relancez le diagnostic et l’application.';
  elseif(!c('wipe')&&($used=array_filter(['hotspot'=>$get('/ip/hotspot/print'),'serveur DHCP'=>$get('/ip/dhcp-server/print'),'ports déjà dans un pont'=>array_filter($get('/interface/bridge/port/print'),fn($x)=>in_array($x['interface']??'',(array)($P['lan']??[])))])))
   $err[]='Configuration existante détectée ('.implode(', ',array_keys($used)).'). Rien n’a été modifié. Cochez « Effacer la configuration existante » pour la remplacer.';
  elseif(!($api->comm('/system/backup/save',['name'=>'avant-afro','dont-encrypt'=>'yes'])!==null&&sleep(2)===0&&in_array('avant-afro.backup',array_map(fn($x)=>basename($x['name']??''),$get('/file/print')))))
   $err[]='Sauvegarde du routeur introuvable : application annulée.';
  else{foreach($get('/system/script/print') as $x)if(($x['name']??'')==='afro-setup')$api->comm('/system/script/remove',['.id'=>$x['.id']]);
   $r=$api->comm('/system/script/add',['name'=>'afro-setup','source'=>$rsc]);
   if(isset($r['!trap']))$err[]=$r['!trap'][0]['message']??'Ajout refusé';
   else{$id='';foreach($get('/system/script/print') as $x)if(($x['name']??'')==='afro-setup')$id=$x['.id'];
    foreach($get('/system/scheduler/print') as $x)if(($x['name']??'')==='afro-setup-run')$api->comm('/system/scheduler/remove',['.id'=>$x['.id']]);
    if(!$id)$err[]='Le script a été ajouté, mais RouterOS ne le retrouve pas. Rien n’a été planifié.';
    else{$r=$api->comm('/system/scheduler/add',['name'=>'afro-setup-run','interval'=>'10s','on-event'=>'/system scheduler remove [find name=afro-setup-run]; /system script run afro-setup','policy'=>'ftp,reboot,read,write,policy,test,password,sensitive']);
     if(isset($r['!trap']))$err[]='RouterOS a refusé le planificateur : '.($r['!trap'][0]['message']??'erreur inconnue').'. Le script n’a pas été lancé. Vérifiez le Device Mode et relancez le diagnostic.';
     else $msg='Script planifié par RouterOS. Après le changement de réseau, reconnectez-vous à '.strtok(v('net','10.10.10.1/24'),'/').' et consultez le journal : les erreurs éventuelles sont maintenant détaillées sous « AfroSetup échec ».';}}}
 }
}
function f($n,$l,$d='',$type='text'){echo '<small>'.$l.'</small><input type="'.$type.'" name="'.$n.'" value="'.h(v($n,$d)).'">';}
function box($n,$l,$d=false){global $P;echo '<label><input type="checkbox" name="'.$n.'" value="1"'.((isset($P['k'])?c($n):$d)?' checked':'').'> '.$l.'</label>';}
if($cli){$export=null;if($files!==null){$export=[];foreach($files as $name=>$body)$export[$name]=base64_encode($body);}echo json_encode(['msg'=>$msg,'err'=>$err,'info'=>$info,'rsc'=>$rsc,'ports'=>$_SESSION['ports']??null,'files'=>$export],JSON_INVALID_UTF8_SUBSTITUTE);exit;}
?>
<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Configurer un MikroTik</title><link rel="stylesheet" href="/afro.css">
<a href="javascript:history.back()">← Retour</a><h2>Configurer un MikroTik</h2><details class="c"><summary>Schéma du résultat attendu</summary><img src="/schema.png" style="width:100%" alt="Schéma"></details>
<?php if($msg)echo '<div class="r">'.h($msg).'</div>';foreach($err as $e)echo '<div class="r">⚠ '.h($e).'</div>';
if($info){echo '<div class="r">';foreach($info as $k=>$x)echo '<small><b style="display:inline">'.h($k).' :</b> '.h($x).'</small>';echo '</div>';} ?>
<form method="post"><input type="hidden" name="k" value="<?=$_SESSION['t']?>">
<div class="c"><b>1. Connexion au routeur</b><?php f('ip','Adresse IP','192.168.88.1');f('user','Utilisateur','admin');f('pass','Mot de passe (voir étiquette)','','password');?><details><summary>Trouver le routeur (MNDP, API, voisins IP)</summary><div class="row"><button type="button" data-s="mndp">MNDP</button><button type="button" data-s="tcp">API</button><button type="button" data-s="neighbors">Voisins IP</button></div><input id="rg" placeholder="Plage API : 192.168.88.0/24"><select id="ag"></select><div id="found"></div></details><button name="a" value="audit">Audit (lecture seule)</button><button name="a" value="check">Diagnostiquer</button><button name="a" value="mode" onclick="return confirm('Activer le mode avancé ? Une action physique sur le routeur sera nécessaire.')">Activer le mode avancé</button></div>
<div class="c"><b>2. Réseau</b><?php f('host','Nom du routeur','AFRO-ZONE');$ports=($_SESSION['ports']??[])?:['ether1','ether2','ether3','ether4','ether5'];
echo '<small>Port Internet (WAN)</small><select name="wan">';foreach($ports as $e)echo '<option'.(v('wan','ether1')===$e?' selected':'').'>'.h($e).'</option>';echo '</select><small>Ports du pont hotspot / LAN (le diagnostic liste ceux du routeur)</small>';
foreach($ports as $e)if(!preg_match('/^(wlan|wifi)/',$e))echo '<label><input type="checkbox" name="lan[]" value="'.h($e).'"'.((isset($P['lan'])?in_array($e,(array)$P['lan']):$e!=='ether1')?' checked':'').'> '.h($e).'</label>';f('bridge','Nom du pont (bridge)','bridge1');f('apm','Adresses par MAC (MikroTik : 2)','2','number');f('net','Adresse du routeur / masque','10.10.10.1/24');echo '<small>DNS distribués : le routeur, puis 8.8.8.8</small><small>Fuseau horaire</small><select name="tz">';foreach(['manual','Africa/Ouagadougou','Africa/Abidjan','Africa/Bamako','Africa/Niamey','Africa/Lome','Africa/Porto-Novo','Africa/Dakar','Africa/Accra','Africa/Douala','Africa/Kinshasa'] as $z)echo '<option'.(v('tz','manual')===$z?' selected':'').'>'.$z.'</option>';echo '</select>';f('off','Décalage GMT si « manual »','+00:00');box('wifi','Activer le Wi-Fi intégré (réseau ouvert)',true);f('ssid','SSID','WIFI-ZONE');f('wkey','Clé WPA2 (vide = ouvert, usuel pour un hotspot)','','password');f('admin','Nouveau mot de passe du routeur (8+)','','password');?></div>
<div class="c"><b>3. Hotspot</b><?php box('hotspot','Créer le serveur hotspot',true);f('dns','Nom DNS du portail','zone.wifi');echo '<small>Méthodes de connexion</small>';foreach(['http-chap'=>'HTTP CHAP','http-pap'=>'HTTP PAP','cookie'=>'Cookie','mac-cookie'=>'MAC cookie','mac'=>'MAC','https'=>'HTTPS (certificat auto-signé)','trial'=>'Essai gratuit'] as $k=>$l)echo '<label><input type="checkbox" name="by[]" value="'.$k.'"'.((isset($P['k'])?in_array($k,(array)($P['by']??[])):in_array($k,['http-chap','cookie','mac-cookie']))?' checked':'').'> '.$l.'</label>';f('hsuser','Premier utilisateur hotspot (vide = aucun)');f('hspass','Son mot de passe','','password');f('rate','Débit par défaut envoi/réception (vide = illimité)');f('shared','Appareils par ticket (profil default)','1','number');f('garden','Sites accessibles sans ticket (séparés par des virgules)');box('ttl','Bloquer le partage de connexion (TTL = 1)');?></div>
<div class="c"><b>4. PPPoE, RADIUS, VPN</b><?php box('ppp','Créer un serveur PPPoE');f('sid','Nom du service PPPoE','pppoe');box('radius','Utiliser un serveur RADIUS');f('radip','Adresse RADIUS');f('radsec','Secret RADIUS','','password');f('zt','ID réseau ZeroTier (facultatif)');f('vpn','Serveur L2TP (facultatif)');f('vpnu','Utilisateur L2TP');f('vpnp','Mot de passe L2TP','','password');box('secure','Sécuriser le routeur (services inutiles, découverte côté Internet)',true);f('reboot','Redémarrage quotidien HH:MM (facultatif)');?></div>
<div class="c"><b>5. Appliquer</b><small>Avant l’application, le diagnostic doit autoriser le Planificateur et le Hotspot. Si RouterOS les bloque, activez le mode avancé et confirmez le changement par coupure/rétablissement de l’alimentation dans les 5 minutes.</small><button name="a" value="preview">Voir le script</button><?php if($rsc&&$a==='preview')echo '<textarea readonly rows="12" style="width:100%;font:11px monospace">'.h($rsc).'</textarea><button type="button" onclick="var t=document.querySelector(&#39;textarea&#39;);t.focus();t.select()">Tout sélectionner</button><button type="button" onclick="var t=document.querySelector(&#39;textarea&#39;);t.focus();t.select();document.execCommand(&#39;copy&#39;);this.textContent=&#39;Script copié&#39;">Copier tout</button><button type="button" onclick="window.Afro?Afro.save(\'config-mikrotik.rsc\',document.querySelector(\'textarea\').value):alert(\'Copiez le texte\')">Enregistrer le script</button>';box('wipe','Effacer la configuration existante (routeur neuf ou à refaire)');box('sure','Routeur neuf ou à reconfigurer : remplacer sa configuration réseau');?><button name="a" value="verify">Vérifier la configuration (après application)</button><button name="a" value="apply" onclick="return confirm('Remplacer la configuration de ce routeur ?')">Appliquer au routeur</button></div>
</form>
<script>
(function(){var $=function(i){return document.getElementById(i)},v=<?=json_encode(dirname($lib[0],2))?>,bc=[];
try{JSON.parse(window.Afro.networks()).forEach(function(n){bc.push(n.bc);if(!$('rg').value)$('rg').value=n.net})}catch(e){}
function get(q){return fetch('/scan.php?v='+v+'&'+q).then(function(r){return r.json()})}
get('op=agents').then(function(j){(j.agents||[]).forEach(function(a){$('ag').add(new Option('Voisins de '+a,a))})});
document.querySelectorAll('[data-s]').forEach(function(b){b.onclick=function(){$('found').textContent='Recherche…';
get('op='+b.dataset.s+'&bc='+bc.join(',')+'&range='+encodeURIComponent($('rg').value)+'&s='+encodeURIComponent($('ag').value)).then(function(j){$('found').textContent=j.error||(j.list.length?'':'Aucun résultat');
(j.list||[]).forEach(function(x){if(!x.ip)return;var e=document.createElement('button');e.type='button';e.textContent=x.name+' · '+x.ip;e.onclick=function(){document.querySelector('[name=ip]').value=x.ip};$('found').appendChild(e)})})}})})();
</script>
