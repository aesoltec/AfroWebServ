<?php
session_start();
if(!isset($_SESSION['mikhmon'])){$g=basename($_GET['v']??'');if(!is_file("$g/admin.php"))$g=basename(dirname(glob('*/admin.php')[0]??''));header('Location: /'.rawurlencode($g).'/admin.php?id=login');exit;}
$v=basename($_GET['v']??'');$cfg="$v/include/config.php";
if(!is_file($cfg))exit('Dossier inconnu');
require $cfg;
$_SESSION['t']=$_SESSION['t']??bin2hex(random_bytes(8));
function h($x){return htmlspecialchars((string)$x);}
$ok=($_POST['t']??'')===$_SESSION['t'];$msg='';
if($ok&&($_POST['a']??'')=='export'){
 $out=[];foreach((array)($_POST['r']??[]) as $k)if($k!='mikhmon'&&isset($data[$k]))$out[$k]=array_values($data[$k]);
 header('Content-Type: application/json');header('Content-Disposition: attachment; filename="routeurs-mikhmon.json"');
 echo json_encode(['afrowebserv'=>1,'routers'=>(object)$out],JSON_PRETTY_PRINT);exit;
}
// Renvoie la raison du rejet, ou '' si la ligne est un routeur Mikhmon valide.
function refus($k,$row){
 if($k===''||$k==='mikhmon'||strlen($k)>60||preg_match('/[\'"\\\\\[\]$<>!\r\n]/',$k))return 'nom de session invalide';
 if(!is_array($row)||count($row)<3||count($row)>20||array_keys($row)!==range(0,count($row)-1))return 'structure incorrecte';
 foreach($row as $x){
  if(!is_string($x)||strlen($x)>300||preg_match('/[\'\\\\\r\n]|\?>/',$x))return 'valeur interdite';
  if(strpos($x,$k)!==0||!preg_match('/^[!@#%^&*()=]/',substr($x,strlen($k))))return 'champ non reconnu';
 }
 if(strpos($row[0],"$k!")!==0||strpos($row[1],"$k@|@")!==0||strpos($row[2],"$k#|#")!==0)return 'IP, utilisateur ou mot de passe absent';
 if(!preg_match('/^[A-Za-z0-9._:-]{1,253}$/',substr($row[0],strlen($k)+1)))return 'adresse du routeur invalide';
 if(substr($row[1],strlen($k)+3)==='')return 'utilisateur vide';
 return '';
}
$rejets=[];
if($ok&&($_POST['a']??'')=='import'){
 $f=$_FILES['f']??[];$raw='';
 if(($f['error']??1)!==0)$msg='Fichier non reçu.';
 elseif(strtolower(pathinfo($f['name'],PATHINFO_EXTENSION))!=='json'||$f['size']>1000000)$msg='Fichier refusé : choisissez un fichier .json de moins de 1 Mo.';
 else $raw=(string)file_get_contents($f['tmp_name']);
 if($raw!==''){
  $j=json_decode($raw,true);
  if(!is_array($j)||($j['afrowebserv']??null)!==1||!is_array($j['routers']??null)||!$j['routers'])$msg='Fichier non compatible : ce n\'est pas un export de routeurs AfroWebServ.';
  else{
   $lines=explode("\n",preg_replace('/\?>\s*$/','',(string)file_get_contents($cfg)));$lines=array_map(fn($l)=>$l."\n",$lines);if(end($lines)==="\n")array_pop($lines);$add=0;$skip=0;$new=[];
   foreach($j['routers'] as $k=>$row){
    $k=(string)$k;$why=refus($k,$row);
    if($why===''&&isset($data[$k])&&empty($_POST['replace']))$why='existe déjà';
    if($why!==''){$rejets[]="$k : $why";$skip++;continue;}
    $lines=array_values(array_filter($lines,function($l)use($k){return strpos($l,"\$data['$k']")!==0;}));
    if($lines&&substr(end($lines),-1)!="\n")$lines[count($lines)-1].="\n";
    $lines[]="\$data['$k'] = array ('1'=>'".implode("','",$row)."');\n";$data[$k]=$row;$add++;
   }
   if($add){copy($cfg,"$cfg.bak.php");file_put_contents($cfg,implode('',$lines),LOCK_EX);}
   $msg="$add routeur(s) importé(s), $skip ignoré(s).";
  }
 }
}
?>
<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Routeurs</title>
<link rel="stylesheet" href="/afro.css">
<a href="/<?=h(rawurlencode($v))?>/admin.php?id=sessions">← Retour</a><h2>Routeurs : <?=h($v)?></h2><p><b><?=h($msg)?></b></p><?php if($rejets){echo '<div class="r">';foreach(array_slice($rejets,0,30) as $x)echo '<small>'.h($x).'</small>';echo '</div>';} ?>
<form class="c" id="ex" method="post"><b>Exporter</b><input type="hidden" name="t" value="<?=$_SESSION['t']?>"><input type="hidden" name="a" value="export">
<label><input type="checkbox" checked onclick="document.querySelectorAll('[name=\'r[]\']').forEach(e=>e.checked=this.checked)"> <b>Tout sélectionner</b></label>
<?php foreach($data as $k=>$d)if($k!='mikhmon')echo '<label><input type="checkbox" name="r[]" value="'.h($k).'" checked> '.h($k).'</label>';?>
<button>Exporter la sélection</button><small>Le fichier contient des mots de passe récupérables : gardez-le privé.</small></form>
<form class="c" method="post" enctype="multipart/form-data"><b>Importer</b><input type="hidden" name="t" value="<?=$_SESSION['t']?>"><input type="hidden" name="a" value="import"><input type="file" name="f" accept="application/json,.json" required><label><input type="checkbox" name="replace" value="1"> Remplacer les routeurs de même nom</label><button>Importer</button></form>
<script>
document.getElementById('ex').onsubmit=function(e){if(!window.Afro)return;e.preventDefault();
fetch(location.href,{method:'POST',body:new FormData(this)}).then(r=>r.text()).then(t=>Afro.save('routeurs-mikhmon.json',t))};
</script>
