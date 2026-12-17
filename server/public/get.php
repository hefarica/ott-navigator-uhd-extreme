<?php

declare(strict_types=1);

/**
 * M3U playlist endpoint.
 *
 * Examples:
 *   /get.php?username=demo&password=demo&type=m3u_plus&output=ts
 *   /get.php?username=demo&password=demo&type=m3u_plus&output=m3u8
 *   /get.php?username=demo&password=demo&type=m3u
 *
 * Always HTTP 200. Bad credentials return an empty (valid) #EXTM3U playlist.
 */

require __DIR__ . '/../src/bootstrap.php';

(new XtreamCompat\Router())->playlist();
