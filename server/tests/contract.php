<?php

declare(strict_types=1);

/**
 * Standalone contract tests for the Xtream-compatible synthetic panel.
 *
 * Run with:
 *     php app/port/server/tests/contract.php
 *     pwsh app/port/server/scripts/test.ps1
 *
 * No Composer, no Docker, no external service: the runner starts the PHP
 * built-in server on a free loopback port with the synthetic fixtures, exercises
 * the real HTTP endpoints, asserts the exact contract (status codes, key sets,
 * value types, XMLTV well-formedness, M3U attribute completeness) and exits
 * non-zero on any mismatch.
 *
 * The expected field lists below are deliberately written as literals instead of
 * importing Contract::* constants: the tests are the oracle, and changing the
 * production contract must fail here until the test is updated on purpose.
 */

require dirname(__DIR__) . '/src/bootstrap.php';

use XtreamCompat\Cache;
use XtreamCompat\Contract;

const FIXTURE_USER = 'demo';
const FIXTURE_PASS = 'demo';

final class ContractFailure extends RuntimeException
{
}

$GLOBALS['contract_tests'] = [];
$GLOBALS['contract_passed'] = 0;
$GLOBALS['contract_failed'] = 0;

function contractTest(string $name, callable $body): void
{
    $GLOBALS['contract_tests'][] = [$name, $body];
}

function failTest(string $message): never
{
    throw new ContractFailure($message);
}

function check(bool $condition, string $message): void
{
    if (!$condition) {
        failTest($message);
    }
}

function brief(mixed $value): string
{
    if (is_string($value)) {
        $shown = strlen($value) > 160 ? substr($value, 0, 157) . '...' : $value;
        return var_export($shown, true);
    }
    $encoded = json_encode($value, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    if (!is_string($encoded)) {
        return gettype($value);
    }
    return strlen($encoded) > 200 ? substr($encoded, 0, 197) . '...' : $encoded;
}

function sameValue(mixed $expected, mixed $actual, string $message): void
{
    if ($expected !== $actual) {
        failTest($message . ' | expected=' . brief($expected) . ' actual=' . brief($actual));
    }
}

/** @param array<int, string> $expected */
function exactKeys(array $row, array $expected, string $label): void
{
    $actualKeys = array_keys($row);
    $expectedKeys = $expected;
    sort($actualKeys);
    sort($expectedKeys);
    if ($actualKeys !== $expectedKeys) {
        failTest(
            $label . ' exact key set mismatch | expected=[' . implode(',', $expectedKeys)
            . '] actual=[' . implode(',', $actualKeys) . ']'
        );
    }
}

function httpGet(string $url): array
{
    $context = stream_context_create([
        'http' => [
            'method' => 'GET',
            'timeout' => 15,
            'ignore_errors' => true,
            'header' => "Accept: */*\r\nConnection: close\r\n",
        ],
    ]);
    $body = @file_get_contents($url, false, $context);
    $headers = $http_response_header ?? [];
    $status = 0;
    $contentType = '';
    foreach ($headers as $line) {
        if ($status === 0 && preg_match('#^HTTP/\S+\s+(\d{3})#', $line, $matches) === 1) {
            $status = (int) $matches[1];
        }
        if ($contentType === '' && stripos($line, 'Content-Type:') === 0) {
            $contentType = trim(substr($line, strlen('Content-Type:')));
        }
    }
    return [
        'status' => $status,
        'body' => is_string($body) ? $body : '',
        'content_type' => $contentType,
        'error' => is_string($body) ? '' : (error_get_last()['message'] ?? 'request failed'),
    ];
}

function assertOk(array $response, string $label): void
{
    if ($response['status'] !== 200) {
        failTest(
            $label . ': expected HTTP 200, got ' . $response['status']
            . ' | body=' . brief($response['body'])
            . ($response['error'] !== '' ? ' | error=' . $response['error'] : '')
        );
    }
}

/** @return array<int|string, mixed> */
function decodeJson(array $response, string $label): array
{
    assertOk($response, $label);
    check(
        str_contains(strtolower($response['content_type']), 'json'),
        $label . ': expected a JSON content type, got ' . brief($response['content_type'])
    );
    try {
        $decoded = json_decode($response['body'], true, 512, JSON_THROW_ON_ERROR);
    } catch (JsonException $error) {
        failTest($label . ': response is not valid JSON (' . $error->getMessage() . ') body=' . brief($response['body']));
    }
    check(is_array($decoded), $label . ': expected a JSON object/array, got ' . gettype($decoded));
    return $decoded;
}

function freeTcpPort(): int
{
    $socket = @stream_socket_server('tcp://127.0.0.1:0', $errno, $error);
    if ($socket === false) {
        failTest('cannot allocate a loopback port for the test server: ' . (string) $error);
    }
    $name = stream_socket_get_name($socket, false);
    fclose($socket);
    if (!is_string($name) || !str_contains($name, ':')) {
        failTest('cannot read the allocated loopback port');
    }
    return (int) substr($name, strrpos($name, ':') + 1);
}

function startServer(int $port, string $serverRoot, string $cacheDir): array
{
    $environment = getenv();
    if (!is_array($environment)) {
        $environment = [];
    }
    $environment['XTREAM_PUBLIC_URL'] = 'http://127.0.0.1:' . $port;
    $environment['XTREAM_FIXTURES'] = $serverRoot . '/fixtures/panel.json';
    $environment['XTREAM_XMLTV_FIXTURE'] = $serverRoot . '/fixtures/xmltv.xml';
    $environment['XTREAM_CACHE_DIR'] = $cacheDir;
    $environment['XTREAM_EPG_CACHE_TTL'] = '0';

    $stdout = sys_get_temp_dir() . '/xtream-contract-' . getmypid() . '.out';
    $stderr = sys_get_temp_dir() . '/xtream-contract-' . getmypid() . '.err';
    @unlink($stdout);
    @unlink($stderr);

    $command = [
        PHP_BINARY,
        '-d', 'display_errors=0',
        '-d', 'log_errors=0',
        '-S', '127.0.0.1:' . $port,
        '-t', $serverRoot . '/public',
    ];
    $descriptors = [
        0 => ['pipe', 'r'],
        1 => ['file', $stdout, 'a'],
        2 => ['file', $stderr, 'a'],
    ];
    $process = @proc_open($command, $descriptors, $pipes, $serverRoot, $environment);
    if (!is_resource($process)) {
        failTest('proc_open() could not start the PHP built-in server');
    }
    if (isset($pipes[0]) && is_resource($pipes[0])) {
        fclose($pipes[0]);
    }

    $probe = 'http://127.0.0.1:' . $port . '/player_api.php?username=' . FIXTURE_USER . '&password=' . FIXTURE_PASS;
    $deadline = microtime(true) + 15.0;
    $lastProblem = 'no response';
    while (microtime(true) < $deadline) {
        $response = httpGet($probe);
        if ($response['status'] === 200) {
            $decoded = json_decode($response['body'], true);
            if (is_array($decoded) && (($decoded['user_info']['auth'] ?? null) === 1)) {
                return [
                    'process' => $process,
                    'port' => $port,
                    'base' => 'http://127.0.0.1:' . $port,
                    'stdout' => $stdout,
                    'stderr' => $stderr,
                ];
            }
        }
        $lastProblem = $response['error'] !== '' ? $response['error'] : 'HTTP ' . $response['status'];
        usleep(200000);
    }

    $diagnostics = is_file($stderr) ? trim((string) file_get_contents($stderr)) : '';
    stopServer(['process' => $process, 'stdout' => $stdout, 'stderr' => $stderr]);
    failTest('test server did not become ready on port ' . $port . ': ' . $lastProblem
        . ($diagnostics !== '' ? "\n--- server stderr ---\n" . $diagnostics : ''));
}

/** @param array<string, mixed> $server */
function stopServer(array $server): void
{
    $process = $server['process'] ?? null;
    if (is_resource($process)) {
        @proc_terminate($process);
        $deadline = microtime(true) + 5.0;
        while (microtime(true) < $deadline) {
            $status = @proc_get_status($process);
            if (!is_array($status) || !($status['running'] ?? false)) {
                break;
            }
            usleep(100000);
        }
        @proc_close($process);
    }
    foreach ([$server['stdout'] ?? '', $server['stderr'] ?? ''] as $file) {
        if (is_string($file) && $file !== '' && is_file($file)) {
            @unlink($file);
        }
    }
}

function removeTree(string $path): void
{
    if (!is_dir($path)) {
        return;
    }
    $entries = @scandir($path);
    if (is_array($entries)) {
        foreach ($entries as $entry) {
            if ($entry === '.' || $entry === '..') {
                continue;
            }
            $child = rtrim($path, '/\\') . DIRECTORY_SEPARATOR . $entry;
            if (is_dir($child)) {
                removeTree($child);
            } else {
                @unlink($child);
            }
        }
    }
    @rmdir($path);
}

/**
 * @return array{header: string, entries: array<int, array{extinf: string, url: string}>}
 */
function parsePlaylist(string $body): array
{
    $lines = preg_split('/\r\n|\n|\r/', $body);
    if (!is_array($lines)) {
        return ['header' => '', 'entries' => []];
    }
    $entries = [];
    $count = count($lines);
    for ($index = 0; $index < $count; $index++) {
        if (!str_starts_with($lines[$index], '#EXTINF')) {
            continue;
        }
        $entries[] = [
            'extinf' => $lines[$index],
            'url' => trim($lines[$index + 1] ?? ''),
        ];
    }
    return ['header' => $lines[0] ?? '', 'entries' => $entries];
}

/** @return array<string, string> */
function encodeNeedles(): array
{
    // The real-panel values from the project brief never appear as literals in
    // this repository. The scan decodes them at runtime so the test itself is
    // not the leak it is trying to detect.
    $encoded = [
        'QlNSVEhO',
        'U0dDUDQ2',
        'bGluZS5teXR2dHZvbmUuY29t',
        'bXl0dnR2b25lLmNvbQ==',
    ];
    $needles = [];
    foreach ($encoded as $value) {
        $decoded = base64_decode($value, true);
        if (is_string($decoded) && $decoded !== '') {
            $needles[$decoded] = $decoded;
        }
    }
    return $needles;
}

/** @return array<int, string> */
function filesUnder(string $root, array $skipDirectories = ['var', '.git', '.gradle']): array
{
    $files = [];
    $iterator = new RecursiveIteratorIterator(
        new RecursiveCallbackFilterIterator(
            new RecursiveDirectoryIterator($root, FilesystemIterator::SKIP_DOTS),
            static function (SplFileInfo $current) use ($skipDirectories): bool {
                return !($current->isDir() && in_array($current->getFilename(), $skipDirectories, true));
            }
        )
    );
    foreach ($iterator as $file) {
        if ($file instanceof SplFileInfo && $file->isFile()) {
            $files[] = $file->getPathname();
        }
    }
    return $files;
}

// ---------------------------------------------------------------------------
// Boot the server under test.
// ---------------------------------------------------------------------------

$serverRoot = dirname(__DIR__);
$cacheDir = sys_get_temp_dir() . '/xtream-contract-cache-' . getmypid() . '-' . bin2hex(random_bytes(4));
$server = null;
$suiteExitCode = 2; // 2 = could not run the suite; the run block sets 0 or 1.

try {
    $port = freeTcpPort();
    $server = startServer($port, $serverRoot, $cacheDir);
    $base = $server['base'];
    $credentials = 'username=' . rawurlencode(FIXTURE_USER) . '&password=' . rawurlencode(FIXTURE_PASS);
    $playerApi = $base . '/player_api.php?' . $credentials;

    $fixture = json_decode((string) file_get_contents($serverRoot . '/fixtures/panel.json'), true, 512, JSON_THROW_ON_ERROR);
    $fixtureLiveCount = count($fixture['actions']['get_live_streams'] ?? []);
    $fixtureVodCount = count($fixture['actions']['get_vod_streams'] ?? []);
    $fixtureSeriesEpisodeCount = 0;
    foreach (($fixture['actions']['series_info'] ?? []) as $seriesInfo) {
        foreach (($seriesInfo['episodes'] ?? []) as $episodes) {
            $fixtureSeriesEpisodeCount += is_array($episodes) ? count($episodes) : 0;
        }
    }

    // -----------------------------------------------------------------------
    // 1-5: player_api base contract
    // -----------------------------------------------------------------------

    contractTest('player_api.php: valid credentials return HTTP 200 JSON with auth=1', function () use ($playerApi): void {
        $response = httpGet($playerApi);
        $data = decodeJson($response, 'player_api');
        check(isset($data['user_info']['auth']), 'player_api: user_info.auth is missing');
        sameValue(1, $data['user_info']['auth'], 'player_api: user_info.auth must be the int 1');
        check(isset($data['server_info']), 'player_api: server_info is missing');
    });

    contractTest('player_api.php: bad password is HTTP 200 with exactly {"user_info":{"auth":0}}', function () use ($base): void {
        $response = httpGet($base . '/player_api.php?username=' . FIXTURE_USER . '&password=wrong-password');
        assertOk($response, 'player_api bad password');
        sameValue('{"user_info":{"auth":0}}', trim($response['body']), 'bad credentials body must be the exact auth:0 object');
        $decoded = json_decode($response['body'], true);
        check(is_array($decoded), 'bad credentials body must be JSON');
        exactKeys($decoded, ['user_info'], 'bad credentials top-level');
        exactKeys($decoded['user_info'], ['auth'], 'bad credentials user_info');
        sameValue(0, $decoded['user_info']['auth'], 'bad credentials auth must be the int 0');
    });

    contractTest('player_api.php: missing credentials are HTTP 200 with exactly {"user_info":{"auth":0}}', function () use ($base): void {
        $response = httpGet($base . '/player_api.php');
        assertOk($response, 'player_api missing credentials');
        sameValue('{"user_info":{"auth":0}}', trim($response['body']), 'missing credentials body must be the exact auth:0 object');
    });

    contractTest('player_api.php: user_info exact field set and value types', function () use ($playerApi): void {
        $data = decodeJson(httpGet($playerApi), 'player_api');
        $user = $data['user_info'];
        exactKeys($user, [
            'username', 'password', 'message', 'auth', 'status', 'exp_date',
            'is_trial', 'active_cons', 'created_at', 'max_connections', 'allowed_output_formats',
        ], 'user_info');
        sameValue(FIXTURE_USER, $user['username'], 'user_info.username');
        sameValue(FIXTURE_PASS, $user['password'], 'user_info.password');
        sameValue('', $user['message'], 'user_info.message');
        sameValue(1, $user['auth'], 'user_info.auth');
        sameValue('Active', $user['status'], 'user_info.status');
        foreach ([
            'exp_date' => '1828323309',
            'created_at' => '1700000000',
            'max_connections' => '1',
            'active_cons' => '0',
            'is_trial' => '0',
        ] as $field => $expected) {
            check(is_string($user[$field]), 'user_info.' . $field . ' must be a STRING');
            sameValue($expected, $user[$field], 'user_info.' . $field);
        }
        check(is_array($user['allowed_output_formats']), 'user_info.allowed_output_formats must be an array');
        check(in_array('m3u8', $user['allowed_output_formats'], true), 'allowed_output_formats must contain m3u8');
        check(in_array('ts', $user['allowed_output_formats'], true), 'allowed_output_formats must contain ts');
    });

    contractTest('player_api.php: server_info exact field set and value types', function () use ($playerApi, $port): void {
        $data = decodeJson(httpGet($playerApi), 'player_api');
        $server = $data['server_info'];
        exactKeys($server, [
            'url', 'port', 'https_port', 'rtmp_port', 'server_protocol',
            'timezone', 'timestamp_now', 'time_now', 'process',
        ], 'server_info');
        sameValue('127.0.0.1', $server['url'], 'server_info.url');
        sameValue((string) $port, $server['port'], 'server_info.port must be a string with the served port');
        check(is_string($server['https_port']) && ctype_digit($server['https_port']), 'server_info.https_port must be a numeric STRING');
        check(is_string($server['rtmp_port']) && ctype_digit($server['rtmp_port']), 'server_info.rtmp_port must be a numeric STRING');
        sameValue('http', $server['server_protocol'], 'server_info.server_protocol');
        sameValue('Europe/Amsterdam', $server['timezone'], 'server_info.timezone');
        check(is_int($server['timestamp_now']), 'server_info.timestamp_now must be an int');
        check(abs(time() - $server['timestamp_now']) < 300, 'server_info.timestamp_now must be close to now');
        check(is_string($server['time_now']), 'server_info.time_now must be a string');
        check(
            preg_match('/^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$/', $server['time_now']) === 1,
            'server_info.time_now must use the Y-m-d H:i:s format, got ' . brief($server['time_now'])
        );
        sameValue(true, $server['process'], 'server_info.process must be the bool true');
    });

    // -----------------------------------------------------------------------
    // 6-8: categories and live streams
    // -----------------------------------------------------------------------

    contractTest('player_api.php: get_live_categories exact shape, parent_id int 0, ┃ preserved', function () use ($playerApi): void {
        $response = httpGet($playerApi . '&action=get_live_categories');
        $categories = decodeJson($response, 'get_live_categories');
        check(array_is_list($categories), 'get_live_categories must return a JSON array');
        check(count($categories) >= 3, 'get_live_categories must return at least 3 synthetic categories');
        $names = [];
        foreach ($categories as $category) {
            exactKeys($category, ['category_id', 'category_name', 'parent_id'], 'live category');
            check(is_string($category['category_id']), 'live category category_id must be a string');
            check(is_string($category['category_name']), 'live category category_name must be a string');
            sameValue(0, $category['parent_id'], 'live category parent_id must be the int 0');
            check(is_int($category['parent_id']), 'live category parent_id must be an int');
            $names[] = $category['category_name'];
        }
        check(in_array('NL┃ NEDERLAND 4K ULTRA', $names, true), 'category name with the ┃ separator is missing');
        check(in_array('AR┃ BEIN SPORTS 8K/4K', $names, true), 'second category name with ┃ is missing');
        check(str_contains($response['body'], '┃'), 'the raw JSON must keep the ┃ separator');
    });

    contractTest('player_api.php: get_live_streams exact 12-field shape and value types', function () use ($playerApi): void {
        $streams = decodeJson(httpGet($playerApi . '&action=get_live_streams'), 'get_live_streams');
        check(array_is_list($streams), 'get_live_streams must return a JSON array');
        check(count($streams) >= 4, 'get_live_streams must return at least 4 synthetic streams');
        foreach ($streams as $stream) {
            exactKeys($stream, [
                'num', 'name', 'stream_type', 'stream_id', 'stream_icon', 'epg_channel_id',
                'added', 'category_id', 'custom_sid', 'tv_archive', 'direct_source', 'tv_archive_duration',
            ], 'live stream');
            check(is_int($stream['num']), 'live stream num must be an int');
            check(is_string($stream['name']) && $stream['name'] !== '', 'live stream name must be a non-empty string');
            sameValue('live', $stream['stream_type'], 'live stream stream_type');
            check(is_int($stream['stream_id']), 'live stream stream_id must be an int');
            check(is_string($stream['stream_icon']), 'live stream stream_icon must be a string');
            check(is_string($stream['epg_channel_id']), 'live stream epg_channel_id must be a string');
            check(is_string($stream['added']) && ctype_digit($stream['added']), 'live stream added must be a numeric STRING');
            check(is_string($stream['category_id']), 'live stream category_id must be a string');
            check(is_string($stream['custom_sid']), 'live stream custom_sid must be a string');
            check(is_int($stream['tv_archive']), 'live stream tv_archive must be an int');
            check(is_string($stream['direct_source']), 'live stream direct_source must be a string');
            check(is_int($stream['tv_archive_duration']), 'live stream tv_archive_duration must be an int');
        }
    });

    contractTest('player_api.php: get_live_streams category_id filter and unknown category', function () use ($playerApi): void {
        $all = decodeJson(httpGet($playerApi . '&action=get_live_streams'), 'get_live_streams all');
        $filtered = decodeJson(httpGet($playerApi . '&action=get_live_streams&category_id=102'), 'get_live_streams category 102');
        check(count($filtered) >= 1, 'category 102 must contain at least one synthetic stream');
        check(count($filtered) < count($all), 'category filtering must reduce the list');
        foreach ($filtered as $stream) {
            sameValue('102', $stream['category_id'], 'filtered live stream category_id');
        }
        $unknown = decodeJson(httpGet($playerApi . '&action=get_live_streams&category_id=999999'), 'get_live_streams unknown category');
        check($unknown === [], 'an unknown category must return an empty JSON array');
    });

    // -----------------------------------------------------------------------
    // 9-11: VOD and series (supporting the same Xtream surface)
    // -----------------------------------------------------------------------

    contractTest('player_api.php: get_vod_categories and get_vod_streams shapes', function () use ($playerApi): void {
        $categories = decodeJson(httpGet($playerApi . '&action=get_vod_categories'), 'get_vod_categories');
        check(count($categories) >= 2, 'get_vod_categories must return at least 2 synthetic categories');
        foreach ($categories as $category) {
            exactKeys($category, ['category_id', 'category_name', 'parent_id'], 'vod category');
            sameValue(0, $category['parent_id'], 'vod category parent_id');
        }
        $movies = decodeJson(httpGet($playerApi . '&action=get_vod_streams'), 'get_vod_streams');
        check(count($movies) >= 2, 'get_vod_streams must return at least 2 synthetic movies');
        foreach ($movies as $movie) {
            exactKeys($movie, [
                'num', 'name', 'stream_type', 'stream_id', 'stream_icon', 'rating',
                'rating_5based', 'added', 'category_id', 'container_extension', 'custom_sid', 'direct_source',
            ], 'vod stream');
            sameValue('movie', $movie['stream_type'], 'vod stream stream_type');
            check(is_int($movie['stream_id']), 'vod stream stream_id must be an int');
            check(is_string($movie['container_extension']) && $movie['container_extension'] !== '', 'vod stream container_extension must be a non-empty string');
        }
    });

    contractTest('player_api.php: get_vod_info returns info + movie_data for a known vod_id', function () use ($playerApi): void {
        $info = decodeJson(httpGet($playerApi . '&action=get_vod_info&vod_id=2001'), 'get_vod_info');
        exactKeys($info, ['info', 'movie_data'], 'get_vod_info');
        exactKeys($info['movie_data'], [
            'stream_id', 'name', 'added', 'category_id', 'container_extension', 'custom_sid', 'direct_source',
        ], 'get_vod_info.movie_data');
        sameValue(2001, $info['movie_data']['stream_id'], 'get_vod_info movie_data.stream_id');
        sameValue('mkv', $info['movie_data']['container_extension'], 'get_vod_info container_extension');
        check(is_string($info['info']['plot'] ?? null) && $info['info']['plot'] !== '', 'get_vod_info info.plot must be a non-empty string');
        check(is_string($info['info']['duration'] ?? null), 'get_vod_info info.duration must be a string');
        $unknown = decodeJson(httpGet($playerApi . '&action=get_vod_info&vod_id=999999'), 'get_vod_info unknown');
        check($unknown === [], 'an unknown vod_id must return an empty JSON array');
    });

    contractTest('player_api.php: get_series and get_series_info shapes', function () use ($playerApi): void {
        $series = decodeJson(httpGet($playerApi . '&action=get_series'), 'get_series');
        check(count($series) >= 2, 'get_series must return at least 2 synthetic series');
        foreach ($series as $row) {
            check(is_int($row['series_id'] ?? null), 'series series_id must be an int');
            check(is_string($row['name'] ?? null) && $row['name'] !== '', 'series name must be a non-empty string');
            check(is_string($row['category_id'] ?? null), 'series category_id must be a string');
            foreach (['cover', 'plot', 'genre', 'releaseDate'] as $field) {
                check(array_key_exists($field, $row), 'series is missing the ' . $field . ' field');
            }
        }
        $info = decodeJson(httpGet($playerApi . '&action=get_series_info&series_id=3001'), 'get_series_info');
        exactKeys($info, ['seasons', 'info', 'episodes'], 'get_series_info');
        check(is_array($info['episodes']) && isset($info['episodes']['1']), 'get_series_info episodes must be keyed by season');
        $episodes = $info['episodes']['1'];
        check(is_array($episodes) && count($episodes) === 2, 'series 3001 season 1 must have 2 synthetic episodes');
        foreach ($episodes as $episode) {
            foreach (['id', 'episode_num', 'title', 'container_extension', 'season'] as $field) {
                check(array_key_exists($field, $episode), 'episode is missing the ' . $field . ' field');
            }
            check(is_string($episode['id']) && ctype_digit($episode['id']), 'episode id must be a numeric STRING');
        }
    });

    // -----------------------------------------------------------------------
    // 12-14: EPG listings and unknown actions
    // -----------------------------------------------------------------------

    contractTest('player_api.php: get_short_epg returns base64 listings honoring limit', function () use ($playerApi): void {
        $response = httpGet($playerApi . '&action=get_short_epg&stream_id=1001&limit=1');
        $data = decodeJson($response, 'get_short_epg');
        exactKeys($data, ['epg_listings'], 'get_short_epg');
        check(is_array($data['epg_listings']) && count($data['epg_listings']) === 1, 'get_short_epg limit=1 must return exactly one listing');
        $listing = $data['epg_listings'][0];
        exactKeys($listing, [
            'id', 'epg_id', 'title', 'lang', 'start', 'end', 'description',
            'channel_id', 'start_timestamp', 'stop_timestamp',
        ], 'epg listing');
        $title = base64_decode((string) $listing['title'], true);
        $description = base64_decode((string) $listing['description'], true);
        check(is_string($title) && $title !== '', 'epg listing title must be base64 that decodes to text');
        check(is_string($description) && $description !== '', 'epg listing description must be base64 that decodes to text');
        check(preg_match('/^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$/', (string) $listing['start']) === 1, 'epg listing start must use Y-m-d H:i:s');
        check(ctype_digit((string) $listing['start_timestamp']), 'epg listing start_timestamp must be numeric');
        check(ctype_digit((string) $listing['stop_timestamp']), 'epg listing stop_timestamp must be numeric');
        $all = decodeJson(httpGet($playerApi . '&action=get_short_epg&stream_id=1001'), 'get_short_epg all');
        check(count($all['epg_listings']) === 2, 'get_short_epg without limit must return both synthetic listings');
        $unknown = decodeJson(httpGet($playerApi . '&action=get_short_epg&stream_id=999999'), 'get_short_epg unknown');
        sameValue([], $unknown['epg_listings'], 'unknown stream_id must return an empty epg_listings array');
    });

    contractTest('player_api.php: get_simple_data_table returns EPG listings', function () use ($playerApi): void {
        $data = decodeJson(httpGet($playerApi . '&action=get_simple_data_table&stream_id=1001'), 'get_simple_data_table');
        exactKeys($data, ['epg_listings'], 'get_simple_data_table');
        check(is_array($data['epg_listings']) && count($data['epg_listings']) === 2, 'get_simple_data_table must return both synthetic listings');
    });

    contractTest('player_api.php: unknown action is HTTP 200 with an empty JSON array', function () use ($playerApi): void {
        $response = httpGet($playerApi . '&action=not_a_real_action');
        $data = decodeJson($response, 'unknown action');
        sameValue([], $data, 'unknown action must return []');
    });

    // -----------------------------------------------------------------------
    // 15-16: XMLTV
    // -----------------------------------------------------------------------

    contractTest('xmltv.php: valid credentials return well-formed XMLTV with channels and programmes', function () use ($base, $credentials): void {
        $response = httpGet($base . '/xmltv.php?' . $credentials);
        assertOk($response, 'xmltv');
        check(str_contains(strtolower($response['content_type']), 'xml'), 'xmltv must use an XML content type, got ' . brief($response['content_type']));
        check(str_starts_with(ltrim($response['body']), '<?xml'), 'xmltv body must start with an XML declaration');
        $previous = libxml_use_internal_errors(true);
        $parsed = simplexml_load_string($response['body']);
        $errors = libxml_get_errors();
        libxml_clear_errors();
        libxml_use_internal_errors($previous);
        check($parsed !== false, 'xmltv body must be well-formed XML');
        check($errors === [], 'xmltv body must parse without libxml errors');
        sameValue('tv', $parsed->getName(), 'XMLTV root element');
        $channels = [];
        foreach ($parsed->channel as $channel) {
            $attributes = $channel->attributes();
            $channelId = (string) ($attributes['id'] ?? '');
            check($channelId !== '', 'each XMLTV channel needs an id attribute');
            $channels[$channelId] = $channelId;
            check(count($channel->{'display-name'}) >= 1, 'each XMLTV channel needs a display-name');
        }
        check(count($channels) >= 3, 'XMLTV must contain at least 3 synthetic channels');
        $programmeCount = 0;
        foreach ($parsed->programme as $programme) {
            $programmeCount++;
            $attributes = $programme->attributes();
            $channel = (string) ($attributes['channel'] ?? '');
            check(isset($channels[$channel]), 'XMLTV programme channel must reference a declared channel, got ' . brief($channel));
            foreach (['start', 'stop'] as $field) {
                $value = (string) ($attributes[$field] ?? '');
                check(
                    preg_match('/^\d{14} [+-]\d{4}$/', $value) === 1,
                    'XMLTV programme ' . $field . ' must use "YYYYMMDDHHMMSS +ZZZZ", got ' . brief($value)
                );
            }
            check(trim((string) $programme->title) !== '', 'XMLTV programme needs a non-empty title');
        }
        check($programmeCount >= 4, 'XMLTV must contain at least 4 synthetic programmes');
    });

    contractTest('xmltv.php: bad credentials are HTTP 200 with an empty but well-formed <tv/>', function () use ($base): void {
        $response = httpGet($base . '/xmltv.php?username=' . FIXTURE_USER . '&password=wrong-password');
        assertOk($response, 'xmltv bad credentials');
        $previous = libxml_use_internal_errors(true);
        $parsed = simplexml_load_string($response['body']);
        $errors = libxml_get_errors();
        libxml_clear_errors();
        libxml_use_internal_errors($previous);
        check($parsed !== false && $errors === [], 'bad-credential XMLTV must still be well-formed');
        sameValue('tv', $parsed->getName(), 'empty XMLTV root element');
        check(count($parsed->channel) === 0, 'bad credentials must not expose channels');
        check(count($parsed->programme) === 0, 'bad credentials must not expose programmes');
    });

    // -----------------------------------------------------------------------
    // 17-20: M3U playlist
    // -----------------------------------------------------------------------

    contractTest('get.php: m3u_plus&output=ts has complete EXTINF attributes and playback URLs', function () use ($base, $credentials, $fixtureLiveCount, $fixtureVodCount, $fixtureSeriesEpisodeCount): void {
        $response = httpGet($base . '/get.php?' . $credentials . '&type=m3u_plus&output=ts');
        assertOk($response, 'get.php m3u_plus ts');
        check(str_contains(strtolower($response['content_type']), 'mpegurl'), 'get.php must use an M3U content type, got ' . brief($response['content_type']));
        $playlist = parsePlaylist($response['body']);
        check(str_starts_with($playlist['header'], '#EXTM3U'), 'playlist must start with #EXTM3U');
        check(str_contains($playlist['header'], 'url-tvg="' . $base . '/xmltv.php?username=' . FIXTURE_USER . '&password=' . FIXTURE_PASS . '"'), 'playlist header must point at xmltv.php with the credentials');
        check(count($playlist['entries']) >= 9, 'playlist must contain live, movie and series entries');
        $livePattern = '#^' . preg_quote($base, '#') . '/live/' . FIXTURE_USER . '/' . FIXTURE_PASS . '/\d+\.ts$#';
        $moviePattern = '#^' . preg_quote($base, '#') . '/movie/' . FIXTURE_USER . '/' . FIXTURE_PASS . '/\d+\.(mkv|mp4)$#';
        $seriesPattern = '#^' . preg_quote($base, '#') . '/series/' . FIXTURE_USER . '/' . FIXTURE_PASS . '/\d+\.(mkv|mp4)$#';
        $live = 0;
        $movies = 0;
        $episodes = 0;
        $attributePattern = '/^#EXTINF:-1 tvg-id="[^"]*" tvg-name="[^"]*" tvg-logo="[^"]*" group-title="[^"]*",.+$/u';
        foreach ($playlist['entries'] as $entry) {
            check(preg_match($attributePattern, $entry['extinf']) === 1, 'EXTINF is missing a complete attribute set: ' . brief($entry['extinf']));
            check($entry['url'] !== '', 'every EXTINF needs a URL on the next line');
            if (preg_match($livePattern, $entry['url']) === 1) {
                $live++;
            } elseif (preg_match($moviePattern, $entry['url']) === 1) {
                $movies++;
            } elseif (preg_match($seriesPattern, $entry['url']) === 1) {
                $episodes++;
            } else {
                failTest('playlist URL does not match a known playback template: ' . brief($entry['url']));
            }
        }
        sameValue($fixtureLiveCount, $live, 'playlist live URL count');
        sameValue($fixtureVodCount, $movies, 'playlist movie URL count');
        sameValue($fixtureSeriesEpisodeCount, $episodes, 'playlist series episode URL count');
        check(str_contains($response['body'], 'group-title="NL┃ NEDERLAND 4K ULTRA"'), 'playlist must keep the ┃ separator in group-title');
    });

    contractTest('get.php: m3u_plus&output=m3u8 switches live URLs to .m3u8', function () use ($base, $credentials, $fixtureLiveCount): void {
        $response = httpGet($base . '/get.php?' . $credentials . '&type=m3u_plus&output=m3u8');
        assertOk($response, 'get.php m3u_plus m3u8');
        $playlist = parsePlaylist($response['body']);
        $livePattern = '#^' . preg_quote($base, '#') . '/live/' . FIXTURE_USER . '/' . FIXTURE_PASS . '/\d+\.m3u8$#';
        $live = 0;
        foreach ($playlist['entries'] as $entry) {
            if (preg_match($livePattern, $entry['url']) === 1) {
                $live++;
            }
        }
        sameValue($fixtureLiveCount, $live, 'm3u8 live URL count');
        check(!str_contains($response['body'], '.ts' . "\n"), 'm3u8 output must not emit live .ts URLs');
    });

    contractTest('get.php: plain type=m3u returns #EXTINF without attributes', function () use ($base, $credentials): void {
        $response = httpGet($base . '/get.php?' . $credentials . '&type=m3u&output=ts');
        assertOk($response, 'get.php plain m3u');
        $playlist = parsePlaylist($response['body']);
        check(count($playlist['entries']) >= 9, 'plain m3u must contain the same entries');
        foreach ($playlist['entries'] as $entry) {
            check(preg_match('/^#EXTINF:-1,.+$/', $entry['extinf']) === 1, 'plain m3u EXTINF must be #EXTINF:-1,Name: ' . brief($entry['extinf']));
            check(!str_contains($entry['extinf'], 'tvg-id='), 'plain m3u must not carry tvg-id attributes');
        }
    });

    contractTest('get.php: bad credentials return HTTP 200 with an empty valid playlist', function () use ($base): void {
        $response = httpGet($base . '/get.php?username=' . FIXTURE_USER . '&password=wrong-password&type=m3u_plus&output=ts');
        assertOk($response, 'get.php bad credentials');
        sameValue('#EXTM3U', trim($response['body']), 'bad credentials must return only the empty playlist header');
        check(!str_contains($response['body'], '#EXTINF'), 'bad credentials must not expose entries');
    });

    // -----------------------------------------------------------------------
    // 21: URL builders (timeshift is not part of the playlist body)
    // -----------------------------------------------------------------------

    contractTest('Contract: playback URL templates (live/movie/series/timeshift/xmltv/playlist)', function () use ($base): void {
        sameValue($base . '/live/demo/demo/1001.ts', Contract::liveUrl($base, 'demo', 'demo', 1001, 'ts'), 'live TS URL template');
        sameValue($base . '/live/demo/demo/1001.m3u8', Contract::liveUrl($base, 'demo', 'demo', 1001, 'm3u8'), 'live M3U8 URL template');
        sameValue($base . '/movie/demo/demo/2001.mkv', Contract::movieUrl($base, 'demo', 'demo', 2001, 'mkv'), 'movie URL template');
        sameValue($base . '/series/demo/demo/31001.mp4', Contract::seriesUrl($base, 'demo', 'demo', 31001, 'mp4'), 'series URL template');

        $timeshift = Contract::timeshiftUrl($base, 'demo', 'demo', 1001, '2026-12-10:06-00', 60);
        $parts = parse_url($timeshift);
        check(is_array($parts), 'timeshift URL must be parseable');
        check(str_ends_with($parts['path'] ?? '', '/streaming/timeshift.php'), 'timeshift URL path must end with /streaming/timeshift.php');
        parse_str($parts['query'] ?? '', $query);
        sameValue('demo', $query['username'] ?? null, 'timeshift username parameter');
        sameValue('demo', $query['password'] ?? null, 'timeshift password parameter');
        sameValue('1001', (string) ($query['stream'] ?? ''), 'timeshift stream parameter');
        sameValue('2026-12-10:06-00', $query['start'] ?? null, 'timeshift start parameter');
        sameValue('60', (string) ($query['duration'] ?? ''), 'timeshift duration parameter');

        check(str_contains(Contract::xmltvUrl($base, 'demo', 'demo'), '/xmltv.php?username=demo&password=demo'), 'xmltv URL template');
        check(
            str_contains(Contract::playlistUrl($base, 'demo', 'demo', 'm3u_plus', 'm3u8'), '/get.php?username=demo&password=demo&type=m3u_plus&output=m3u8'),
            'playlist URL template'
        );
    });

    // -----------------------------------------------------------------------
    // 22: cache semantics
    // -----------------------------------------------------------------------

    contractTest('Cache: TTL cache reuses a value and TTL 0 bypasses it', function (): void {
        $directory = sys_get_temp_dir() . '/xtream-cache-unit-' . bin2hex(random_bytes(4));
        try {
            $cache = new Cache($directory);
            sameValue('first', $cache->remember('key', 60, static fn (): string => 'first'), 'cache first producer result');
            sameValue('first', $cache->remember('key', 60, static fn (): string => 'second'), 'cache must reuse the fresh value');
            sameValue('second', $cache->remember('key', 0, static fn (): string => 'second'), 'TTL 0 must bypass the cache');
            $cache->forget('key');
            sameValue('third', $cache->remember('key', 60, static fn (): string => 'third'), 'cache must regenerate after forget');
            check(is_file($cache->pathFor('key')), 'cache must persist the value on disk');
        } finally {
            removeTree($directory);
        }
    });

    // -----------------------------------------------------------------------
    // 23-25: fixtures, secrets, docs
    // -----------------------------------------------------------------------

    contractTest('fixtures: clearly marked synthetic and free of real-panel values', function () use ($serverRoot): void {
        $path = $serverRoot . '/fixtures/panel.json';
        $raw = (string) file_get_contents($path);
        $fixture = json_decode($raw, true, 512, JSON_THROW_ON_ERROR);
        sameValue(true, $fixture['synthetic'] ?? null, 'fixture must set synthetic: true');
        check(str_contains(strtoupper((string) ($fixture['notice'] ?? '')), 'SYNTHETIC'), 'fixture notice must say SYNTHETIC');
        check(str_contains(strtolower((string) ($fixture['capture_source'] ?? '')), 'synthetic'), 'fixture capture_source must mark synthetic data');
        check(trim((string) ($fixture['redaction'] ?? '')) !== '', 'fixture must document its redaction policy');
        foreach ($fixture['users'] as $user) {
            sameValue('demo', $user['password'] ?? null, 'every synthetic fixture user must use the demo password');
        }
        $xmltvPath = $serverRoot . '/fixtures/' . (string) ($fixture['xmltv'] ?? 'xmltv.xml');
        check(is_file($xmltvPath), 'the XMLTV fixture must exist');
        check(str_contains(strtoupper((string) file_get_contents($xmltvPath)), 'SYNTHETIC'), 'the XMLTV fixture must be marked SYNTHETIC');
        foreach (encodeNeedles() as $needle) {
            check(!str_contains($raw, $needle), 'the fixture must not contain a real-panel value');
        }
    });

    contractTest('repo: no real-panel credentials or host committed under server/', function () use ($serverRoot): void {
        $needles = encodeNeedles();
        check($needles !== [], 'the secret scan needs at least one needle');
        foreach (filesUnder($serverRoot) as $file) {
            if (in_array(basename($file), ['.env'], true)) {
                continue; // local-only overrides, git-ignored
            }
            $size = @filesize($file);
            if ($size === false || $size <= 0 || $size > 2_000_000) {
                continue;
            }
            $contents = @file_get_contents($file);
            if (!is_string($contents) || str_contains($contents, "\0")) {
                continue;
            }
            foreach ($needles as $needle) {
                if (str_contains($contents, $needle)) {
                    failTest('real-panel value found in committed file: ' . $file);
                }
            }
        }
    });

    contractTest('docs: README and .env.example document the run command and endpoints', function () use ($serverRoot): void {
        $readmePath = $serverRoot . '/README.md';
        check(is_file($readmePath), 'server/README.md must exist');
        $readme = (string) file_get_contents($readmePath);
        foreach ([
            'php -S 127.0.0.1:8080 -t public',
            'player_api.php',
            'get.php',
            'xmltv.php',
            'always HTTP 200',
            'Composer',
            'Docker',
            'synthetic',
        ] as $expected) {
            check(str_contains($readme, $expected), 'README must document: ' . $expected);
        }
        $envPath = $serverRoot . '/.env.example';
        check(is_file($envPath), 'server/.env.example must exist');
        $envExample = (string) file_get_contents($envPath);
        foreach (['XTREAM_PUBLIC_URL', 'XTREAM_FIXTURES', 'XTREAM_XMLTV_FIXTURE', 'XTREAM_CACHE_DIR', 'XTREAM_EPG_CACHE_TTL'] as $variable) {
            check(str_contains($envExample, $variable), '.env.example must document ' . $variable);
        }
        check(is_file($serverRoot . '/scripts/test.ps1'), 'scripts/test.ps1 must exist');
    });

    // -----------------------------------------------------------------------
    // Run the suite.
    // -----------------------------------------------------------------------

    $total = count($GLOBALS['contract_tests']);
    $index = 0;
    echo "TAP version 13\n";
    echo "1.." . $total . "\n";
    foreach ($GLOBALS['contract_tests'] as [$name, $body]) {
        $index++;
        try {
            $body();
            $GLOBALS['contract_passed']++;
            echo 'ok ' . $index . ' - ' . $name . "\n";
        } catch (ContractFailure $failure) {
            $GLOBALS['contract_failed']++;
            echo 'not ok ' . $index . ' - ' . $name . "\n";
            foreach (explode("\n", $failure->getMessage()) as $line) {
                echo '  ' . $line . "\n";
            }
        } catch (Throwable $error) {
            $GLOBALS['contract_failed']++;
            echo 'not ok ' . $index . ' - ' . $name . "\n";
            echo '  unexpected ' . get_class($error) . ': ' . $error->getMessage() . "\n";
        }
    }
    echo 'PASS ' . $GLOBALS['contract_passed'] . '/' . $total . "\n";
    if ($GLOBALS['contract_failed'] > 0) {
        echo 'FAIL ' . $GLOBALS['contract_failed'] . ' test(s)' . "\n";
        $suiteExitCode = 1;
    } else {
        echo "All contract tests passed.\n";
        $suiteExitCode = 0;
    }
} catch (Throwable $error) {
    echo "not ok - suite bootstrap: " . $error->getMessage() . "\n";
    echo $error->getFile() . ':' . $error->getLine() . "\n";
    $suiteExitCode = 2;
} finally {
    if (is_array($server)) {
        stopServer($server);
    }
    removeTree($cacheDir);
}

// Exit only after the finally block: PHP's exit() skips finally, and skipping
// cleanup would orphan the built-in server process on Windows.
exit($suiteExitCode);
