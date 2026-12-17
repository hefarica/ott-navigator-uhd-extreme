<?php

declare(strict_types=1);

/**
 * Optional metadata/EPG sidecar (t53), opt-in via XTREAM_METADATA_ENABLED=1.
 *
 * Same username/password authentication as player_api.php. Returns sanitized
 * JSON metadata; it never changes the Xtream responses and never includes
 * credentials. With the flag unset it answers {"error":"metadata_disabled"}.
 */

require __DIR__ . '/../src/bootstrap.php';

(new XtreamCompat\Router())->metadata();
