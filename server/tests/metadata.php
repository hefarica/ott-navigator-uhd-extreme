<?php

declare(strict_types=1);

/**
 * Optional metadata/EPG sidecar tests (t53).
 *
 * No external network: unit tests use the committed synthetic XMLTV fixture and
 * a local PHP built-in server in fixture mode. Covers:
 *   - mapping by epg_channel_id and by normalized name (including XMLTV icon fallback);
 *   - current/next selection at a deterministic time;
 *   - duplicate grouping by normalized name + stream_id;
 *   - name normalization (lowercase, accents, separators, HD/SD/4K suffixes);
 *   - invalid/empty XMLTV tolerance;
 *   - the metadata.php flag off/on, auth, error JSON, and that player_api keeps
 *     working when the XMLTV fixture is invalid;
 *   - no credentials/usernames in the metadata response.
 *
 * Run: php app/port/server/tests/metadata.php
 */

require dirname(__DIR__) . '/src/bootstrap.php';

use XtreamCompat\Fixtures;
use XtreamCompat\MetadataIndex;

const META_USER = 'demo';
const META_PASS = 'demo';

final class MetadataTestFailure extends RuntimeException
{
}

$GLOBALS['metadata_tests'] = [];
$GLOBALS['metadata_passed'] = 0;
$GLOBALS['metadata_failed'] = 0;

function metaTest(string $name, callable $body): void
{
    $GLOBALS['metadata_tests'][] = [$name, $body];
}

function metaFail(string $message): never
{
    throw new MetadataTestFailure($message);
}

function metaCheck(bool $condition, string $message): void
{
    if (!$condition) {
        metaFail($message);
    }
}

function metaSame(mixed $expected, mixed $actual, string $message): void
{
    if ($expected !== $actual) {
        metaFail($message . ' | expected=' . metaBrief($expected) . ' actual=' . metaBrief($actual));
    }
}

function metaBrief(mixed $value): string
{
    if (is_string($value)) {
        return var_export(strlen($value) > 160 ? substr($value, 0, 157) . '...' : $value, true);
    }
    $encoded = json_encode($value, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    return is_string($encoded) ? $encoded : gettype($value);
}

function metaExactKeys(array $row, array $expected, string $label): void
{
    $actual = array_keys($row);
    $wanted = $expected;
    sort($actual);
    sort($wanted);
    if ($actual !== $wanted) {
        metaFail($label . ' exact keys mismatch | expected=' . implode(',', $wanted) . ' actual=' . implode(',', $actual));
    }
}

function metaFreePort(): int
{
    $socket = @stream_socket_server('tcp://127.0.0.1:0', $errno, $error);
    if ($socket === false) {
        metaFail('cannot allocate a loopback port: ' . (string) $error);
    }
    $name = stream_socket_get_name($socket, false);
    fclose($socket);
    if (!is_string($name) || !str_contains($name, ':')) {
        metaFail('cannot read the allocated loopback port');
    }
    return (int) substr($name, strrpos($name, ':') + 1);
}

/**
 * @param array<int, string> $command
 * @param array<string, string> $extraEnv
 * @return array{process: resource, stdout: string, stderr: string}
 */
function metaStartProcess(array $command, string $cwd, array $extraEnv = []): array
{
    $environment = getenv();
    if (!is_array($environment)) {
        $environment = [];
    }
    $environment = array_merge($environment, $extraEnv);
    $tag = bin2hex(random_bytes(4));
    $stdout = sys_get_temp_dir() . '/metadata-test-' . $tag . '.out';
    $stderr = sys_get_temp_dir() . '/metadata-test-' . $tag . '.err';
    @unlink($stdout);
    @unlink($stderr);
    $process = @proc_open(
        $command,
        [0 => ['pipe', 'r'], 1 => ['file', $stdout, 'a'], 2 => ['file', $stderr, 'a']],
        $pipes,
        $cwd,
        $environment
    );
    if (!is_resource($process)) {
        metaFail('proc_open failed for: ' . implode(' ', $command));
    }
    if (isset($pipes[0]) && is_resource($pipes[0])) {
        fclose($pipes[0]);
    }
    return ['process' => $process, 'stdout' => $stdout, 'stderr' => $stderr];
}

/** @param array{process: resource, stdout: string, stderr: string} $server */
function metaStopProcess(array $server): void
{
    $process = $server['process'];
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
    foreach ([$server['stdout'], $server['stderr']] as $file) {
        if (is_file($file)) {
            @unlink($file);
        }
    }
}

/**
 * @return array{status: int, body: string, headers: array<string, string>, error: string}
 */
function metaHttp(string $url): array
{
    $context = stream_context_create([
        'http' => [
            'method' => 'GET',
            'timeout' => 20,
            'ignore_errors' => true,
            'header' => "Accept: application/json\r\nConnection: close\r\n",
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
            $headers[strtolower(trim(substr($line, 0, $colon)))] = trim(substr($line, $colon + 1));
        }
    }
    return [
        'status' => $status,
        'body' => is_string($body) ? $body : '',
        'headers' => $headers,
        'error' => is_string($body) ? '' : (error_get_last()['message'] ?? 'request failed'),
    ];
}

function metaJson(array $response, string $label): array
{
    metaSame(200, $response['status'], $label . ' HTTP status');
    try {
        $decoded = json_decode($response['body'], true, 512, JSON_THROW_ON_ERROR);
    } catch (JsonException $error) {
        metaFail($label . ' is not valid JSON: ' . $error->getMessage());
    }
    metaCheck(is_array($decoded), $label . ' must be a JSON object');
    return $decoded;
}

function metaSetEnv(string $name, ?string $value): void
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
function metaSaveEnv(array $names): array
{
    $saved = [];
    foreach ($names as $name) {
        $value = getenv($name);
        $saved[$name] = $value === false ? null : $value;
    }
    return $saved;
}

/** @param array<string, string|null> $saved */
function metaRestoreEnv(array $saved): void
{
    foreach ($saved as $name => $value) {
        metaSetEnv($name, $value);
    }
}

function metaRemoveTree(string $path): void
{
    if (!is_dir($path)) {
        return;
    }
    foreach (@scandir($path) ?: [] as $entry) {
        if ($entry === '.' || $entry === '..') {
            continue;
        }
        $child = rtrim($path, '/\\') . DIRECTORY_SEPARATOR . $entry;
        if (is_dir($child)) {
            metaRemoveTree($child);
        } else {
            @unlink($child);
        }
    }
    @rmdir($path);
}

/**
 * Start the reference server with fixture-mode metadata settings; invokes the
 * callback and always stops the server.
 *
 * @param array<string, string> $overrides
 */
function metaWithServer(string $serverRoot, array $overrides, callable $body): void
{
    $port = metaFreePort();
    $base = 'http://127.0.0.1:' . $port;
    $env = array_merge([
        'XTREAM_FIXTURES' => $serverRoot . '/fixtures/panel.json',
        'XTREAM_XMLTV_FIXTURE' => $serverRoot . '/fixtures/xmltv.xml',
        'XTREAM_CACHE_DIR' => sys_get_temp_dir() . '/metadata-cache-' . bin2hex(random_bytes(4)),
        'XTREAM_EPG_CACHE_TTL' => '0',
        'XTREAM_METADATA_ENABLED' => '0',
        'XTREAM_PUBLIC_URL' => $base,
    ], $overrides);
    $server = metaStartProcess(
        [PHP_BINARY, '-d', 'display_errors=0', '-d', 'log_errors=0', '-S', '127.0.0.1:' . $port, '-t', $serverRoot . '/public'],
        $serverRoot,
        $env
    );
    try {
        $deadline = microtime(true) + 12.0;
        $ready = false;
        $probe = $base . '/player_api.php?username=' . META_USER . '&password=' . META_PASS;
        while (microtime(true) < $deadline) {
            $response = metaHttp($probe);
            if ($response['status'] === 200) {
                $decoded = json_decode($response['body'], true);
                if (is_array($decoded) && (($decoded['user_info']['auth'] ?? null) === 1)) {
                    $ready = true;
                    break;
                }
            }
            usleep(200000);
        }
        if (!$ready) {
            $diagnostics = is_file($server['stderr']) ? trim((string) file_get_contents($server['stderr'])) : '';
            metaFail('metadata test server did not become ready' . ($diagnostics !== '' ? ': ' . $diagnostics : ''));
        }
        $body($base);
    } finally {
        metaStopProcess($server);
        if (isset($env['XTREAM_CACHE_DIR'])) {
            metaRemoveTree((string) $env['XTREAM_CACHE_DIR']);
        }
    }
}

// ---------------------------------------------------------------------------
// Setup
// ---------------------------------------------------------------------------

$serverRoot = dirname(__DIR__);
$fixtures = new Fixtures($serverRoot . '/fixtures/panel.json');
$xmltvBody = (string) file_get_contents($serverRoot . '/fixtures/xmltv.xml');
$tmpRoot = sys_get_temp_dir() . '/metadata-tests-' . bin2hex(random_bytes(5));
@mkdir($tmpRoot, 0775, true);

$envNames = [
    'XTREAM_METADATA_ENABLED', 'XTREAM_FIXTURES', 'XTREAM_XMLTV_FIXTURE',
    'XTREAM_CACHE_DIR', 'XTREAM_EPG_CACHE_DIR', 'XTREAM_EPG_CACHE_TTL',
    'XTREAM_PUBLIC_URL', 'XTREAM_EPG_URL',
];
$savedEnv = metaSaveEnv($envNames);
metaSetEnv('XTREAM_EPG_URL', null);

$exitCode = 2;
try {
    // -----------------------------------------------------------------------
    // Unit tests
    // -----------------------------------------------------------------------

    metaTest('mapping by epg_channel_id + current/next at a deterministic time', function () use ($fixtures, $xmltvBody): void {
        $now = strtotime('2026-12-10T06:30:00Z');
        $payload = MetadataIndex::fromFixtures($fixtures, $xmltvBody, $now);
        metaExactKeys($payload, ['generated_at', 'channels', 'stats'], 'payload');
        metaSame(gmdate('c', $now), $payload['generated_at'], 'generated_at');
        metaCheck(is_array($payload['channels']) && isset($payload['channels']['1001']), 'channel 1001 missing');
        $channel = $payload['channels']['1001'];
        metaExactKeys($channel, ['epg_id', 'logo', 'category', 'current', 'next', 'duplicate_group'], 'channel');
        metaSame('npo1.nl', $channel['epg_id'], 'epg_id');
        metaSame('https://icons.example.invalid/live/npo1.png', $channel['logo'], 'stream icon logo');
        metaSame('NL┃ NEDERLAND 4K ULTRA', $channel['category'], 'category');
        metaSame(null, $channel['duplicate_group'], 'duplicate_group');
        metaCheck(is_array($channel['current']), 'current missing');
        metaSame('Synthetic Morning News', $channel['current']['title'], 'current title');
        metaSame('2026-12-10T06:00:00+00:00', $channel['current']['start'], 'current start');
        metaSame('2026-12-10T07:00:00+00:00', $channel['current']['end'], 'current end');
        metaSame('Synthetic breakfast bulletin for contract tests.', $channel['current']['description'], 'current description');
        metaCheck(is_array($channel['next']), 'next missing');
        metaSame('Synthetic Sports Block', $channel['next']['title'], 'next title');
        $stats = $payload['stats'];
        metaExactKeys($stats, ['streams', 'mapped_epg', 'with_current', 'with_next', 'duplicate_groups', 'duplicate_streams', 'xmltv_channels', 'xmltv_programmes'], 'stats');
        metaSame(4, $stats['streams'], 'stats streams');
        metaSame(4, $stats['mapped_epg'], 'stats mapped_epg');
        metaSame(1, $stats['with_current'], 'stats with_current');
        metaSame(3, $stats['with_next'], 'stats with_next');
        metaSame(3, $stats['xmltv_channels'], 'stats xmltv_channels');
        metaSame(4, $stats['xmltv_programmes'], 'stats xmltv_programmes');
    });

    metaTest('mapping by normalized name with country prefix and XMLTV icon fallback', function () use ($xmltvBody): void {
        $streams = [[
            'stream_id' => 9001,
            'name' => 'NL┃ NPO 1 4K ULTRA',
            'stream_icon' => '',
            'epg_channel_id' => '',
            'category_id' => '101',
        ]];
        $categories = [['category_id' => '101', 'category_name' => 'Test Category', 'parent_id' => 0]];
        $payload = MetadataIndex::build($streams, $categories, $xmltvBody, strtotime('2026-12-10T06:30:00Z'));
        metaCheck(isset($payload['channels']['9001']), 'channel 9001 missing');
        $channel = $payload['channels']['9001'];
        metaSame('npo1.nl', $channel['epg_id'], 'name-mapped epg_id');
        metaSame('https://icons.example.invalid/live/npo1.png', $channel['logo'], 'XMLTV icon fallback');
        metaSame('Synthetic Morning News', $channel['current']['title'] ?? null, 'name-mapped current');
        metaSame('Test Category', $channel['category'], 'category name');
    });

    metaTest('dedupe groups streams by normalized name (accents/separators/HD/4K)', function () use ($xmltvBody): void {
        $streams = [
            ['stream_id' => 9002, 'name' => 'Canal Pérdido HD', 'stream_icon' => '', 'epg_channel_id' => '', 'category_id' => '101'],
            ['stream_id' => 9003, 'name' => 'CANAL PERDIDO 4K', 'stream_icon' => '', 'epg_channel_id' => '', 'category_id' => '101'],
            ['stream_id' => 9004, 'name' => 'Canal Único', 'stream_icon' => '', 'epg_channel_id' => '', 'category_id' => '101'],
        ];
        $categories = [['category_id' => '101', 'category_name' => 'Test', 'parent_id' => 0]];
        $payload = MetadataIndex::build($streams, $categories, $xmltvBody, strtotime('2026-12-10T06:30:00Z'));
        $a = $payload['channels']['9002']['duplicate_group'] ?? null;
        $b = $payload['channels']['9003']['duplicate_group'] ?? null;
        $c = array_key_exists('duplicate_group', $payload['channels']['9004'])
            ? $payload['channels']['9004']['duplicate_group']
            : 'missing';
        metaCheck(is_string($a) && $a !== '', '9002 duplicate_group missing');
        metaSame($a, $b, 'duplicate group must be shared');
        metaSame(null, $c, 'unique stream must not have a duplicate group');
        metaSame(1, $payload['stats']['duplicate_groups'], 'duplicate_groups');
        metaSame(2, $payload['stats']['duplicate_streams'], 'duplicate_streams');
    });

    metaTest('current/next are null outside the XMLTV schedule', function () use ($fixtures, $xmltvBody): void {
        $payload = MetadataIndex::fromFixtures($fixtures, $xmltvBody, strtotime('2026-12-11T00:00:00Z'));
        metaSame(null, $payload['channels']['1001']['current'], 'current after schedule');
        metaSame(null, $payload['channels']['1001']['next'], 'next after schedule');
        metaSame(0, $payload['stats']['with_current'], 'no current');
        metaSame(0, $payload['stats']['with_next'], 'no next');
    });

    metaTest('normalization is documented and deterministic', function (): void {
        metaSame('nl npo 1 4k ultra', MetadataIndex::normalizeName('NL┃ NPO 1 4K ULTRA'), 'normalize separators/quality tokens');
        metaSame('canal perdido hd', MetadataIndex::normalizeName('Canal Pérdido HD'), 'normalize accents');
        metaSame('canal perdido', MetadataIndex::coreName('Canal Pérdido HD'), 'core removes HD');
        metaSame('canal perdido', MetadataIndex::coreName('CANAL PERDIDO 4K'), 'core removes 4K');
    });

    metaTest('invalid XMLTV raises an explicit error', function (): void {
        $thrown = false;
        try {
            MetadataIndex::build([], [], '<tv><channel id="broken">');
        } catch (RuntimeException $error) {
            $thrown = true;
            metaCheck(str_contains(strtolower($error->getMessage()), 'malformed'), 'error must say malformed');
        }
        metaCheck($thrown, 'invalid XMLTV must throw');

        $wrongRoot = false;
        try {
            MetadataIndex::build([], [], '<foo></foo>');
        } catch (RuntimeException $error) {
            $wrongRoot = true;
        }
        metaCheck($wrongRoot, 'non-XMLTV root must throw');
    });

    metaTest('well-formed empty XMLTV is tolerated with empty stats', function () use ($fixtures): void {
        $payload = MetadataIndex::fromFixtures($fixtures, '<?xml version="1.0"?><tv></tv>', strtotime('2026-12-10T06:30:00Z'));
        metaSame(4, $payload['stats']['streams'], 'streams remain');
        metaSame(0, $payload['stats']['xmltv_channels'], 'no XMLTV channels');
        metaSame(0, $payload['stats']['xmltv_programmes'], 'no XMLTV programmes');
        metaSame('npo1.nl', $payload['channels']['1001']['epg_id'], 'declared epg_id preserved');
        metaSame(null, $payload['channels']['1001']['current'], 'no current without channels');
    });

    // -----------------------------------------------------------------------
    // Endpoint tests
    // -----------------------------------------------------------------------

    metaTest('metadata.php is disabled by default', function () use ($serverRoot): void {
        metaWithServer($serverRoot, ['XTREAM_METADATA_ENABLED' => '0'], function (string $base): void {
            $response = metaHttp($base . '/metadata.php?username=' . META_USER . '&password=' . META_PASS);
            $payload = metaJson($response, 'metadata disabled');
            metaSame(['error' => 'metadata_disabled'], $payload, 'disabled body');
            metaCheck(str_contains(strtolower($response['headers']['content-type'] ?? ''), 'json'), 'JSON content type');
        });
    });

    metaTest('metadata.php returns the sanitized schema when enabled', function () use ($serverRoot): void {
        metaWithServer($serverRoot, ['XTREAM_METADATA_ENABLED' => '1'], function (string $base): void {
            $response = metaHttp($base . '/metadata.php?username=' . META_USER . '&password=' . META_PASS);
            $payload = metaJson($response, 'metadata enabled');
            metaExactKeys($payload, ['generated_at', 'channels', 'stats'], 'metadata payload');
            metaCheck(is_string($payload['generated_at']) && $payload['generated_at'] !== '', 'generated_at');
            metaCheck(is_array($payload['channels']) && isset($payload['channels']['1001']), 'channels.1001');
            metaExactKeys($payload['channels']['1001'], ['epg_id', 'logo', 'category', 'current', 'next', 'duplicate_group'], 'metadata channel');
            metaSame('npo1.nl', $payload['channels']['1001']['epg_id'], 'metadata epg_id');
            metaCheck(is_array($payload['stats']), 'stats must be an object');
            metaCheck(!array_key_exists('username', $payload) && !array_key_exists('password', $payload), 'no credentials in response');
            metaCheck(!str_contains($response['body'], 'username=') && !str_contains($response['body'], 'password='), 'no credential query in response');
        });
    });

    metaTest('metadata.php rejects bad credentials without leaking them', function () use ($serverRoot): void {
        metaWithServer($serverRoot, ['XTREAM_METADATA_ENABLED' => '1'], function (string $base): void {
            $response = metaHttp($base . '/metadata.php?username=' . META_USER . '&password=wrong');
            $payload = metaJson($response, 'metadata unauthorized');
            metaSame(['error' => 'unauthorized'], $payload, 'unauthorized body');
        });
    });

    metaTest('invalid XMLTV returns JSON error and player_api keeps working', function () use ($serverRoot, $tmpRoot): void {
        $invalid = $tmpRoot . '/invalid.xmltv';
        file_put_contents($invalid, '<?xml version="1.0"?><tv><channel id="broken">');
        metaWithServer($serverRoot, [
            'XTREAM_METADATA_ENABLED' => '1',
            'XTREAM_XMLTV_FIXTURE' => $invalid,
        ], function (string $base): void {
            $metadata = metaHttp($base . '/metadata.php?username=' . META_USER . '&password=' . META_PASS);
            $payload = metaJson($metadata, 'metadata invalid epg');
            metaCheck(isset($payload['error']) && $payload['error'] === 'epg_unavailable', 'invalid XMLTV must be an explicit epg_unavailable error');
            metaCheck(isset($payload['epg_error']), 'invalid XMLTV must expose an epg_error');
            $player = metaHttp($base . '/player_api.php?username=' . META_USER . '&password=' . META_PASS);
            $playerPayload = metaJson($player, 'player_api after invalid epg');
            metaSame(1, $playerPayload['user_info']['auth'] ?? null, 'player_api must still authenticate');
        });
    });

    metaTest('missing XMLTV returns JSON error and player_api keeps working', function () use ($serverRoot, $tmpRoot): void {
        $missing = $tmpRoot . '/absent.xmltv';
        metaWithServer($serverRoot, [
            'XTREAM_METADATA_ENABLED' => '1',
            'XTREAM_XMLTV_FIXTURE' => $missing,
        ], function (string $base): void {
            $metadata = metaHttp($base . '/metadata.php?username=' . META_USER . '&password=' . META_PASS);
            $payload = metaJson($metadata, 'metadata missing epg');
            metaCheck(isset($payload['error']) && $payload['error'] === 'epg_unavailable', 'missing XMLTV must be an explicit epg_unavailable error');
            metaCheck(isset($payload['epg_error']), 'missing XMLTV must expose an epg_error');
            $player = metaHttp($base . '/player_api.php?username=' . META_USER . '&password=' . META_PASS);
            $playerPayload = metaJson($player, 'player_api after missing epg');
            metaSame(1, $playerPayload['user_info']['auth'] ?? null, 'player_api must still authenticate');
        });
    });

    // -----------------------------------------------------------------------
    // Run
    // -----------------------------------------------------------------------

    $total = count($GLOBALS['metadata_tests']);
    $index = 0;
    echo "TAP version 13\n";
    echo '1..' . $total . "\n";
    foreach ($GLOBALS['metadata_tests'] as [$name, $body]) {
        $index++;
        try {
            $body();
            $GLOBALS['metadata_passed']++;
            echo 'ok ' . $index . ' - ' . $name . "\n";
        } catch (MetadataTestFailure $failure) {
            $GLOBALS['metadata_failed']++;
            echo 'not ok ' . $index . ' - ' . $name . "\n";
            foreach (explode("\n", $failure->getMessage()) as $line) {
                echo '  ' . $line . "\n";
            }
        } catch (Throwable $error) {
            $GLOBALS['metadata_failed']++;
            echo 'not ok ' . $index . ' - ' . $name . "\n";
            echo '  unexpected ' . get_class($error) . ': ' . $error->getMessage() . "\n";
        }
    }
    echo 'PASS ' . $GLOBALS['metadata_passed'] . '/' . $total . "\n";
    $exitCode = $GLOBALS['metadata_failed'] > 0 ? 1 : 0;
} catch (Throwable $error) {
    echo 'not ok - suite bootstrap: ' . $error->getMessage() . "\n";
    echo $error->getFile() . ':' . $error->getLine() . "\n";
    $exitCode = 2;
} finally {
    metaRestoreEnv($savedEnv);
    metaRemoveTree($tmpRoot);
}

exit($exitCode);
