<?php

declare(strict_types=1);

/**
 * Real-panel fixture capture for the Xtream-compatible reference server (t30).
 *
 * Reads the panel base URL, username and password ONLY from the environment:
 *
 *   OTT_XTREAM_URL    e.g. http://panel.example:80   (http or https)
 *   OTT_XTREAM_USER   panel username
 *   OTT_XTREAM_PASS   panel password
 *
 * Optional environment / flags:
 *   XTREAM_CAPTURE_OUT         output directory  (default: server/fixtures/real)
 *   XTREAM_CAPTURE_DELAY_MS    delay between requests, max_connections=1 (default 250)
 *   XTREAM_CAPTURE_TIMEOUT     per-request timeout in seconds (default 30)
 *   XTREAM_CAPTURE_MAX_BYTES   per-response byte cap (default 33554432)
 *   XTREAM_CAPTURE_INSECURE=1  disable TLS verification (only for a self-signed panel)
 *   --out=DIR --delay-ms=N --timeout=N --max-bytes=N --insecure --force --help
 *
 * The tool captures serially (one request at a time, no parallelism) and writes
 * the bodies with credentials/panel host/token values REDACTED under
 * server/fixtures/real/. It never prints a credential, a raw request URL or a
 * response body. A fail-safe scan runs after writing: if any raw value survived
 * redaction, the output directory is removed and the tool exits non-zero.
 *
 * Output:
 *   fixtures/real/panel.json          capture-derived fixture (schema of t24)
 *   fixtures/real/xmltv.xml           redacted XMLTV body
 *   fixtures/real/manifest.json       endpoint, timestamp, status, bytes, sha256
 *   fixtures/real/captures/*.json     redacted JSON bodies
 *   fixtures/real/captures/*.m3u      redacted playlist bodies
 *
 * Exit codes:
 *   0  capture complete
 *   2  blocked (missing env vars) or refusing to overwrite without --force
 *   3  panel/network/auth failure, oversized response, or incomplete login
 *   4  redaction fail-safe triggered (raw value found after writing; output removed)
 *   1  unexpected internal error
 */

const CAPTURE_SCHEMA = 'uhdextreme.xtream-capture/1';
const FIXTURE_SCHEMA = 'uhdextreme.xtream-fixture/1';
const CAPTURE_USER_AGENT = 'UHDXtreme-fixtures-capture/1';
const DEMO_USER = 'demo';
const DEMO_PASS = 'demo';
const DEMO_HOST = '127.0.0.1';
const REDACTED = '<REDACTED>';

final class CaptureAbort extends RuntimeException
{
    public function __construct(public readonly int $exitCode, string $message)
    {
        parent::__construct($message);
    }
}

function captureOut(string $line): void
{
    fwrite(STDOUT, $line . PHP_EOL);
}

function captureErr(string $line): void
{
    fwrite(STDERR, $line . PHP_EOL);
}

function captureEnvInt(string $name, int $default): int
{
    $value = getenv($name);
    if ($value === false || trim($value) === '') {
        return $default;
    }
    return (int) $value;
}

function captureUsage(): void
{
    $lines = [
        'Usage: php app/port/server/tools/capture_fixtures.php [options]',
        '',
        'Panel credentials (never printed, never committed):',
        '  OTT_XTREAM_URL   http(s)://panel-host[:port]',
        '  OTT_XTREAM_USER  panel username',
        '  OTT_XTREAM_PASS  panel password',
        '',
        'Options:',
        '  --out=DIR            output directory (default server/fixtures/real)',
        '  --delay-ms=N         delay between serial requests (default 250)',
        '  --timeout=N          per-request timeout seconds (default 30)',
        '  --max-bytes=N        per-response byte cap (default 33554432)',
        '  --insecure           disable TLS verification (self-signed panels only)',
        '  --force              overwrite an existing non-empty output directory',
        '  --self-test          run the redaction self-test only (no network, no credentials)',
        '  --help               show this help',
    ];
    captureOut(implode(PHP_EOL, $lines));
}

/** @return array<string, mixed> */
function captureParseOptions(array $argv): array
{
    $options = [
        'help' => false,
        'self_test' => false,
        'force' => false,
        'insecure' => false,
        'out' => null,
        'delay_ms' => null,
        'timeout' => null,
        'max_bytes' => null,
    ];
    foreach (array_slice($argv, 1) as $argument) {
        if ($argument === '--help' || $argument === '-h') {
            $options['help'] = true;
        } elseif ($argument === '--self-test') {
            $options['self_test'] = true;
        } elseif ($argument === '--force') {
            $options['force'] = true;
        } elseif ($argument === '--insecure') {
            $options['insecure'] = true;
        } elseif (str_starts_with($argument, '--out=')) {
            $options['out'] = substr($argument, strlen('--out='));
        } elseif (str_starts_with($argument, '--delay-ms=')) {
            $options['delay_ms'] = (int) substr($argument, strlen('--delay-ms='));
        } elseif (str_starts_with($argument, '--timeout=')) {
            $options['timeout'] = (int) substr($argument, strlen('--timeout='));
        } elseif (str_starts_with($argument, '--max-bytes=')) {
            $options['max_bytes'] = (int) substr($argument, strlen('--max-bytes='));
        } else {
            throw new CaptureAbort(2, 'Unknown option: ' . $argument);
        }
    }
    return $options;
}

/**
 * @return array<string, mixed>
 */
function captureConfig(array $options): array
{
    $serverRoot = dirname(__DIR__);
    $missing = [];
    $url = getenv('OTT_XTREAM_URL');
    $user = getenv('OTT_XTREAM_USER');
    $pass = getenv('OTT_XTREAM_PASS');
    if ($url === false || trim($url) === '') {
        $missing[] = 'OTT_XTREAM_URL';
    }
    if ($user === false || $user === '') {
        $missing[] = 'OTT_XTREAM_USER';
    }
    if ($pass === false || $pass === '') {
        $missing[] = 'OTT_XTREAM_PASS';
    }

    if ($missing !== []) {
        $blocked = [
            'BLOCKED: real-panel capture needs credentials in the environment (values are never printed or committed).',
            '  missing: ' . implode(', ', $missing),
            '',
            '  set them, then run the exact command:',
            "    \$env:OTT_XTREAM_URL='http://<panel-host>:<port>'",
            "    \$env:OTT_XTREAM_USER='<panel-user>'",
            "    \$env:OTT_XTREAM_PASS='<panel-pass>'",
            '    php app/port/server/tools/capture_fixtures.php',
            '',
            '  optional: --out=<dir> --delay-ms=<ms> --timeout=<s> --max-bytes=<n> --insecure --force',
        ];
        throw new CaptureAbort(2, implode(PHP_EOL, $blocked));
    }

    $url = rtrim(trim((string) $url), '/');
    $parts = parse_url($url);
    if (
        $parts === false
        || !isset($parts['scheme'], $parts['host'])
        || !in_array(strtolower((string) $parts['scheme']), ['http', 'https'], true)
    ) {
        throw new CaptureAbort(2, 'OTT_XTREAM_URL must be an absolute http(s) URL (value not printed).');
    }

    $delayMs = $options['delay_ms'] ?? captureEnvInt('XTREAM_CAPTURE_DELAY_MS', 250);
    $timeout = $options['timeout'] ?? captureEnvInt('XTREAM_CAPTURE_TIMEOUT', 30);
    $maxBytes = $options['max_bytes'] ?? captureEnvInt('XTREAM_CAPTURE_MAX_BYTES', 33554432);
    $insecure = (bool) $options['insecure'] || getenv('XTREAM_CAPTURE_INSECURE') === '1';
    $out = $options['out'] ?? (getenv('XTREAM_CAPTURE_OUT') ?: $serverRoot . '/fixtures/real');

    if (!str_starts_with($out, '/') && !preg_match('#^[A-Za-z]:[\\\\/]#', $out)) {
        // Relative CLI/env paths resolve against the current directory.
        $out = rtrim((string) getcwd(), '/\\') . '/' . ltrim($out, './\\');
    }

    return [
        'server_root' => $serverRoot,
        'base' => $url,
        'user' => (string) $user,
        'pass' => (string) $pass,
        'out' => rtrim($out, '/\\'),
        'delay_ms' => max(0, $delayMs),
        'timeout' => max(1, $timeout),
        'max_bytes' => max(1024, $maxBytes),
        'insecure' => $insecure,
        'force' => (bool) $options['force'],
    ];
}

/**
 * Redaction map and the public (redacted) base URL.
 *
 * @return array{map: array<string, string>, needles: array<int, string>, public_base: string, scheme: string, port: int}
 */
function captureRedactor(array $config): array
{
    $parts = parse_url((string) $config['base']);
    $scheme = strtolower((string) ($parts['scheme'] ?? 'http'));
    $host = (string) ($parts['host'] ?? '');
    $port = (int) ($parts['port'] ?? ($scheme === 'https' ? 443 : 80));
    $hasExplicitPort = isset($parts['port']);
    $origin = $scheme . '://' . $host . ($hasExplicitPort ? ':' . $port : '');

    $map = [];
    $add = static function (string $needle, string $replacement) use (&$map): void {
        if ($needle !== '' && $needle !== $replacement) {
            $map[$needle] = $replacement;
        }
    };
    // Passwords first (longest variants first), then usernames, then host/origin.
    foreach ([$config['pass'], rawurlencode((string) $config['pass']), urlencode((string) $config['pass'])] as $value) {
        $add((string) $value, DEMO_PASS);
    }
    foreach ([$config['user'], rawurlencode((string) $config['user']), urlencode((string) $config['user'])] as $value) {
        $add((string) $value, DEMO_USER);
    }
    $publicOrigin = $scheme . '://' . DEMO_HOST . ($hasExplicitPort ? ':' . $port : '');
    $add($origin, $publicOrigin);
    $add($host, DEMO_HOST);
    // Longest keys first so an origin is replaced before its bare host.
    uksort($map, static fn (string $a, string $b): int => strlen($b) <=> strlen($a));

    $needles = [];
    foreach ([$config['pass'], $config['user']] as $raw) {
        $raw = (string) $raw;
        if ($raw !== '' && $raw !== DEMO_PASS && $raw !== DEMO_USER) {
            $needles[$raw] = $raw;
        }
    }
    if ($host !== DEMO_HOST) {
        $needles[$host] = $host;
        $needles[$origin] = $origin;
    }

    return [
        'map' => $map,
        'needles' => array_values($needles),
        'public_base' => $publicOrigin,
        'scheme' => $scheme,
        'port' => $port,
    ];
}

/**
 * @param array<string, string> $map
 * @return array{text: string, count: int}
 */
function captureRedact(string $text, array $map): array
{
    $count = 0;
    foreach ($map as $needle => $replacement) {
        $text = str_replace($needle, $replacement, $text, $replaced);
        $count += $replaced;
    }
    // Any other credential-like query value (token/api key/auth) is redacted too.
    $text = preg_replace_callback(
        '/([?&](?:token|access_token|api_key|apikey|auth|key)=)([^&\s"\'<>]+)/i',
        static function (array $match): string {
            return $match[1] . REDACTED;
        },
        $text
    ) ?? $text;
    return ['text' => $text, 'count' => $count];
}

/**
 * One serial HTTP GET with a size cap and one retry for transient failures.
 *
 * @return array{status: int, content_type: string, body: string, error: string, too_big: bool}
 */
function captureHttpGet(string $url, array $config): array
{
    for ($attempt = 1; $attempt <= 2; $attempt++) {
        $body = '';
        $tooBig = false;
        $handle = curl_init();
        if ($handle === false) {
            return ['status' => 0, 'content_type' => '', 'body' => '', 'error' => 'curl_init failed', 'too_big' => false];
        }
        $maxBytes = (int) $config['max_bytes'];
        curl_setopt_array($handle, [
            CURLOPT_URL => $url,
            CURLOPT_RETURNTRANSFER => false,
            CURLOPT_FOLLOWLOCATION => false,
            CURLOPT_MAXREDIRS => 0,
            CURLOPT_CONNECTTIMEOUT => min(15, (int) $config['timeout']),
            CURLOPT_TIMEOUT => (int) $config['timeout'],
            CURLOPT_SSL_VERIFYPEER => !$config['insecure'],
            CURLOPT_SSL_VERIFYHOST => $config['insecure'] ? 0 : 2,
            CURLOPT_USERAGENT => CAPTURE_USER_AGENT,
            CURLOPT_ENCODING => '',
            CURLOPT_NOSIGNAL => true,
            CURLOPT_HTTPHEADER => ['Accept: */*', 'Cache-Control: no-cache'],
            CURLOPT_WRITEFUNCTION => static function ($curl, string $chunk) use (&$body, &$tooBig, $maxBytes): int {
                if (strlen($body) + strlen($chunk) > $maxBytes) {
                    $tooBig = true;
                    return 0;
                }
                $body .= $chunk;
                return strlen($chunk);
            },
        ]);
        @curl_exec($handle);
        $status = (int) curl_getinfo($handle, CURLINFO_RESPONSE_CODE);
        $contentType = (string) (curl_getinfo($handle, CURLINFO_CONTENT_TYPE) ?? '');
        $error = $tooBig ? 'response exceeded --max-bytes' : (string) curl_error($handle);
        curl_close($handle);

        $transient = $tooBig === false && ($status === 0 || $status >= 500);
        if ($tooBig || !$transient || $attempt === 2) {
            return [
                'status' => $status,
                'content_type' => $contentType,
                'body' => $body,
                'error' => $error,
                'too_big' => $tooBig,
            ];
        }
        usleep(750000);
    }
    return ['status' => 0, 'content_type' => '', 'body' => '', 'error' => 'retry loop exhausted', 'too_big' => false];
}

function captureWriteFile(string $path, string $contents): void
{
    $directory = dirname($path);
    if (!is_dir($directory) && !@mkdir($directory, 0775, true) && !is_dir($directory)) {
        throw new CaptureAbort(3, 'Cannot create directory: ' . $directory);
    }
    $temporary = $path . '.' . bin2hex(random_bytes(6)) . '.tmp';
    if (@file_put_contents($temporary, $contents) === false) {
        throw new CaptureAbort(3, 'Cannot write capture file: ' . $path);
    }
    if (!@rename($temporary, $path)) {
        @unlink($path);
        if (!@rename($temporary, $path)) {
            @unlink($temporary);
            throw new CaptureAbort(3, 'Cannot finalize capture file: ' . $path);
        }
    }
}

function captureSafeId(string $id): string
{
    $safe = preg_replace('/[^A-Za-z0-9._-]+/', '-', $id) ?? '';
    return trim($safe, '.-') === '' ? 'entry' : $safe;
}

function captureFormat(string $endpoint, string $contentType): string
{
    if ($endpoint === 'get.php') {
        return 'm3u';
    }
    if ($endpoint === 'xmltv.php') {
        return 'xml';
    }
    if (str_contains(strtolower($contentType), 'json')) {
        return 'json';
    }
    return 'json';
}

function captureExtension(string $format): string
{
    return match ($format) {
        'm3u' => 'm3u',
        'xml' => 'xml',
        default => 'json',
    };
}

/** @return array<string, mixed>|null */
function captureReadJson(string $file): ?array
{
    if (!is_file($file)) {
        return null;
    }
    $raw = @file_get_contents($file);
    if ($raw === false || trim($raw) === '') {
        return null;
    }
    $decoded = json_decode($raw, true);
    return is_array($decoded) ? $decoded : null;
}

/**
 * Walk every file under $root and fail if any raw credential/panel value survived.
 *
 * @param array<int, string> $needles
 */
function captureVerifyRedaction(string $root, array $needles): void
{
    if ($needles === []) {
        return;
    }
    $iterator = new RecursiveIteratorIterator(
        new RecursiveDirectoryIterator($root, FilesystemIterator::SKIP_DOTS)
    );
    foreach ($iterator as $file) {
        if (!$file instanceof SplFileInfo || !$file->isFile()) {
            continue;
        }
        $contents = @file_get_contents($file->getPathname());
        if (!is_string($contents)) {
            continue;
        }
        foreach ($needles as $needle) {
            if ($needle !== '' && str_contains($contents, $needle)) {
                throw new CaptureAbort(
                    4,
                    'REDACTION FAIL-SAFE: a raw value survived in ' . $file->getPathname()
                    . '. Output directory removed; nothing was kept. (Value not printed.)'
                );
            }
        }
    }
}

function captureRemoveTree(string $path): void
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
            captureRemoveTree($child);
        } else {
            @unlink($child);
        }
    }
    @rmdir($path);
}

/** Absolute, slash-normalized path (works for paths that do not exist yet). */
function captureAbsolutePath(string $path): string
{
    $path = rtrim($path, '/\\');
    $real = realpath($path);
    if ($real !== false) {
        return str_replace('\\', '/', $real);
    }
    $parent = realpath(dirname($path));
    if ($parent !== false) {
        return str_replace('\\', '/', rtrim($parent, '/\\') . '/' . basename($path));
    }
    return str_replace('\\', '/', $path);
}

/**
 * Redaction self-test: no network, no credentials, no files. Proves the
 * mapping replaces the username/password/host/token values and arms the
 * fail-safe needles before the capture ever runs.
 */
function captureRedactionSelfTest(): int
{
    captureOut('== capture redaction self-test (no network, no credentials) ==');
    $config = [
        'base' => 'https://panel.example:8443',
        'user' => 'fixture-user',
        'pass' => 'fixture-pass-123',
    ];
    $redactor = captureRedactor($config);
    $sample = 'https://panel.example:8443/live/fixture-user/fixture-pass-123/1001.ts'
        . '?token=abc123&x=1 user=fixture-user pass=fixture-pass-123 host=panel.example';
    $result = captureRedact($sample, $redactor['map']);
    $clean = $result['text'];

    $cases = [
        [str_contains($clean, '/live/demo/demo/1001.ts'), 'credentials replaced with demo/demo in playback URLs'],
        [str_contains($clean, '127.0.0.1'), 'panel host replaced with 127.0.0.1'],
        [str_contains($clean, 'token=<REDACTED>'), 'token query value redacted'],
        [
            !str_contains($clean, 'fixture-pass-123')
            && !str_contains($clean, 'fixture-user')
            && !str_contains($clean, 'panel.example'),
            'no raw credential or host survives',
        ],
        [$result['count'] >= 3, 'redaction count is reported'],
        [$redactor['needles'] !== [], 'fail-safe needles are armed'],
        [str_starts_with($redactor['public_base'], 'https://127.0.0.1:8443'), 'public base keeps scheme/port and redacts the host'],
    ];

    $failures = 0;
    $index = 0;
    foreach ($cases as [$ok, $label]) {
        $index++;
        if ($ok) {
            captureOut('ok ' . $index . ' - ' . $label);
        } else {
            $failures++;
            captureOut('not ok ' . $index . ' - ' . $label);
        }
    }
    captureOut(($failures === 0 ? 'SELF-TEST PASS ' : 'SELF-TEST FAIL ')
        . ($index - $failures) . '/' . $index);
    return $failures === 0 ? 0 : 1;
}

// ---------------------------------------------------------------------------
// Main
// ---------------------------------------------------------------------------

try {
    $options = captureParseOptions($argv);
    if ($options['help']) {
        captureUsage();
        exit(0);
    }
    if ($options['self_test']) {
        exit(captureRedactionSelfTest());
    }

    $config = captureConfig($options);
    $outDir = $config['out'];

    // Never write captures over the committed synthetic baseline or the server
    // root: real captures belong in fixtures/real (or an explicit outside dir).
    $serverRootNormalized = captureAbsolutePath($config['server_root']);
    $outNormalized = captureAbsolutePath($outDir);
    $syntheticFixtures = $serverRootNormalized . '/fixtures';
    $insideFixtures = str_starts_with($outNormalized . '/', $syntheticFixtures . '/');
    $insideReal = str_starts_with($outNormalized . '/', $syntheticFixtures . '/real/');
    if ($outNormalized === $serverRootNormalized || ($insideFixtures && !$insideReal)) {
        throw new CaptureAbort(
            2,
            'Refusing to write captures over the committed synthetic fixtures or the server root.'
            . ' Use the default fixtures/real directory or an explicit outside path.'
        );
    }

    if (is_dir($outDir)) {
        $existing = @scandir($outDir) ?: [];
        $nonEmpty = array_values(array_diff($existing, ['.', '..', 'README.md']));
        if ($nonEmpty !== [] && !$config['force']) {
            throw new CaptureAbort(
                2,
                'Output directory already has files: ' . $outDir . PHP_EOL
                . '  re-run with --force to replace the previous capture.'
            );
        }
    }

    $redactor = captureRedactor($config);
    $publicBase = $redactor['public_base'];
    $capturedAt = gmdate('c');

    captureOut('== Xtream real-panel capture ==');
    captureOut('public base (redacted): ' . $publicBase);
    captureOut('output                 : ' . $outDir);
    captureOut('serial                 : max_connections=1, delay=' . $config['delay_ms'] . 'ms');
    captureOut('credentials            : from environment (value never printed)');
    captureOut('');

    if (!is_dir($outDir) && !@mkdir($outDir, 0775, true) && !is_dir($outDir)) {
        throw new CaptureAbort(3, 'Cannot create output directory: ' . $outDir);
    }

    $manifest = [
        'schema' => CAPTURE_SCHEMA,
        'captured_at' => $capturedAt,
        'panel' => [
            'input' => 'environment (values not recorded)',
            'public_base' => $publicBase,
            'redacted' => true,
        ],
        'serial' => [
            'max_connections' => 1,
            'parallel_requests' => 0,
            'delay_ms' => $config['delay_ms'],
        ],
        'redaction' => [
            'username' => DEMO_USER,
            'password' => DEMO_PASS,
            'host' => DEMO_HOST,
            'token_values' => REDACTED,
        ],
        'entries' => [],
    ];

    $firstRequestDone = false;
    $capture = function (
        string $id,
        string $endpoint,
        ?string $action,
        array $params = [],
        bool $optional = false
    ) use (&$manifest, &$firstRequestDone, $config, $outDir, $redactor): array {
        if ($firstRequestDone && $config['delay_ms'] > 0) {
            usleep($config['delay_ms'] * 1000);
        }
        $firstRequestDone = true;

        $query = [
            'username' => $config['user'],
            'password' => $config['pass'],
        ];
        if ($action !== null) {
            $query['action'] = $action;
        }
        foreach ($params as $key => $value) {
            $query[$key] = (string) $value;
        }
        $url = $config['base'] . '/' . $endpoint . '?' . http_build_query($query, '', '&', PHP_QUERY_RFC3986);
        $redactedUrl = captureRedact($url, $redactor['map'])['text'];

        $response = captureHttpGet($url, $config);
        $safeError = captureRedact((string) $response['error'], $redactor['map'])['text'];
        $format = captureFormat($endpoint, $response['content_type']);
        $extension = captureExtension($format);
        $bodyFile = $endpoint === 'xmltv.php'
            ? 'xmltv.xml'
            : 'captures/' . captureSafeId($id) . '.' . $extension;

        $entry = [
            'id' => $id,
            'endpoint' => $endpoint,
            'action' => $action,
            'params' => $params,
            'request_url' => $redactedUrl,
            'status' => $response['status'],
            'content_type' => $response['content_type'],
            'captured_at' => gmdate('c'),
            'bytes' => 0,
            'sha256' => '',
            'body_file' => $bodyFile,
            'redactions' => 0,
            'skipped' => false,
            'skip_reason' => '',
        ];

        if ($response['too_big']) {
            throw new CaptureAbort(
                3,
                'Response for ' . $id . ' exceeded --max-bytes (' . $config['max_bytes']
                . '). Re-run with a larger --max-bytes and php -d memory_limit=512M.'
            );
        }

        if ($response['status'] === 200 && $response['body'] !== '') {
            $redactedBody = captureRedact($response['body'], $redactor['map']);
            captureWriteFile($outDir . '/' . $bodyFile, $redactedBody['text']);
            $entry['bytes'] = strlen($redactedBody['text']);
            $entry['sha256'] = hash('sha256', $redactedBody['text']);
            $entry['redactions'] = $redactedBody['count'];
        } else {
            $entry['skipped'] = true;
            $entry['skip_reason'] = $response['status'] === 0
                ? ('network error: ' . ($safeError !== '' ? $safeError : 'unknown'))
                : ('HTTP ' . $response['status']);
            if (!$optional && $response['status'] !== 200) {
                $entry['skip_reason'] .= ' (required endpoint failed)';
            }
        }

        $manifest['entries'][] = $entry;
        return $entry;
    };

    // 1. Login first: every later request depends on valid credentials.
    $loginEntry = $capture('player_api.login', 'player_api.php', null);
    if ($loginEntry['skipped']) {
        throw new CaptureAbort(3, 'Login failed (' . $loginEntry['skip_reason'] . '). Capture aborted; no fixture written.');
    }
    $login = captureReadJson($outDir . '/' . $loginEntry['body_file']);
    $auth = $login['user_info']['auth'] ?? null;
    if (!is_array($login) || ((int) $auth) !== 1 || !isset($login['user_info'], $login['server_info'])) {
        throw new CaptureAbort(3, 'Login response is not an authenticated Xtream payload (auth != 1). Capture aborted.');
    }
    captureOut('login: auth=1 (redacted)');

    // 2. Categories and lists.
    $liveCategoriesEntry = $capture('player_api.get_live_categories', 'player_api.php', 'get_live_categories');
    $liveCategories = captureReadJson($outDir . '/' . $liveCategoriesEntry['body_file']) ?? [];
    $firstLiveCategory = (string) ($liveCategories[0]['category_id'] ?? '');

    $liveStreamsEntry = $capture('player_api.get_live_streams', 'player_api.php', 'get_live_streams');
    $liveStreams = captureReadJson($outDir . '/' . $liveStreamsEntry['body_file']) ?? [];
    $firstLiveStream = (string) ($liveStreams[0]['stream_id'] ?? '');
    $firstLiveCategoryFromStream = (string) ($liveStreams[0]['category_id'] ?? '');
    if ($firstLiveCategory === '') {
        $firstLiveCategory = $firstLiveCategoryFromStream;
    }
    if ($firstLiveCategory !== '') {
        $capture('player_api.get_live_streams.category', 'player_api.php', 'get_live_streams', ['category_id' => $firstLiveCategory]);
    }

    $vodCategoriesEntry = $capture('player_api.get_vod_categories', 'player_api.php', 'get_vod_categories');
    $vodCategories = captureReadJson($outDir . '/' . $vodCategoriesEntry['body_file']) ?? [];
    $firstVodCategory = (string) ($vodCategories[0]['category_id'] ?? '');

    $vodStreamsEntry = $capture('player_api.get_vod_streams', 'player_api.php', 'get_vod_streams');
    $vodStreams = captureReadJson($outDir . '/' . $vodStreamsEntry['body_file']) ?? [];
    $firstVodStream = (string) ($vodStreams[0]['stream_id'] ?? '');
    $firstVodCategoryFromStream = (string) ($vodStreams[0]['category_id'] ?? '');
    if ($firstVodCategory === '') {
        $firstVodCategory = $firstVodCategoryFromStream;
    }
    if ($firstVodCategory !== '') {
        $capture('player_api.get_vod_streams.category', 'player_api.php', 'get_vod_streams', ['category_id' => $firstVodCategory]);
    }

    $seriesCategoriesEntry = $capture('player_api.get_series_categories', 'player_api.php', 'get_series_categories', [], true);
    $seriesCategories = $seriesCategoriesEntry['skipped'] ? [] : (captureReadJson($outDir . '/' . $seriesCategoriesEntry['body_file']) ?? []);

    $seriesEntry = $capture('player_api.get_series', 'player_api.php', 'get_series');
    $series = captureReadJson($outDir . '/' . $seriesEntry['body_file']) ?? [];
    $firstSeriesCategory = (string) ($seriesCategories[0]['category_id'] ?? ($series[0]['category_id'] ?? ''));
    if ($firstSeriesCategory !== '') {
        $capture('player_api.get_series.category', 'player_api.php', 'get_series', ['category_id' => $firstSeriesCategory]);
    }

    // 3. Per-series info is required for the playlist builder to reproduce the
    //    series episode entries of get.php, so capture every series (serial).
    $seriesInfoIds = [];
    foreach ($series as $row) {
        $seriesId = (string) ($row['series_id'] ?? '');
        if ($seriesId !== '') {
            $seriesInfoIds[$seriesId] = $seriesId;
        }
    }
    foreach ($seriesInfoIds as $seriesId) {
        $capture('player_api.get_series_info.' . $seriesId, 'player_api.php', 'get_series_info', ['series_id' => $seriesId]);
    }

    if ($firstVodStream !== '') {
        $capture('player_api.get_vod_info.' . $firstVodStream, 'player_api.php', 'get_vod_info', ['vod_id' => $firstVodStream]);
    }
    if ($firstLiveStream !== '') {
        $capture('player_api.get_short_epg.' . $firstLiveStream, 'player_api.php', 'get_short_epg', ['stream_id' => $firstLiveStream, 'limit' => '10']);
        $capture('player_api.get_simple_data_table.' . $firstLiveStream, 'player_api.php', 'get_simple_data_table', ['stream_id' => $firstLiveStream]);
    }

    // 4. V2 dump, playlists, XMLTV.
    $capture('panel_api.dump', 'panel_api.php', null, [], true);
    $capture('get.m3u_plus.ts', 'get.php', null, ['type' => 'm3u_plus', 'output' => 'ts']);
    $capture('get.m3u_plus.m3u8', 'get.php', null, ['type' => 'm3u_plus', 'output' => 'm3u8']);
    $capture('xmltv', 'xmltv.php', null);

    // 5. Build the capture-derived fixture in the t24 schema.
    $userInfo = $login['user_info'];
    $serverInfo = $login['server_info'];
    $fixture = [
        'schema' => FIXTURE_SCHEMA,
        'synthetic' => false,
        'notice' => 'REAL-PANEL CAPTURE (redacted). Captured at ' . $capturedAt
            . ' from the panel configured in the environment. Not synthetic; do not treat it as a committed baseline.',
        'capture_source' => 'real panel capture at ' . $capturedAt
            . ', public base ' . $publicBase . ' (host and credentials redacted)',
        'redaction' => 'username/password replaced with demo/demo; panel host replaced with 127.0.0.1; '
            . 'token-like query values replaced with <REDACTED>; raw values never written.',
        'captured_at' => $capturedAt,
        'users' => [[
            'username' => DEMO_USER,
            'password' => DEMO_PASS,
            'message' => (string) ($userInfo['message'] ?? ''),
            'status' => (string) ($userInfo['status'] ?? 'Active'),
            'exp_date' => (string) ($userInfo['exp_date'] ?? ''),
            'is_trial' => (string) ($userInfo['is_trial'] ?? '0'),
            'active_cons' => (string) ($userInfo['active_cons'] ?? '0'),
            'created_at' => (string) ($userInfo['created_at'] ?? ''),
            'max_connections' => (string) ($userInfo['max_connections'] ?? '1'),
            'allowed_output_formats' => array_values(array_map(
                'strval',
                is_array($userInfo['allowed_output_formats'] ?? null) ? $userInfo['allowed_output_formats'] : []
            )),
        ]],
        'server' => [
            'url' => DEMO_HOST,
            'port' => (string) ($redactor['port'] ?? 80),
            'https_port' => (string) ($serverInfo['https_port'] ?? '443'),
            'rtmp_port' => (string) ($serverInfo['rtmp_port'] ?? '1935'),
            'server_protocol' => $redactor['scheme'],
            'timezone' => (string) ($serverInfo['timezone'] ?? 'UTC'),
        ],
        'actions' => [],
        'xmltv' => 'xmltv.xml',
    ];

    $actions = [];
    $listActions = [
        'get_live_categories' => 'player_api.get_live_categories',
        'get_live_streams' => 'player_api.get_live_streams',
        'get_vod_categories' => 'player_api.get_vod_categories',
        'get_vod_streams' => 'player_api.get_vod_streams',
        'get_series_categories' => 'player_api.get_series_categories',
        'get_series' => 'player_api.get_series',
    ];
    foreach ($listActions as $action => $entryId) {
        $entry = null;
        foreach ($manifest['entries'] as $candidate) {
            if ($candidate['id'] === $entryId && !$candidate['skipped']) {
                $entry = $candidate;
                break;
            }
        }
        if ($entry !== null) {
            $decoded = captureReadJson($outDir . '/' . $entry['body_file']);
            if ($decoded !== null) {
                $actions[$action] = $decoded;
            }
        }
    }

    $vodInfo = [];
    $seriesInfo = [];
    $shortEpg = [];
    $panelApi = null;
    foreach ($manifest['entries'] as $entry) {
        if ($entry['skipped']) {
            continue;
        }
        if ($entry['action'] === 'get_vod_info') {
            $decoded = captureReadJson($outDir . '/' . $entry['body_file']);
            $id = (string) ($entry['params']['vod_id'] ?? '');
            if ($decoded !== null && $id !== '') {
                $vodInfo[$id] = $decoded;
            }
        } elseif ($entry['action'] === 'get_series_info') {
            $decoded = captureReadJson($outDir . '/' . $entry['body_file']);
            $id = (string) ($entry['params']['series_id'] ?? '');
            if ($decoded !== null && $id !== '') {
                $seriesInfo[$id] = $decoded;
            }
        } elseif ($entry['action'] === 'get_short_epg') {
            $decoded = captureReadJson($outDir . '/' . $entry['body_file']);
            $id = (string) ($entry['params']['stream_id'] ?? '');
            if ($decoded !== null && $id !== '') {
                $shortEpg[$id] = $decoded;
            }
        } elseif ($entry['endpoint'] === 'panel_api.php' && $entry['status'] === 200) {
            $decoded = captureReadJson($outDir . '/' . $entry['body_file']);
            if ($decoded !== null) {
                $panelApi = $decoded;
            }
        }
    }
    if ($vodInfo !== []) {
        $actions['vod_info'] = $vodInfo;
    }
    if ($seriesInfo !== []) {
        $actions['series_info'] = $seriesInfo;
    }
    if ($shortEpg !== []) {
        $actions['short_epg'] = $shortEpg;
    }
    if ($panelApi !== null) {
        $actions['panel_api'] = $panelApi;
    }
    $fixture['actions'] = $actions;

    $xmltvEntry = null;
    foreach ($manifest['entries'] as $entry) {
        if ($entry['endpoint'] === 'xmltv.php') {
            $xmltvEntry = $entry;
            break;
        }
    }
    if ($xmltvEntry === null || $xmltvEntry['skipped']) {
        unset($fixture['xmltv']);
    }

    captureWriteFile(
        $outDir . '/panel.json',
        json_encode($fixture, JSON_PRETTY_PRINT | JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES | JSON_THROW_ON_ERROR) . PHP_EOL
    );

    // Manifest summary and write.
    $capturedCount = 0;
    $skippedCount = 0;
    $redactionsTotal = 0;
    foreach ($manifest['entries'] as $entry) {
        if ($entry['skipped']) {
            $skippedCount++;
        } else {
            $capturedCount++;
        }
        $redactionsTotal += (int) $entry['redactions'];
    }
    $manifest['summary'] = [
        'entries' => count($manifest['entries']),
        'captured' => $capturedCount,
        'skipped' => $skippedCount,
        'redactions_total' => $redactionsTotal,
        'fixture' => 'panel.json',
        'xmltv' => $xmltvEntry !== null && !$xmltvEntry['skipped'] ? 'xmltv.xml' : null,
    ];
    captureWriteFile(
        $outDir . '/manifest.json',
        json_encode($manifest, JSON_PRETTY_PRINT | JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES | JSON_THROW_ON_ERROR) . PHP_EOL
    );

    // Fail-safe: no raw credential/panel value may survive anywhere in the output.
    captureVerifyRedaction($outDir, $redactor['needles']);

    captureOut('');
    captureOut('capture complete');
    captureOut('  entries : ' . count($manifest['entries']) . ' (' . $capturedCount . ' captured, ' . $skippedCount . ' skipped)');
    captureOut('  redacted: ' . $redactionsTotal . ' value replacement(s) before writing');
    captureOut('  fixture : ' . $outDir . '/panel.json');
    captureOut('  manifest: ' . $outDir . '/manifest.json');
    captureOut('  note    : fixtures/real is local-only (git-ignored); the committed synthetic fixtures are unchanged.');
    exit(0);
} catch (CaptureAbort $abort) {
    if ($abort->exitCode === 4 && isset($outDir) && is_string($outDir)) {
        captureRemoveTree($outDir);
    }
    captureErr($abort->getMessage());
    exit($abort->exitCode);
} catch (Throwable $error) {
    captureErr('ERROR: capture failed: ' . $error->getMessage());
    exit(1);
}
