<?php

declare(strict_types=1);

/**
 * Xtream-compatible account/server dump plus action dispatch.
 *
 * Examples:
 *   /player_api.php?username=demo&password=demo
 *   /player_api.php?username=demo&password=demo&action=get_live_categories
 *   /player_api.php?username=demo&password=demo&action=get_live_streams&category_id=101
 *
 * Always HTTP 200. Bad credentials return {"user_info":{"auth":0}}.
 */

require __DIR__ . '/../src/bootstrap.php';

(new XtreamCompat\Router())->playerApi();
