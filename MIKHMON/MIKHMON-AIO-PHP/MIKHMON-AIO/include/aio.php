<?php
// AIO : choisit les scripts selon le RouterOS (avant 7.10 = dates "jan/01/2026").
if (!function_exists('aio_ros6')) {
  function aio_ros6($API) {
    $k = 'aio_' . ($_GET['session'] ?? '');
    if (is_object($API) && $API->connected) {
      $r = $API->comm('/system/resource/print');
      if (preg_match('/^[0-9.]+/', $r[0]['version'] ?? '', $m)) $_SESSION[$k] = version_compare($m[0], '7.10', '<');
    }
    return !empty($_SESSION[$k]);
  }
}
