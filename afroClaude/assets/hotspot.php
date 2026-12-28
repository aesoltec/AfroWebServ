<?php
// Pages du portail captif RouterOS, personnalisées.
function hs_files($P){
 $root=__DIR__.'/portail-hotspot';$files=[];
 if(!is_dir($root))return [];
 $base=strlen($root)+1;
 foreach(new RecursiveIteratorIterator(new RecursiveDirectoryIterator($root,FilesystemIterator::SKIP_DOTS)) as $f){
  if(!$f->isFile()||$f->getFilename()==='README-portail.md')continue;
  $name=str_replace(DIRECTORY_SEPARATOR,'/',substr($f->getPathname(),$base));
  $body=file_get_contents($f->getPathname());if($body!==false)$files[$name]=$body;
 }
 $over=[];foreach(['hname'=>'nomHotspot','slogan'=>'slogan','dns'=>'dnsName'] as $src=>$dst)if(trim((string)($P[$src]??''))!=='')$over[$dst]=trim($P[$src]);
 if(!empty($P['net']))$over['adresseIp']=explode('/',trim((string)$P['net']),2)[0];
 $owner=[];foreach(['owner'=>'nom','tel'=>'telephone'] as $src=>$dst)if(trim((string)($P[$src]??''))!=='')$owner[$dst]=trim($P[$src]);
 if($owner)$over['proprietaire']=$owner;
 if($over){$json=json_encode($over,JSON_UNESCAPED_UNICODE|JSON_UNESCAPED_SLASHES|JSON_HEX_TAG|JSON_HEX_APOS|JSON_HEX_AMP|JSON_HEX_QUOT);$files['portail-config.js']='(function(){var c=window.HOTSPOT_CONFIG=window.HOTSPOT_CONFIG||{};var o='.$json.';for(var k in o)if(k!=="proprietaire")c[k]=o[k];if(o.proprietaire)c.proprietaire=Object.assign(c.proprietaire||{},o.proprietaire);})();';
  foreach($files as $name=>&$body)if(substr($name,-5)==='.html')$body=str_replace('<script src="config.js"></script>','<script src="config.js"></script><script src="portail-config.js"></script>',$body);unset($body);
 }
 ksort($files);return $files;
}
// Envoi FTP minimal vers le routeur.
function hs_upload($host,$user,$pass,$dir,$files){
 $c=@fsockopen($host,21,$n,$e,8);if(!$c)return 'Connexion FTP impossible';stream_set_timeout($c,10);
 $read=function()use($c){do{$l=fgets($c,512);}while($l!==false&&!preg_match('/^\d{3} /',$l));return (string)$l;};
 $cmd=function($x)use($c,$read){fwrite($c,"$x\r\n");return $read();};
 $read();$cmd("USER $user");if(strpos($cmd("PASS $pass"),'230')!==0)return 'Identifiants FTP refusés';$cmd('TYPE I');
 $mkdir=function($path)use($cmd){$r=$cmd("MKD $path");if(strpos($r,'257')===0)return true;if(strpos($r,'550')===0){$r=$cmd("CWD $path");if(strpos($r,'250')===0){$cmd('CWD /');return true;}}return false;};
 if(!$mkdir($dir))return "Création du dossier portail refusée : $dir";
 foreach($files as $name=>$body){$parent=dirname($name);if($parent!=='.'&&!$mkdir($dir.'/'.$parent))return "Création du sous-dossier refusée : $parent";if(!preg_match('/\((\d+),(\d+),(\d+),(\d+),(\d+),(\d+)\)/',$cmd('PASV'),$m))return 'Mode passif refusé';
  $d=@fsockopen($host,$m[5]*256+$m[6],$n,$e,8);if(!$d)return 'Canal de données impossible';$r=$cmd("STOR $dir/$name");if($r===''||$r[0]!=='1'){fclose($d);return "Envoi refusé : $name";}fwrite($d,$body);fclose($d);if(strpos($read(),'226')!==0)return "Envoi incomplet : $name";}
 $cmd('QUIT');return '';
}
