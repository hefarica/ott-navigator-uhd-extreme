<?php

declare(strict_types=1);

/**
 * XMLTV EPG endpoint.
 *
 * Example:
 *   /xmltv.php?username=demo&password=demo
 *
 * Always HTTP 200. Bad credentials return an empty but well-formed <tv/> document.
 */

require __DIR__ . '/../src/bootstrap.php';

(new XtreamCompat\Router())->xmltv();
