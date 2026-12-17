<?php

declare(strict_types=1);

/**
 * V2 panel dump (`panel_api.php`), served as a fixture replay.
 *
 * The committed synthetic fixture has no panel_api snapshot, so this endpoint
 * answers `[]`. Real-panel captures (t30) store the captured dump under
 * `actions.panel_api` and it is replayed verbatim after authentication.
 */

require __DIR__ . '/../src/bootstrap.php';

(new XtreamCompat\Router())->panelApi();
