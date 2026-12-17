<?php

declare(strict_types=1);

/**
 * Bootstrap for the stdlib-only Xtream-compatible synthetic panel.
 *
 * The public endpoints are thin wrappers:
 *
 *     require __DIR__ . '/../src/bootstrap.php';
 *     (new XtreamCompat\Router())->playerApi();
 *
 * There is deliberately no Composer autoloader and no framework: the server must
 * run on the PHP 8.4 CLI installed for this project (see tools/php/check_env.ps1).
 */

error_reporting(E_ALL);
ini_set('display_errors', '0');
ini_set('log_errors', '1');

if (!defined('XTREAM_COMPAT_SERVER_ROOT')) {
    define('XTREAM_COMPAT_SERVER_ROOT', dirname(__DIR__));
}

spl_autoload_register(static function (string $class): void {
    $prefix = 'XtreamCompat\\';
    if (!str_starts_with($class, $prefix)) {
        return;
    }
    $relative = substr($class, strlen($prefix));
    if ($relative === '' || str_contains($relative, '..')) {
        return;
    }
    $file = __DIR__ . '/' . str_replace('\\', '/', $relative) . '.php';
    if (is_file($file)) {
        require $file;
    }
});
