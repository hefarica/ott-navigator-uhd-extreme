<?php

declare(strict_types=1);

/**
 * EPG proxy tests (t31) — standalone, no external network.
 *
 * Spawns a local PHP built-in "upstream" server whose behaviour is controlled by
 * files (mode: ok/500/404/malformed/empty, delay seconds, hit counter) and a
 * local reference-server instance for the xmltv.php wiring test. It covers:
 *
 *   - fixture mode (no XTREAM_EPG_URL) still works (t24 behaviour);
 *   - remote miss -> disk cache -> fresh hit without refetch;
 *   - TTL expiry causes a refetch;
 *   - explicit upstream failures: 404, 500, timeout, malformed XML, empty XML,
 *     oversized response, and stale cache served only under the configured policy;
 *   - per-user max_connections=1 protection: a slow upstream + a second request
 *     either waits and hits the cache (serialization) or returns an explicit busy
 *     error; the upstream is never hit twice;
 *   - cache file names/metadata contain no username/password/URL/host;
 *   - xmltv.php wiring: MISS/HIT headers, explicit error document on upstream
 *     failure, and the unchanged t24 auth-failure body.
 *
 * Run: php app/port/server/tests/epg_proxy.php
 */

require dirname(__DIR__) . '/src/bootstrap.php';

use XtreamCompat\Config;
use XtreamCompat\EpgDocument;
use XtreamCompat\EpgProxy;
use XtreamCompat\Fixtures;

const EPG_USER = 'demo';
const EPG_PASS = 'demo';
const EPG_VALID_XMLTV = '<?xml version="1.0" encoding="UTF-8"?>' . "\n"
    . '<tv generator-info-name="epg-proxy-test">'
    . '<channel id="test.1"><display-name>Test One</display-name></channel>'
    . '<programme start="20261210060000 +0000" stop="20261210070000 +0000" channel="test.1">'
    . '<title>Test Programme</title></programme>'
    . '</tv>' . "\n";

final class EpgTestFailure extends RuntimeException
{
}

$GLOBALS['epg_tests'] = [];
$GLOBALS['epg_passed'] = 0;
$GLOBALS['epg_failed'] = 0;

function epgTest(string $name, callable $body): void
{
    $GLOBALS['epg_tests'][] = [$name, $body];
}

function epgFail(string $message): never
{
    throw new EpgTestFailure($message);
}

function epgCheck(bool $condition, string $message): void
{
    if (!$condition) {
        epgFail($message);
    }
}

function epgSame(mixed $expected, mixed $actual, string $message): void
{
    if ($expected !== $actual) {
        epgFail($message . ' | expected=' . epgBrief($expected) . ' actual=' . epgBrief($actual));
    }
}

function epgBrief(mixed $value): string
{
    if (is_string($value)) {
        return var_export(strlen($value) > 200 ? substr($value, 0, 197) . '...' : $value, true);
    }
    $encoded = json_encode($value, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    return is_string($encoded) ? $encoded : gettype($value);
}

function epgFreePort(): int
{
    $socket = @stream_socket_server('tcp://127.0.0.1:0', $errno, $error);
    if ($socket === false) {
        epgFail('cannot allocate a loopback port: ' . (string) $error);
    }
    $name = stream_socket_get_name($socket, false);
    fclose($socket);
    if (!is_string($name) || !str_contains($name, ':')) {
        epgFail('cannot read the allocated loopback port');
    }
    return (int) substr($name, strrpos($name, ':') + 1);
}

/**
 * @param array<int, string> $command
 * @param array<string, string>|null $extraEnv
 * @return array{process: resource, stdout: string, stderr: string}
 */
function epgStartProcess(array $command, string $cwd, ?array $extraEnv = null): array
{
    $environment = getenv();
    if (!is_array($environment)) {
        $environment = [];
    }
    if ($extraEnv !== null) {
        $environment = array_merge($environment, $extraEnv);
    }
    $tag = bin2hex(random_bytes(4));
    $stdout = sys_get_temp_dir() . '/epg-test-' . $tag . '.out';
    $stderr = sys_get_temp_dir() . '/epg-test-' . $tag . '.err';
    @unlink($stdout);
    @unlink($stderr);
    $descriptors = [
        0 => ['pipe', 'r'],
        1 => ['file', $stdout, 'a'],
        2 => ['file', $stderr, 'a'],
    ];
    $process = @proc_open($command, $descriptors, $pipes, $cwd, $environment);
    if (!is_resource($process)) {
        epgFail('proc_open() failed for: ' . implode(' ', $command));
    }
    if (isset($pipes[0]) && is_resource($pipes[0])) {
        fclose($pipes[0]);
    }
    return ['process' => $process, 'stdout' => $stdout, 'stderr' => $stderr];
}

/** @param array{process: resource, stdout: string, stderr: string} $process */
function epgStopProcess(array $process): void
{
    $handle = $process['process'];
    if (is_resource($handle)) {
        @proc_terminate($handle);
        $deadline = microtime(true) + 5.0;
        while (microtime(true) < $deadline) {
            $status = @proc_get_status($handle);
            if (!is_array($status) || !($status['running'] ?? false)) {
                break;
            }
            usleep(100000);
        }
        @proc_close($handle);
    }
    foreach ([$process['stdout'], $process['stderr']] as $file) {
        if (is_file($file)) {
            @unlink($file);
        }
    }
}

/**
 * Wait for a worker process to finish normally (no terminate), returning its
 * exit code. Used by the concurrency tests so the worker can write its result.
 *
 * @param array{process: resource, stdout: string, stderr: string} $worker
 */
function epgWaitProcess(array $worker, float $timeoutSeconds = 10.0): int
{
    $handle = $worker['process'];
    $deadline = microtime(true) + $timeoutSeconds;
    $status = null;
    do {
        $status = @proc_get_status($handle);
        if (!is_array($status) || !($status['running'] ?? false)) {
            break;
        }
        usleep(50000);
    } while (microtime(true) < $deadline);

    $running = is_array($status) && ($status['running'] ?? false);
    if ($running) {
        epgStopProcess($worker);
        epgFail('worker process did not finish in time');
    }
    $exitCode = is_array($status) ? (int) ($status['exitcode'] ?? -1) : -1;
    @proc_close($handle);
    foreach ([$worker['stdout'], $worker['stderr']] as $file) {
        if (is_file($file)) {
            @unlink($file);
        }
    }
    return $exitCode;
}

function epgWaitForPort(int $port, float $timeoutSeconds = 10.0): void
{
    $deadline = microtime(true) + $timeoutSeconds;
    do {
        $socket = @fsockopen('127.0.0.1', $port, $errno, $error, 0.2);
        if (is_resource($socket)) {
            fclose($socket);
            return;
        }
        usleep(100000);
    } while (microtime(true) < $deadline);
    epgFail('server did not open port ' . $port . ' in time');
}

/**
 * @return array{status: int, body: string, headers: array<string, string>, error: string}
 */
function epgHttp(string $url): array
{
    $context = stream_context_create([
        'http' => [
            'method' => 'GET',
            'timeout' => 20,
            'ignore_errors' => true,
            'header' => "Accept: */*\r\nConnection: close\r\n",
        ],
    ]);
    $body = @file_get_contents($url, false, $context);
    $rawHeaders = $http_response_header ?? [];
    $status = 0;
    $headers = [];
    foreach ($rawHeaders as $line) {
        if ($status === 0 && preg_match('#^HTTP/\S+\s+(\d{3})#', $line, $matches) === 1) {
            $status = (int) $matches[1];
            continue;
        }
        $colon = strpos($line, ':');
        if ($colon !== false) {
            $name = strtolower(trim(substr($line, 0, $colon)));
            $value = trim(substr($line, $colon + 1));
            if ($name !== '') {
                $headers[$name] = $value;
            }
        }
    }
    return [
        'status' => $status,
        'body' => is_string($body) ? $body : '',
        'headers' => $headers,
        'error' => is_string($body) ? '' : (error_get_last()['message'] ?? 'request failed'),
    ];
}

/**
 * @param array{status: int, body: string, headers: array<string, string>, error: string} $response
 */
function epgHeader(array $response, string $name): ?string
{
    return $response['headers'][strtolower($name)] ?? null;
}

function epgWaitForHttp(string $url, float $timeoutSeconds = 8.0): array
{
    $deadline = microtime(true) + $timeoutSeconds;
    $last = null;
    do {
        $response = epgHttp($url);
        $last = $response;
        if ($response['status'] === 200) {
            return $response;
        }
        usleep(100000);
    } while (microtime(true) < $deadline);
    epgFail('HTTP endpoint did not become ready: ' . $url . ' (last status ' . ($last['status'] ?? 0) . ')');
}

function epgSetEnv(string $name, ?string $value): void
{
    if ($value === null) {
        putenv($name);
        unset($_ENV[$name]);
    } else {
        putenv($name . '=' . $value);
        $_ENV[$name] = $value;
    }
}

/** @param array<int, string> $names @return array<string, string|null> */
function epgSaveEnv(array $names): array
{
    $saved = [];
    foreach ($names as $name) {
        $value = getenv($name);
        $saved[$name] = $value === false ? null : $value;
    }
    return $saved;
}

/** @param array<string, string|null> $saved */
function epgRestoreEnv(array $saved): void
{
    foreach ($saved as $name => $value) {
        epgSetEnv($name, $value);
    }
}

function epgRemoveTree(string $path): void
{
    if (!is_dir($path)) {
        return;
    }
    $entries = @scandir($path) ?: [];
    foreach ($entries as $entry) {
        if ($entry === '.' || $entry === '..') {
            continue;
        }
        $child = rtrim($path, '/\\') . DIRECTORY_SEPARATOR . $entry;
        if (is_dir($child)) {
            epgRemoveTree($child);
        } else {
            @unlink($child);
        }
    }
    @rmdir($path);
}

// ---------------------------------------------------------------------------
// Local upstream fixture server helpers
// ---------------------------------------------------------------------------

function epgUpstreamWrite(string $docroot, string $mode, float $delaySeconds = 0.0): void
{
    @file_put_contents($docroot . '/mode.txt', $mode);
    @file_put_contents($docroot . '/delay.txt', (string) $delaySeconds);
}

function epgUpstreamReset(string $docroot): void
{
    epgUpstreamWrite($docroot, 'ok', 0.0);
    @file_put_contents($docroot . '/hits.txt', '0');
}

function epgUpstreamHits(string $docroot): int
{
    return (int) trim((string) @file_get_contents($docroot . '/hits.txt'));
}

function epgUpstreamWaitHits(string $docroot, int $minimum, float $timeoutSeconds = 6.0): void
{
    $deadline = microtime(true) + $timeoutSeconds;
    do {
        if (epgUpstreamHits($docroot) >= $minimum) {
            return;
        }
        usleep(50000);
    } while (microtime(true) < $deadline);
    epgFail('upstream was not hit ' . $minimum . ' time(s) in time (hits=' . epgUpstreamHits($docroot) . ')');
}

/** @return array{0: string, 1: string} worker script path, result file path */
function epgWriteWorker(string $tmpRoot, string $serverRoot): array
{
    $worker = $tmpRoot . '/epg_worker.php';
    $script = <<<'PHP'
<?php
declare(strict_types=1);
require $argv[1] . '/src/bootstrap.php';

use XtreamCompat\Config;
use XtreamCompat\EpgProxy;
use XtreamCompat\Fixtures;

$serverRoot = $argv[1];
$resultFile = $argv[2];
$proxy = new EpgProxy(new Config(), new Fixtures($serverRoot . '/fixtures/panel.json'));
$document = $proxy->document('demo');
file_put_contents($resultFile, json_encode([
    'state' => $document->state,
    'error' => $document->error,
    'fetched_at' => $document->fetchedAt,
], JSON_THROW_ON_ERROR));
PHP;
    file_put_contents($worker, $script);
    return [$worker, $tmpRoot . '/epg_worker_result.json'];
}

// ---------------------------------------------------------------------------
// Global environment / harness
// ---------------------------------------------------------------------------

$serverRoot = dirname(__DIR__);
$tmpRoot = sys_get_temp_dir() . '/epg-proxy-tests-' . bin2hex(random_bytes(5));
$upstreamDocroot = $tmpRoot . '/upstream';
@mkdir($upstreamDocroot, 0775, true);

file_put_contents($upstreamDocroot . '/xmltv.xml', EPG_VALID_XMLTV);
file_put_contents($upstreamDocroot . '/mode.txt', 'ok');
file_put_contents($upstreamDocroot . '/delay.txt', '0');
file_put_contents($upstreamDocroot . '/hits.txt', '0');
$upstreamScript = <<<'PHP'
<?php
$dir = __DIR__;
$hitFile = $dir . '/hits.txt';
$fp = @fopen($hitFile, 'c+');
if (is_resource($fp)) {
    @flock($fp, LOCK_EX);
    $current = (int) trim((string) stream_get_contents($fp));
    ftruncate($fp, 0);
    rewind($fp);
    fwrite($fp, (string) ($current + 1));
    fflush($fp);
    @flock($fp, LOCK_UN);
    fclose($fp);
}
$mode = trim((string) @file_get_contents($dir . '/mode.txt'));
if ($mode === '') { $mode = 'ok'; }
$delay = (float) trim((string) @file_get_contents($dir . '/delay.txt'));
if ($delay > 0) { usleep((int) round($delay * 1000000)); }

header('Content-Type: text/xml; charset=utf-8');
switch ($mode) {
    case '500':
        http_response_code(500);
        echo 'upstream 500';
        break;
    case '404':
        http_response_code(404);
        echo 'upstream 404';
        break;
    case 'malformed':
        echo '<?xml version="1.0"?><tv><channel id="broken">';
        break;
    case 'empty':
        echo '<?xml version="1.0"?><tv></tv>';
        break;
    default:
        readfile($dir . '/xmltv.xml');
        break;
}
PHP;
file_put_contents($upstreamDocroot . '/xmltv.php', $upstreamScript);

$upstreamPort = epgFreePort();
$upstream = epgStartProcess(
    [PHP_BINARY, '-d', 'display_errors=0', '-d', 'log_errors=0', '-S', '127.0.0.1:' . $upstreamPort, '-t', $upstreamDocroot],
    $upstreamDocroot
);
$upstreamUrl = 'http://127.0.0.1:' . $upstreamPort . '/xmltv.php?username=' . EPG_USER
    . '&password=' . EPG_PASS . '&token=fixture-secret-token';
$GLOBALS['upstream_docroot'] = $upstreamDocroot;
$GLOBALS['upstream_url'] = $upstreamUrl;
$GLOBALS['tmp_root'] = $tmpRoot;
$GLOBALS['server_root'] = $serverRoot;

$envNames = [
    'XTREAM_EPG_URL', 'XTREAM_EPG_CACHE_DIR', 'XTREAM_EPG_CACHE_TTL', 'XTREAM_EPG_STALE_MODE',
    'XTREAM_EPG_STALE_MAX_AGE', 'XTREAM_EPG_LOCK_WAIT_MS', 'XTREAM_EPG_TIMEOUT',
    'XTREAM_EPG_MAX_BYTES', 'XTREAM_EPG_INSECURE', 'XTREAM_EPG_USER_AGENT',
    'XTREAM_CACHE_DIR', 'XTREAM_FIXTURES', 'XTREAM_XMLTV_FIXTURE', 'XTREAM_PUBLIC_URL',
];
$savedEnv = epgSaveEnv($envNames);

function epgResetEnv(string $cacheDir): void
{
    epgSetEnv('XTREAM_EPG_URL', $GLOBALS['upstream_url']);
    epgSetEnv('XTREAM_EPG_CACHE_DIR', $cacheDir);
    epgSetEnv('XTREAM_EPG_CACHE_TTL', '300');
    epgSetEnv('XTREAM_EPG_STALE_MODE', 'off');
    epgSetEnv('XTREAM_EPG_STALE_MAX_AGE', '86400');
    epgSetEnv('XTREAM_EPG_LOCK_WAIT_MS', '1500');
    epgSetEnv('XTREAM_EPG_TIMEOUT', '5');
    epgSetEnv('XTREAM_EPG_MAX_BYTES', '33554432');
    epgSetEnv('XTREAM_EPG_INSECURE', '0');
    epgSetEnv('XTREAM_EPG_USER_AGENT', 'epg-proxy-test/1');
    epgSetEnv('XTREAM_FIXTURES', $GLOBALS['server_root'] . '/fixtures/panel.json');
    epgSetEnv('XTREAM_XMLTV_FIXTURE', $GLOBALS['server_root'] . '/fixtures/xmltv.xml');
    epgSetEnv('XTREAM_PUBLIC_URL', 'http://127.0.0.1:8080');
}

function epgNewProxy(): EpgProxy
{
    return new EpgProxy(
        new Config(),
        new Fixtures($GLOBALS['server_root'] . '/fixtures/panel.json')
    );
}

function epgCacheDir(string $suffix): string
{
    return $GLOBALS['tmp_root'] . '/cache-' . preg_replace('/[^a-z0-9_-]+/', '-', strtolower($suffix));
}

// ---------------------------------------------------------------------------
// Tests
// ---------------------------------------------------------------------------

$exitCode = 2;
$referenceServer = null;
$upstreamServer = $upstream;

try {
    epgWaitForPort($upstreamPort);

    epgTest('fixture mode (no XTREAM_EPG_URL) keeps the t24 offline behaviour', function (): void {
        epgResetEnv(epgCacheDir('fixture'));
        epgSetEnv('XTREAM_EPG_URL', null);
        $document = epgNewProxy()->document('demo');
        epgSame(EpgDocument::STATE_FIXTURE, $document->state, 'state');
        epgCheck(str_contains($document->body, 'synthetic'), 'fixture body must be the synthetic XMLTV');
        epgSame('FIXTURE', $document->headers()['X-EPG-Cache'] ?? null, 'fixture cache header');
    });

    epgTest('remote fetch: miss then fresh hit without refetching upstream', function (): void {
        $cacheDir = epgCacheDir('miss-hit');
        epgResetEnv($cacheDir);
        epgUpstreamReset($GLOBALS['upstream_docroot']);
        $proxy = epgNewProxy();

        $first = $proxy->document('demo');
        epgSame(EpgDocument::STATE_MISS, $first->state, 'first state');
        epgSame(null, $first->error, 'first error');
        epgCheck(str_contains($first->body, '<channel id="test.1">'), 'first body must be the upstream XMLTV');
        epgSame(1, epgUpstreamHits($GLOBALS['upstream_docroot']), 'upstream hits after first fetch');
        epgCheck($first->fetchedAt !== null && $first->fetchedAt > 0, 'first fetched_at');

        $second = $proxy->document('demo');
        epgSame(EpgDocument::STATE_HIT, $second->state, 'second state');
        epgSame(1, epgUpstreamHits($GLOBALS['upstream_docroot']), 'upstream hits after fresh hit');
        epgSame($first->body, $second->body, 'cached body');
        epgSame($first->fetchedAt, $second->fetchedAt, 'cached fetched_at');
        epgSame('HIT', $second->headers()['X-EPG-Cache'] ?? null, 'cache header');
    });

    epgTest('TTL expiry causes a refetch after the configured lifetime', function (): void {
        $cacheDir = epgCacheDir('ttl');
        epgResetEnv($cacheDir);
        epgSetEnv('XTREAM_EPG_CACHE_TTL', '1');
        epgUpstreamReset($GLOBALS['upstream_docroot']);
        $proxy = epgNewProxy();

        epgSame(EpgDocument::STATE_MISS, $proxy->document('demo')->state, 'initial miss');
        epgSame(EpgDocument::STATE_HIT, $proxy->document('demo')->state, 'immediate hit');
        epgSame(1, epgUpstreamHits($GLOBALS['upstream_docroot']), 'hits before expiry');
        usleep(1150000);
        epgSame(EpgDocument::STATE_MISS, $proxy->document('demo')->state, 'miss after TTL expiry');
        epgSame(2, epgUpstreamHits($GLOBALS['upstream_docroot']), 'hits after expiry');
    });

    epgTest('upstream HTTP 500 is an explicit error, never an empty EPG success', function (): void {
        $cacheDir = epgCacheDir('http-500');
        epgResetEnv($cacheDir);
        epgSetEnv('XTREAM_EPG_CACHE_TTL', '0');
        epgUpstreamReset($GLOBALS['upstream_docroot']);
        epgUpstreamWrite($GLOBALS['upstream_docroot'], '500');
        $document = epgNewProxy()->document('demo');
        epgSame(EpgDocument::STATE_ERROR, $document->state, 'state');
        epgSame('upstream_http_5xx', $document->error, 'error code');
        epgSame('upstream_http_5xx', $document->headers()['X-EPG-Error'] ?? null, 'error header');
        epgSame('epg-proxy-error', (simplexml_load_string($document->body) ?: null)?->getName(), 'error document root');
        epgCheck(!str_contains($document->body, '<tv'), 'error document must not look like an empty XMLTV');
        epgCheck(!str_contains($document->body, 'password'), 'error document must not leak credentials');
        epgSame(1, epgUpstreamHits($GLOBALS['upstream_docroot']), 'upstream hits');
    });

    epgTest('upstream HTTP 404 is an explicit client-error state', function (): void {
        $cacheDir = epgCacheDir('http-404');
        epgResetEnv($cacheDir);
        epgSetEnv('XTREAM_EPG_CACHE_TTL', '0');
        epgUpstreamReset($GLOBALS['upstream_docroot']);
        epgUpstreamWrite($GLOBALS['upstream_docroot'], '404');
        $document = epgNewProxy()->document('demo');
        epgSame(EpgDocument::STATE_ERROR, $document->state, 'state');
        epgSame('upstream_http_4xx', $document->error, 'error code');
        epgSame('epg-proxy-error', (simplexml_load_string($document->body) ?: null)?->getName(), 'error document root');
    });

    epgTest('upstream timeout is classified explicitly and bounded', function (): void {
        $cacheDir = epgCacheDir('timeout');
        epgResetEnv($cacheDir);
        epgSetEnv('XTREAM_EPG_CACHE_TTL', '0');
        epgSetEnv('XTREAM_EPG_TIMEOUT', '0.4');
        epgUpstreamReset($GLOBALS['upstream_docroot']);
        epgUpstreamWrite($GLOBALS['upstream_docroot'], 'ok', 1.0);
        $started = microtime(true);
        $document = epgNewProxy()->document('demo');
        $elapsed = microtime(true) - $started;
        epgSame(EpgDocument::STATE_ERROR, $document->state, 'state');
        epgSame('upstream_timeout', $document->error, 'error code');
        epgCheck($elapsed < 1.5, 'timeout must be bounded, elapsed=' . round($elapsed, 2) . 's');
        epgCheck(!str_contains($document->body, '<tv'), 'timeout must not return an empty EPG');
        usleep(900000); // let the slow upstream request finish before the next test
    });

    epgTest('malformed XML is an explicit error and is not cached', function (): void {
        $cacheDir = epgCacheDir('malformed');
        epgResetEnv($cacheDir);
        epgSetEnv('XTREAM_EPG_CACHE_TTL', '0');
        epgUpstreamReset($GLOBALS['upstream_docroot']);
        epgUpstreamWrite($GLOBALS['upstream_docroot'], 'malformed');
        $document = epgNewProxy()->document('demo');
        epgSame(EpgDocument::STATE_ERROR, $document->state, 'state');
        epgSame('malformed_xml', $document->error, 'error code');
        epgSame('epg-proxy-error', (simplexml_load_string($document->body) ?: null)?->getName(), 'error document root');
        $cacheFiles = glob($cacheDir . '/xmltv-*.xml') ?: [];
        epgSame([], $cacheFiles, 'malformed body must not be cached');
        epgUpstreamWrite($GLOBALS['upstream_docroot'], 'ok');
        $after = epgNewProxy()->document('demo');
        epgSame(EpgDocument::STATE_MISS, $after->state, 'valid retry after malformed must be a miss');
    });

    epgTest('well-formed but empty upstream EPG is rejected as explicit error', function (): void {
        $cacheDir = epgCacheDir('empty');
        epgResetEnv($cacheDir);
        epgSetEnv('XTREAM_EPG_CACHE_TTL', '0');
        epgUpstreamReset($GLOBALS['upstream_docroot']);
        epgUpstreamWrite($GLOBALS['upstream_docroot'], 'empty');
        $document = epgNewProxy()->document('demo');
        epgSame(EpgDocument::STATE_ERROR, $document->state, 'state');
        epgSame('empty_response', $document->error, 'error code');
        epgCheck(!str_contains($document->body, '<channel'), 'empty upstream must not be cached/served as success');
    });

    epgTest('oversized upstream response is rejected explicitly', function (): void {
        $cacheDir = epgCacheDir('too-large');
        epgResetEnv($cacheDir);
        epgSetEnv('XTREAM_EPG_CACHE_TTL', '0');
        epgSetEnv('XTREAM_EPG_MAX_BYTES', '60');
        epgUpstreamReset($GLOBALS['upstream_docroot']);
        epgUpstreamWrite($GLOBALS['upstream_docroot'], 'ok');
        $document = epgNewProxy()->document('demo');
        epgSame(EpgDocument::STATE_ERROR, $document->state, 'state');
        epgSame('upstream_too_large', $document->error, 'error code');
    });

    epgTest('stale cache is NOT served when stale policy is off', function (): void {
        $cacheDir = epgCacheDir('stale-off');
        epgResetEnv($cacheDir);
        epgUpstreamReset($GLOBALS['upstream_docroot']);
        epgUpstreamWrite($GLOBALS['upstream_docroot'], 'ok');
        $proxy = epgNewProxy();
        epgSame(EpgDocument::STATE_MISS, $proxy->document('demo')->state, 'populate cache');
        epgSetEnv('XTREAM_EPG_CACHE_TTL', '0');
        epgSetEnv('XTREAM_EPG_STALE_MODE', 'off');
        epgUpstreamWrite($GLOBALS['upstream_docroot'], '500');
        $document = $proxy->document('demo');
        epgSame(EpgDocument::STATE_ERROR, $document->state, 'state');
        epgSame('upstream_http_5xx', $document->error, 'error code');
        epgCheck(!str_contains($document->body, 'stale cache served'), 'stale comment must not be present');
    });

    epgTest('stale cache is served and marked only with stale policy on-error', function (): void {
        $cacheDir = epgCacheDir('stale-on');
        epgResetEnv($cacheDir);
        epgUpstreamReset($GLOBALS['upstream_docroot']);
        epgUpstreamWrite($GLOBALS['upstream_docroot'], 'ok');
        $proxy = epgNewProxy();
        epgSame(EpgDocument::STATE_MISS, $proxy->document('demo')->state, 'populate cache');
        epgSetEnv('XTREAM_EPG_CACHE_TTL', '0');
        epgSetEnv('XTREAM_EPG_STALE_MODE', 'on-error');
        epgSetEnv('XTREAM_EPG_STALE_MAX_AGE', '86400');
        epgUpstreamWrite($GLOBALS['upstream_docroot'], '500');
        $document = $proxy->document('demo');
        epgSame(EpgDocument::STATE_STALE, $document->state, 'state');
        epgSame(null, $document->error, 'stale is not an error state');
        epgSame('upstream_http_5xx', $document->staleReason, 'stale reason');
        epgCheck(str_contains($document->body, 'epg-proxy: stale cache served'), 'stale XML marker');
        epgCheck(str_contains($document->body, '<channel id="test.1">'), 'stale body must still be valid XMLTV');
        epgSame('STALE', $document->headers()['X-EPG-Cache'] ?? null, 'cache header');
        epgSame('1', $document->headers()['X-EPG-Stale'] ?? null, 'stale header');
        epgSame('upstream_http_5xx', $document->headers()['X-EPG-Stale-Reason'] ?? null, 'stale reason header');
        epgCheck((simplexml_load_string($document->body) ?: null) !== null, 'stale body must remain well-formed XML');
    });

    epgTest('cache keys/paths/metadata contain no username, password, URL or host', function (): void {
        $cacheDir = epgCacheDir('no-secrets');
        epgResetEnv($cacheDir);
        epgUpstreamReset($GLOBALS['upstream_docroot']);
        epgUpstreamWrite($GLOBALS['upstream_docroot'], 'ok');
        $document = epgNewProxy()->document('demo');
        epgSame(EpgDocument::STATE_MISS, $document->state, 'miss must populate the cache');
        $files = [];
        if (is_dir($cacheDir)) {
            $iterator = new RecursiveIteratorIterator(new RecursiveDirectoryIterator($cacheDir, FilesystemIterator::SKIP_DOTS));
            foreach ($iterator as $file) {
                if ($file instanceof SplFileInfo && $file->isFile()) {
                    $files[] = $file->getPathname();
                }
            }
        }
        epgCheck($files !== [], 'cache files must exist');
        $needles = [EPG_USER, EPG_PASS, 'password', 'username', 'token', '127.0.0.1', 'fixture-secret-token'];
        foreach ($files as $file) {
            $base = basename($file);
            epgCheck(
                preg_match('/^(xmltv-[a-f0-9]{40}\.(xml|meta\.json)|epg-user-[a-f0-9]{64}\.lock)$/', $base) === 1,
                'cache file must use a hashed name, got ' . $base
            );
            $contents = (string) @file_get_contents($file);
            foreach ($needles as $needle) {
                epgCheck(!str_contains($base, $needle), 'cache file name must not contain ' . $needle);
                epgCheck(!str_contains($contents, $needle), 'cache file contents must not contain ' . $needle);
            }
        }
        foreach ($files as $file) {
            if (!str_ends_with($file, '.meta.json')) {
                continue;
            }
            $meta = json_decode((string) file_get_contents($file), true, 64, JSON_THROW_ON_ERROR);
            epgCheck(is_array($meta), 'metadata must be JSON');
            foreach (['schema', 'key', 'fetched_at', 'expires_at', 'bytes', 'sha256'] as $key) {
                epgCheck(array_key_exists($key, $meta), 'metadata missing ' . $key);
            }
            epgCheck(!array_key_exists('url', $meta), 'metadata must not store the upstream URL');
            epgCheck(!array_key_exists('username', $meta), 'metadata must not store the username');
        }
    });

    epgTest('per-user concurrency: second request returns explicit busy, upstream hit once', function (): void {
        $cacheDir = epgCacheDir('concurrency-busy');
        epgResetEnv($cacheDir);
        epgSetEnv('XTREAM_EPG_LOCK_WAIT_MS', '150');
        epgUpstreamReset($GLOBALS['upstream_docroot']);
        epgUpstreamWrite($GLOBALS['upstream_docroot'], 'ok', 1.2);
        [$worker, $resultFile] = epgWriteWorker($GLOBALS['tmp_root'], $GLOBALS['server_root']);
        @unlink($resultFile);
        $workerProcess = null;

        try {
            $workerProcess = epgStartProcess(
                [PHP_BINARY, $worker, $GLOBALS['server_root'], $resultFile],
                $GLOBALS['server_root']
            );
            epgUpstreamWaitHits($GLOBALS['upstream_docroot'], 1);
            $second = epgNewProxy()->document('demo');
            epgSame(EpgDocument::STATE_ERROR, $second->state, 'second state');
            epgSame('busy', $second->error, 'second error');
            epgSame(1, epgUpstreamHits($GLOBALS['upstream_docroot']), 'upstream must be hit once, not twice');
            $workerExit = epgWaitProcess($workerProcess);
            $workerProcess = null;
            epgSame(0, $workerExit, 'worker exit code');
            $workerResult = json_decode((string) file_get_contents($resultFile), true, 64, JSON_THROW_ON_ERROR);
            epgSame(EpgDocument::STATE_MISS, $workerResult['state'] ?? null, 'worker state');
            $after = epgNewProxy()->document('demo');
            epgSame(EpgDocument::STATE_HIT, $after->state, 'after worker: hit');
            epgSame(1, epgUpstreamHits($GLOBALS['upstream_docroot']), 'upstream hits after serialized requests');
        } finally {
            if ($workerProcess !== null) {
                epgStopProcess($workerProcess);
            }
            @unlink($resultFile);
        }
    });

    epgTest('per-user concurrency: long-wait request serializes and then hits the cache', function (): void {
        $cacheDir = epgCacheDir('concurrency-serialize');
        epgResetEnv($cacheDir);
        epgSetEnv('XTREAM_EPG_LOCK_WAIT_MS', '4000');
        epgUpstreamReset($GLOBALS['upstream_docroot']);
        epgUpstreamWrite($GLOBALS['upstream_docroot'], 'ok', 0.9);
        [$worker, $resultFile] = epgWriteWorker($GLOBALS['tmp_root'], $GLOBALS['server_root']);
        @unlink($resultFile);
        $workerProcess = null;

        try {
            $workerProcess = epgStartProcess(
                [PHP_BINARY, $worker, $GLOBALS['server_root'], $resultFile],
                $GLOBALS['server_root']
            );
            epgUpstreamWaitHits($GLOBALS['upstream_docroot'], 1);
            $second = epgNewProxy()->document('demo');
            epgSame(EpgDocument::STATE_HIT, $second->state, 'second state after serialized wait');
            epgSame(1, epgUpstreamHits($GLOBALS['upstream_docroot']), 'upstream must be hit once');
            $workerExit = epgWaitProcess($workerProcess);
            $workerProcess = null;
            epgSame(0, $workerExit, 'worker exit code');
            $workerResult = json_decode((string) file_get_contents($resultFile), true, 64, JSON_THROW_ON_ERROR);
            epgSame(EpgDocument::STATE_MISS, $workerResult['state'] ?? null, 'worker state');
        } finally {
            if ($workerProcess !== null) {
                epgStopProcess($workerProcess);
            }
            @unlink($resultFile);
        }
    });

    epgTest('xmltv.php wiring: MISS/HIT, explicit error document, t24 auth-failure body', function () use (&$referenceServer): void {
        $cacheDir = epgCacheDir('wiring');
        epgResetEnv($cacheDir);
        epgUpstreamReset($GLOBALS['upstream_docroot']);
        epgUpstreamWrite($GLOBALS['upstream_docroot'], 'ok');

        $port = epgFreePort();
        $publicBase = 'http://127.0.0.1:' . $port;
        $env = [
            'XTREAM_EPG_URL' => $GLOBALS['upstream_url'],
            'XTREAM_EPG_CACHE_DIR' => $cacheDir,
            'XTREAM_EPG_CACHE_TTL' => '300',
            'XTREAM_EPG_STALE_MODE' => 'off',
            'XTREAM_EPG_TIMEOUT' => '5',
            'XTREAM_EPG_LOCK_WAIT_MS' => '1500',
            'XTREAM_FIXTURES' => $GLOBALS['server_root'] . '/fixtures/panel.json',
            'XTREAM_XMLTV_FIXTURE' => $GLOBALS['server_root'] . '/fixtures/xmltv.xml',
            'XTREAM_PUBLIC_URL' => $publicBase,
        ];
        $referenceServer = epgStartProcess(
            [PHP_BINARY, '-d', 'display_errors=0', '-d', 'log_errors=0', '-S', '127.0.0.1:' . $port, '-t', $GLOBALS['server_root'] . '/public'],
            $GLOBALS['server_root'],
            $env
        );
        epgWaitForPort($port);
        $login = epgWaitForHttp($publicBase . '/player_api.php?username=' . EPG_USER . '&password=' . EPG_PASS);
        epgSame(200, $login['status'], 'reference server login');

        $first = epgHttp($publicBase . '/xmltv.php?username=' . EPG_USER . '&password=' . EPG_PASS);
        epgSame(200, $first['status'], 'first xmltv status');
        epgSame('MISS', epgHeader($first, 'X-EPG-Cache'), 'first cache header');
        epgCheck(str_contains($first['body'], '<channel id="test.1">'), 'first body must be the upstream XMLTV');
        epgCheck(epgHeader($first, 'X-EPG-Fetched-At') !== null, 'first fetched-at header');
        epgSame(1, epgUpstreamHits($GLOBALS['upstream_docroot']), 'upstream hits after first xmltv');

        $second = epgHttp($publicBase . '/xmltv.php?username=' . EPG_USER . '&password=' . EPG_PASS);
        epgSame(200, $second['status'], 'second xmltv status');
        epgSame('HIT', epgHeader($second, 'X-EPG-Cache'), 'second cache header');
        epgSame($first['body'], $second['body'], 'cached body served');
        epgSame(1, epgUpstreamHits($GLOBALS['upstream_docroot']), 'upstream hits after hit');

        $bad = epgHttp($publicBase . '/xmltv.php?username=' . EPG_USER . '&password=wrong');
        epgSame(200, $bad['status'], 'bad-credential status stays 200');
        epgSame('AUTH_FAILURE', epgHeader($bad, 'X-EPG-Cache'), 'bad-credential cache header');
        $badXml = simplexml_load_string($bad['body']);
        epgSame('tv', $badXml === false ? null : $badXml->getName(), 'bad-credential body is the t24 empty <tv/>');
        epgSame(0, $badXml === false ? -1 : count($badXml->channel), 'bad-credential body exposes no channels');

        epgStopProcess($referenceServer);
        $referenceServer = null;

        // Second server: TTL 0 + upstream 500 -> explicit error document, not <tv/>.
        $errorPort = epgFreePort();
        $errorBase = 'http://127.0.0.1:' . $errorPort;
        $errorEnv = $env;
        $errorEnv['XTREAM_EPG_CACHE_TTL'] = '0';
        $errorEnv['XTREAM_PUBLIC_URL'] = $errorBase;
        epgUpstreamWrite($GLOBALS['upstream_docroot'], '500');
        $referenceServer = epgStartProcess(
            [PHP_BINARY, '-d', 'display_errors=0', '-d', 'log_errors=0', '-S', '127.0.0.1:' . $errorPort, '-t', $GLOBALS['server_root'] . '/public'],
            $GLOBALS['server_root'],
            $errorEnv
        );
        epgWaitForPort($errorPort);
        epgWaitForHttp($errorBase . '/player_api.php?username=' . EPG_USER . '&password=' . EPG_PASS);
        $failure = epgHttp($errorBase . '/xmltv.php?username=' . EPG_USER . '&password=' . EPG_PASS);
        epgSame(200, $failure['status'], 'upstream-failure status stays 200');
        epgSame('ERROR', epgHeader($failure, 'X-EPG-Cache'), 'error cache header');
        epgSame('upstream_http_5xx', epgHeader($failure, 'X-EPG-Error'), 'error header code');
        $failureXml = simplexml_load_string($failure['body']);
        epgSame('epg-proxy-error', $failureXml === false ? null : $failureXml->getName(), 'error document root');
        epgCheck(!str_contains($failure['body'], '<tv'), 'upstream failure must not look like a valid empty EPG');
        epgStopProcess($referenceServer);
        $referenceServer = null;
    });

    // -----------------------------------------------------------------------
    // Run
    // -----------------------------------------------------------------------

    $total = count($GLOBALS['epg_tests']);
    $index = 0;
    echo "TAP version 13\n";
    echo '1..' . $total . "\n";
    foreach ($GLOBALS['epg_tests'] as [$name, $body]) {
        $index++;
        try {
            $body();
            $GLOBALS['epg_passed']++;
            echo 'ok ' . $index . ' - ' . $name . "\n";
        } catch (EpgTestFailure $failure) {
            $GLOBALS['epg_failed']++;
            echo 'not ok ' . $index . ' - ' . $name . "\n";
            foreach (explode("\n", $failure->getMessage()) as $line) {
                echo '  ' . $line . "\n";
            }
        } catch (Throwable $error) {
            $GLOBALS['epg_failed']++;
            echo 'not ok ' . $index . ' - ' . $name . "\n";
            echo '  unexpected ' . get_class($error) . ': ' . $error->getMessage() . "\n";
        }
    }
    echo 'PASS ' . $GLOBALS['epg_passed'] . '/' . $total . "\n";
    $exitCode = $GLOBALS['epg_failed'] > 0 ? 1 : 0;
} catch (Throwable $error) {
    echo 'not ok - suite bootstrap: ' . $error->getMessage() . "\n";
    echo $error->getFile() . ':' . $error->getLine() . "\n";
    $exitCode = 2;
} finally {
    if ($referenceServer !== null) {
        epgStopProcess($referenceServer);
    }
    if ($upstreamServer !== null) {
        epgStopProcess($upstreamServer);
    }
    epgRestoreEnv($savedEnv);
    epgRemoveTree($tmpRoot);
}

exit($exitCode);
