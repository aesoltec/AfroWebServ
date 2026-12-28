<?php
require_once __DIR__.'/../include/aio.php';
include __DIR__.'/userprofilebyname.'.(aio_ros6($API ?? null)?'ros6':'ros7').'.php';
