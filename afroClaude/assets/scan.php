<?php
if(PHP_SAPI!=='cli')session_start();else $_SESSION=['mikhmon'=>'cli'];
header('Content-Type: application/json');
function out($a){echo json_encode($a);exit;}
if(!isset($_SESSION['mikhmon'])&&!(isset($_SESSION['box'])&&($_GET['op']??'')==='mndp'))out(['error'=>'Reconnectez-vous à Mikhmon.']);
if(PHP_SAPI!=='cli')session_write_close();set_time_limit(90);
$op=$_GET['op']??'';$v=basename($_GET['v']??'');$found=[];
if($op=='info'){
 $lib=glob('*/lib/routeros_api.class.php');if(!$lib)out(['error'=>'Aucun Mikhmon installé']);require $lib[0];
 $api=new RouterosAPI();$api->attempts=1;$api->timeout=8;$ip=$_POST['ip']??'';
 if(!filter_var($ip,FILTER_VALIDATE_IP)||!$api->connect($ip,$_POST['user']??'',$_POST['pass']??''))out(['error'=>'Connexion impossible : vérifiez l’IP, l’utilisateur, le mot de passe et le service API.']);
 $get=function($cmd,$keys)use($api){$r=$api->comm($cmd);if(!is_array($r)||isset($r['!trap']))return '';foreach($r as $x)foreach($keys as $k)if(!empty($x[$k]))return mb_scrub($x[$k]);return '';};
 out(['identity'=>$get('/system/identity/print',['name']),
  'ssid'=>$get('/interface/wifi/print',['configuration.ssid','ssid'])?:$get('/interface/wireless/print',['ssid']),
  'dns'=>$get('/ip/hotspot/profile/print',['dns-name'])]);
}
if($op=='mndp'){
 $c=stream_context_create(['socket'=>['so_broadcast'=>true]]);
 $s=@stream_socket_server('udp://0.0.0.0:5678',$n,$e,STREAM_SERVER_BIND,$c);
 if(!$s)out(['error'=>"Port MNDP occupé : $e"]);
 $to=['255.255.255.255'];
 foreach(explode(',',$_GET['bc']??'') as $b)if(filter_var($b,FILTER_VALIDATE_IP,FILTER_FLAG_IPV4))$to[]=$b;
 $end=microtime(true)+5;$next=0;
 while(microtime(true)<$end){
  if(microtime(true)>$next){foreach($to as $b)@stream_socket_sendto($s,"\0\0\0\0",0,"$b:5678");$next=microtime(true)+2;}
  $r=[$s];$w=$x=null;if(!stream_select($r,$w,$x,0,300000))continue;
  $p=stream_socket_recvfrom($s,1500,0,$from);$l=strlen($p);if($l<8)continue;
  $t=[];for($i=4;$i+4<=$l;){$h=unpack('nt/nl',substr($p,$i,4));$t[$h['t']]=substr($p,$i+4,$h['l']);$i+=4+$h['l'];}
  $ip=isset($t[17])&&strlen($t[17])==4?inet_ntop($t[17]):explode(':',$from)[0];
  $mac=isset($t[1])?bin2hex($t[1]):$ip;$found[$mac]=['ip'=>$ip,'name'=>mb_scrub($t[5]??'MikroTik'),'info'=>trim(($t[12]??'').' '.($t[7]??'')),'mac'=>isset($t[1])?strtoupper(implode(':',str_split(bin2hex($t[1]),2))):'','via'=>'MNDP'];
 }
}elseif($op=='tcp'){
 $a=explode('/',trim($_GET['range']??''));$n=ip2long($a[0]);$bits=(int)($a[1]??24);
 if($n===false||$bits<24||$bits>32)out(['error'=>'Plage invalide (/24 à /32), ex. 172.26.98.0/24']);
 $size=1<<(32-$bits);$base=$n&~($size-1);
 $ips=[];for($i=0;$i<$size;$i++)if($size<3||($i>0&&$i<$size-1))$ips[]=long2ip($base+$i);
 foreach(array_chunk($ips,64) as $chunk){
  $wait=[];foreach($chunk as $ip){$s=@stream_socket_client("tcp://$ip:8728",$en,$es,1,STREAM_CLIENT_CONNECT|STREAM_CLIENT_ASYNC_CONNECT);if($s)$wait[$ip]=$s;}
  $end=microtime(true)+3;
  while($wait&&microtime(true)<$end){
   $r=$x=null;$w=$wait;if(!@stream_select($r,$w,$x,0,200000))continue;
   foreach($w as $s){$ip=array_search($s,$wait,true);if(stream_socket_get_name($s,true))$found[$ip]=['ip'=>$ip,'name'=>$ip,'info'=>'Port API 8728 ouvert','mac'=>'','via'=>'TCP'];fclose($s);unset($wait[$ip]);}
  }
  foreach($wait as $s)fclose($s);
 }
}else{
 if(!is_file("$v/include/config.php"))out(['error'=>'Dossier inconnu']);
 require "$v/include/config.php";require "$v/lib/routeros_api.class.php";
 if($op=='agents')out(['agents'=>array_values(array_diff(array_map('strval',array_keys($data)),['mikhmon']))]);
 $d=$data[$_GET['s']??'']??null;if(!$d)out(['error'=>'Choisissez un routeur enregistré.']);
 $api=new RouterosAPI();$api->attempts=1;$api->timeout=10;
 if(!$api->connect(explode('!',$d[1])[1],explode('@|@',$d[2])[1],decrypt(explode('#|#',$d[3])[1])))out(['error'=>'Connexion à l\'agent impossible.']);
 $romon=$op=='romon';
 $list=$romon?$api->comm('/tool/romon/discover',['duration'=>'5s']):$api->comm('/ip/neighbor/print');
 if(isset($list['!trap']))out(['error'=>$list['!trap'][0]['message']??'Refusé par le routeur']);
 foreach((array)$list as $x){$mac=$x['mac-address']??$x['address']??'';$ip=$romon?'':($x['address']??'');
  $found[$mac.$ip]=['ip'=>$ip,'name'=>mb_scrub($x['identity']??'MikroTik'),'info'=>trim(($x['board']??'').' '.($x['version']??'')),'mac'=>$mac,'via'=>$romon?'RoMON':'Voisin IP'];}
}
out(['list'=>array_values($found)]);
