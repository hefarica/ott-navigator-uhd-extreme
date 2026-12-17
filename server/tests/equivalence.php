<?php

declare(strict_types=1);

/**
 * Real-panel equivalence suite (t30).
 *
 * Replays the reference PHP service against a redacted capture produced by
 * tools/capture_fixtures.php and requires ZERO structural/type differences.
 *
 * Run:
 *     php app/port/server/tests/equivalence.php
 *     php app/port/server/tests/equivalence.php --fixtures=<dir>
 *     php app/port/server/tests/equivalence.php --self-test
 *
 * Normalization rules (documented in docs/PHP.md):
 *   - object key order is irrelevant (keys are sorted);
 *   - numeric strings and numbers are the same value type ("1" == 1);
 *   - float formatting is canonical (4.10 == 4.1, trailing zeros removed);
 *   - server_info.timestamp_now / time_now are dynamic and compared as
 *     "dynamic" markers (key presence is still required);
 *   - M3U playlists compare as structured entries: header attributes, EXTINF
 *     duration/attributes/name, URL path templates (credential segments
 *     normalized), query maps;
 *   - XMLTV compares as a canonical element tree (sorted attributes, trimmed
 *     text, ordered children).
 * Missing or extra keys, array/object shape changes, and value/type changes are
 * failures.
 *
 * When server/fixtures/real is missing/empty (no capture in this environment),
 * the suite prints an explicit BLOCKED message naming the environment variables
 * and the exact capture command, then exits non-zero. It never treats the
 * committed synthetic fixtures as real evidence.
 *
 * Exit codes:
 *   0  all captured endpoints replay with zero differences
 *   1  differences found
 *   2  infrastructure/usage/self-test failure
 *   3  BLOCKED: no real capture available (or synthetic data in fixtures/real)
 */

const EQUIV_USER = 'demo';
const EQUIV_PASS = 'demo';

final class EquivalenceFailure extends RuntimeException
{
}

function eqOut(string $line): void
{
    fwrite(STDOUT, $line . PHP_EOL);
}

function eqErr(string $line): void
{
    fwrite(STDERR, $line . PHP_EOL);
}

function eqUsage(): void
{
    eqOut(implode(PHP_EOL, [
        'Usage: php app/port/server/tests/equivalence.php [options]',
        '',
        '  --fixtures=DIR   capture directory (default server/fixtures/real)',
        '  --self-test      run the normalizer self-tests only (no capture needed)',
        '  --verbose        print every compared endpoint and diff detail',
        '  --help           show this help',
        '',
        'Capture (reads panel credentials from the environment only):',
        '  OTT_XTREAM_URL  OTT_XTREAM_USER  OTT_XTREAM_PASS',
        '  php app/port/server/tools/capture_fixtures.php',
    ]));
}

/** @return array<string, mixed> */
function eqParseOptions(array $argv): array
{
    $options = [
        'help' => false,
        'self_test' => false,
        'verbose' => false,
        'fixtures' => null,
    ];
    foreach (array_slice($argv, 1) as $argument) {
        if ($argument === '--help' || $argument === '-h') {
            $options['help'] = true;
        } elseif ($argument === '--self-test') {
            $options['self_test'] = true;
        } elseif ($argument === '--verbose') {
            $options['verbose'] = true;
        } elseif (str_starts_with($argument, '--fixtures=')) {
            $options['fixtures'] = substr($argument, strlen('--fixtures='));
        } else {
            throw new EquivalenceFailure('Unknown option: ' . $argument);
        }
    }
    if ($options['fixtures'] !== null && trim((string) $options['fixtures']) === '') {
        throw new EquivalenceFailure('--fixtures needs a directory');
    }
    return $options;
}

// ---------------------------------------------------------------------------
// Normalizers
// ---------------------------------------------------------------------------

function eqCanonFloat(float $value): string
{
    if (is_nan($value)) {
        return 'NAN';
    }
    if (is_infinite($value)) {
        return $value > 0 ? 'INF' : '-INF';
    }
    $formatted = rtrim(rtrim(sprintf('%.10F', $value), '0'), '.');
    if ($formatted === '' || $formatted === '-0') {
        return '0';
    }
    return $formatted;
}

function eqCanonNumber(mixed $value): string
{
    if (is_int($value)) {
        return (string) $value;
    }
    $text = is_string($value) ? trim($value) : (string) $value;
    if ($text === '') {
        return '0';
    }
    if (preg_match('/^[+-]?\d+$/', $text) === 1) {
        return ltrim($text, '+');
    }
    return eqCanonFloat((float) $text);
}

/**
 * Canonical JSON tree.
 *
 * @return array<string, mixed>
 */
function eqCanonJson(mixed $value, string $path = '$'): array
{
    // Dynamic fields: required on both sides, value ignored. The public origin
    // (server_info.url/port) depends on the address the capture was taken from,
    // so the port is an identity artifact, not a contract value; the t24 contract
    // suite pins the served port to XTREAM_PUBLIC_URL.
    if (
        $path === '$.server_info.timestamp_now'
        || $path === '$.server_info.time_now'
        || $path === '$.server_info.port'
    ) {
        return ['@scalar' => ['type' => 'dynamic', 'value' => '']];
    }
    if ($value instanceof stdClass) {
        $properties = get_object_vars($value);
        ksort($properties);
        $children = [];
        foreach ($properties as $key => $child) {
            $children[(string) $key] = eqCanonJson($child, $path . '.' . $key);
        }
        return ['@object' => $children];
    }
    if (is_array($value)) {
        $items = [];
        foreach (array_values($value) as $index => $child) {
            $items[] = eqCanonJson($child, $path . '[' . $index . ']');
        }
        return ['@array' => $items];
    }
    if (is_bool($value)) {
        return ['@scalar' => ['type' => 'bool', 'value' => $value]];
    }
    if ($value === null) {
        return ['@scalar' => ['type' => 'null', 'value' => null]];
    }
    if (is_int($value) || is_float($value)) {
        return ['@scalar' => ['type' => 'number', 'value' => eqCanonNumber($value)]];
    }
    if (is_string($value)) {
        $trimmed = trim($value);
        if ($trimmed !== '' && is_numeric($trimmed)) {
            return ['@scalar' => ['type' => 'number', 'value' => eqCanonNumber($trimmed)]];
        }
        return ['@scalar' => ['type' => 'string', 'value' => $value]];
    }
    return ['@scalar' => ['type' => 'unsupported', 'value' => '']];
}

/** @return array<string, mixed> */
function eqCanonJsonString(string $body, string $label): array
{
    try {
        $decoded = json_decode($body, false, 512, JSON_THROW_ON_ERROR);
    } catch (JsonException $error) {
        throw new EquivalenceFailure($label . ': invalid JSON (' . $error->getMessage() . ')');
    }
    return eqCanonJson($decoded);
}

function eqDescribeCanon(mixed $node): string
{
    if (!is_array($node)) {
        return json_encode($node, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES) ?: gettype($node);
    }
    if (array_key_exists('@scalar', $node)) {
        $scalar = $node['@scalar'];
        return $scalar['type'] . '(' . var_export($scalar['value'], true) . ')';
    }
    if (array_key_exists('@object', $node)) {
        return 'object{' . implode(',', array_keys($node['@object'])) . '}';
    }
    if (array_key_exists('@array', $node)) {
        return 'array[' . count($node['@array']) . ']';
    }
    return 'unknown';
}

/**
 * Compare two canonical JSON trees, appending human-readable differences.
 *
 * @param array<int, string> $diffs
 */
function eqCompareCanon(mixed $left, mixed $right, string $path, array &$diffs): void
{
    $leftScalar = is_array($left) && array_key_exists('@scalar', $left);
    $rightScalar = is_array($right) && array_key_exists('@scalar', $right);
    if ($leftScalar || $rightScalar) {
        if (!$leftScalar || !$rightScalar) {
            $diffs[] = $path . ': ' . eqDescribeCanon($left) . ' != ' . eqDescribeCanon($right);
            return;
        }
        $a = $left['@scalar'];
        $b = $right['@scalar'];
        if ($a['type'] !== $b['type'] || $a['value'] !== $b['value']) {
            $diffs[] = $path . ': ' . eqDescribeCanon($left) . ' != ' . eqDescribeCanon($right);
        }
        return;
    }

    $leftObject = is_array($left) && array_key_exists('@object', $left);
    $rightObject = is_array($right) && array_key_exists('@object', $right);
    if ($leftObject || $rightObject) {
        if (!$leftObject || !$rightObject) {
            $diffs[] = $path . ': ' . eqDescribeCanon($left) . ' != ' . eqDescribeCanon($right);
            return;
        }
        $leftKeys = array_keys($left['@object']);
        $rightKeys = array_keys($right['@object']);
        sort($leftKeys);
        sort($rightKeys);
        foreach (array_diff($leftKeys, $rightKeys) as $missing) {
            $diffs[] = $path . '.' . $missing . ': present in capture, missing in replay';
        }
        foreach (array_diff($rightKeys, $leftKeys) as $extra) {
            $diffs[] = $path . '.' . $extra . ': missing in capture, extra in replay';
        }
        foreach (array_intersect($leftKeys, $rightKeys) as $key) {
            eqCompareCanon($left['@object'][$key], $right['@object'][$key], $path . '.' . $key, $diffs);
        }
        return;
    }

    $leftArray = is_array($left) && array_key_exists('@array', $left);
    $rightArray = is_array($right) && array_key_exists('@array', $right);
    if ($leftArray || $rightArray) {
        if (!$leftArray || !$rightArray) {
            $diffs[] = $path . ': ' . eqDescribeCanon($left) . ' != ' . eqDescribeCanon($right);
            return;
        }
        $leftItems = $left['@array'];
        $rightItems = $right['@array'];
        if (count($leftItems) !== count($rightItems)) {
            $diffs[] = $path . ': array length ' . count($leftItems) . ' (capture) != ' . count($rightItems) . ' (replay)';
        }
        $count = min(count($leftItems), count($rightItems));
        for ($index = 0; $index < $count; $index++) {
            eqCompareCanon($leftItems[$index], $rightItems[$index], $path . '[' . $index . ']', $diffs);
        }
        return;
    }

    $diffs[] = $path . ': unsupported canonical node';
}

/**
 * Parse one #EXTINF line into duration/attributes/name.
 *
 * @return array{duration: string, attrs: array<string, string>, name: string}
 */
function eqParseExtinf(string $line): array
{
    $rest = substr($line, strlen('#EXTINF:'));
    if ($rest === false) {
        $rest = '';
    }
    $inQuotes = false;
    $comma = null;
    $length = strlen($rest);
    for ($index = 0; $index < $length; $index++) {
        $character = $rest[$index];
        if ($character === '"') {
            $inQuotes = !$inQuotes;
        } elseif ($character === ',' && !$inQuotes) {
            $comma = $index;
            break;
        }
    }
    $metadata = $comma === null ? $rest : substr($rest, 0, $comma);
    $name = $comma === null ? '' : substr($rest, $comma + 1);
    $duration = '';
    $attributes = [];
    $tokens = preg_split('/\s+/', trim($metadata)) ?: [];
    if ($tokens !== [] && preg_match('/^-?\d+/', $tokens[0]) === 1) {
        $duration = array_shift($tokens);
    }
    $attributeText = implode(' ', $tokens);
    if (preg_match_all('/([A-Za-z0-9_-]+)="([^"]*)"/', $attributeText, $matches, PREG_SET_ORDER) !== false) {
        foreach ($matches as $match) {
            $decoded = html_entity_decode($match[2], ENT_QUOTES | ENT_HTML5, 'UTF-8');
            $attributes[$match[1]] = eqCanonicalUrlValue($decoded);
        }
    }
    ksort($attributes);
    return [
        'duration' => $duration,
        'attrs' => $attributes,
        'name' => trim($name),
    ];
}

/**
 * @return array{path: string, query: array<string, string>}
 */
function eqNormalizeUrl(string $url): array
{
    $parts = parse_url($url);
    if ($parts === false) {
        return ['path' => $url, 'query' => []];
    }
    $path = (string) ($parts['path'] ?? '');
    // Normalize the two credential segments of Xtream playback URLs.
    $path = preg_replace('#^/(live|movie|series)/[^/]+/[^/]+/#', '/$1/<user>/<pass>/', $path) ?? $path;
    $query = [];
    if (isset($parts['query'])) {
        parse_str($parts['query'], $query);
    }
    ksort($query);
    return ['path' => $path, 'query' => $query];
}

/**
 * Canonical form of an attribute value that is an absolute URL (origin is an
 * address artifact: host/port depend on how the panel is reached).
 */
function eqCanonicalUrlValue(string $value): string
{
    if (preg_match('#^https?://#i', $value) !== 1) {
        return $value;
    }
    $normalized = eqNormalizeUrl($value);
    return 'url:' . $normalized['path'] . '?' . http_build_query($normalized['query'], '', '&', PHP_QUERY_RFC3986);
}

/**
 * @return array<string, mixed>
 */
function eqNormalizeM3u(string $body): array
{
    $body = preg_replace('/^\xEF\xBB\xBF/', '', $body) ?? $body;
    $lines = preg_split('/\r\n|\n|\r/', $body) ?: [];
    $header = null;
    $pending = null;
    $entries = [];
    $extraTags = [];

    foreach ($lines as $rawLine) {
        $line = trim($rawLine);
        if ($line === '') {
            continue;
        }
        if (str_starts_with($line, '#EXTM3U')) {
            if ($header === null) {
                $attributes = [];
                $rest = substr($line, strlen('#EXTM3U'));
                if (is_string($rest) && preg_match_all('/([A-Za-z0-9_-]+)="([^"]*)"/', $rest, $matches, PREG_SET_ORDER) !== false) {
                    foreach ($matches as $match) {
                        $decoded = html_entity_decode($match[2], ENT_QUOTES | ENT_HTML5, 'UTF-8');
                        $attributes[$match[1]] = eqCanonicalUrlValue($decoded);
                    }
                }
                ksort($attributes);
                $header = ['attrs' => $attributes];
            } else {
                $extraTags[] = $line;
            }
            continue;
        }
        if (str_starts_with($line, '#EXTINF')) {
            if ($pending !== null) {
                $entries[] = ['extinf' => $pending, 'url' => null];
            }
            $pending = eqParseExtinf($line);
            continue;
        }
        if (str_starts_with($line, '#')) {
            $extraTags[] = $line;
            continue;
        }
        if ($pending !== null) {
            $entries[] = ['extinf' => $pending, 'url' => eqNormalizeUrl($line)];
            $pending = null;
        } else {
            $extraTags[] = 'ORPHAN_URL:' . eqNormalizeUrl($line)['path'];
        }
    }
    if ($pending !== null) {
        $entries[] = ['extinf' => $pending, 'url' => null];
    }

    return [
        'header' => $header,
        'entries' => $entries,
        'extra_tags' => $extraTags,
    ];
}

/**
 * @return array<string, mixed>|null
 */
function eqNormalizeXmltv(string $body): ?array
{
    $previous = libxml_use_internal_errors(true);
    $parsed = simplexml_load_string($body);
    $errors = libxml_get_errors();
    libxml_clear_errors();
    libxml_use_internal_errors($previous);
    if ($parsed === false || $errors !== []) {
        return null;
    }
    return eqXmlElement($parsed);
}

/**
 * @return array<string, mixed>
 */
function eqXmlElement(SimpleXMLElement $element): array
{
    $attributes = [];
    foreach ($element->attributes() as $name => $value) {
        $attributes[(string) $name] = (string) $value;
    }
    ksort($attributes);
    $children = [];
    foreach ($element->children() as $child) {
        $children[] = eqXmlElement($child);
    }
    return [
        'name' => $element->getName(),
        'attrs' => $attributes,
        'text' => trim((string) $element),
        'children' => $children,
    ];
}

/**
 * Deep compare plain normalized structures (M3U/XMLTV canonical forms).
 *
 * @param array<int, string> $diffs
 */
function eqPlainCompare(mixed $left, mixed $right, string $path, array &$diffs): void
{
    if (is_array($left) && is_array($right)) {
        $leftList = array_is_list($left);
        $rightList = array_is_list($right);
        if ($leftList !== $rightList) {
            $diffs[] = $path . ': list/object shape differs';
            return;
        }
        if ($leftList) {
            if (count($left) !== count($right)) {
                $diffs[] = $path . ': length ' . count($left) . ' (capture) != ' . count($right) . ' (replay)';
            }
            $count = min(count($left), count($right));
            for ($index = 0; $index < $count; $index++) {
                eqPlainCompare($left[$index], $right[$index], $path . '[' . $index . ']', $diffs);
            }
            return;
        }
        $leftKeys = array_keys($left);
        $rightKeys = array_keys($right);
        sort($leftKeys);
        sort($rightKeys);
        foreach (array_diff($leftKeys, $rightKeys) as $missing) {
            $diffs[] = $path . '.' . $missing . ': present in capture, missing in replay';
        }
        foreach (array_diff($rightKeys, $leftKeys) as $extra) {
            $diffs[] = $path . '.' . $extra . ': missing in capture, extra in replay';
        }
        foreach (array_intersect($leftKeys, $rightKeys) as $key) {
            eqPlainCompare($left[$key], $right[$key], $path . '.' . $key, $diffs);
        }
        return;
    }
    if ($left !== $right) {
        $diffs[] = $path . ': ' . json_encode($left, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES)
            . ' != ' . json_encode($right, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    }
}

// ---------------------------------------------------------------------------
// Self-test of the normalizers (no capture needed)
// ---------------------------------------------------------------------------

/**
 * @return array<int, array{0: string, 1: string, 2: bool, 3: string}>
 */
function eqSelfTestCases(): array
{
    $m3uEqualA = implode("\r\n", [
        '#EXTM3U url-tvg="http://127.0.0.1/xmltv.php?username=demo&password=demo" x-tvg-url="http://127.0.0.1/xmltv.php"',
        '#EXTINF:-1 tvg-id="a" tvg-name="Channel A" tvg-logo="http://127.0.0.1/a.png" group-title="NL┃ TEST",Channel A',
        'http://127.0.0.1/live/demo/demo/1001.ts',
    ]);
    $m3uEqualB = implode("\n", [
        '#EXTM3U x-tvg-url="http://127.0.0.1/xmltv.php" url-tvg="http://127.0.0.1/xmltv.php?username=demo&password=demo"',
        '#EXTINF:-1  group-title="NL┃ TEST" tvg-logo="http://127.0.0.1/a.png" tvg-name="Channel A" tvg-id="a",Channel A',
        'http://127.0.0.1:80/live/demo/demo/1001.ts',
    ]);
    $m3uDiff = implode("\n", [
        '#EXTM3U url-tvg="http://127.0.0.1/xmltv.php?username=demo&password=demo" x-tvg-url="http://127.0.0.1/xmltv.php"',
        '#EXTINF:-1 tvg-id="a" tvg-name="Channel A" tvg-logo="http://127.0.0.1/a.png",Channel A',
        'http://127.0.0.1/live/demo/demo/1001.ts',
    ]);
    $m3uOriginA = implode("\n", [
        '#EXTM3U url-tvg="http://127.0.0.1:8080/xmltv.php?username=demo&password=demo"',
        '#EXTINF:-1 tvg-id="a" tvg-name="Channel A" tvg-logo="http://127.0.0.1:8080/a.png" group-title="G",Channel A',
        'http://127.0.0.1:8080/live/demo/demo/1001.ts',
    ]);
    $m3uOriginB = implode("\n", [
        '#EXTM3U url-tvg="http://127.0.0.1:9999/xmltv.php?username=demo&password=demo"',
        '#EXTINF:-1 tvg-id="a" tvg-name="Channel A" tvg-logo="http://127.0.0.1:9999/a.png" group-title="G",Channel A',
        'http://127.0.0.1:9999/live/demo/demo/1001.ts',
    ]);
    $xmlA = '<?xml version="1.0" encoding="UTF-8"?><tv><channel id="a" foo="1"><display-name> A </display-name></channel></tv>';
    $xmlB = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<tv>\n  <channel foo=\"1\" id=\"a\"><display-name>A</display-name></channel>\n</tv>\n";
    $xmlDiff = '<?xml version="1.0" encoding="UTF-8"?><tv><channel id="b"><display-name>B</display-name></channel></tv>';

    return [
        ['{"b":1,"a":"2","f":4.10}', '{"a":2,"b":"1","f":4.1}', true, 'JSON key order + numeric string/int + float formatting'],
        ['{"server_info":{"timestamp_now":1,"time_now":"2026-01-01 00:00:00","port":"80"},"x":1}', '{"x":1,"server_info":{"timestamp_now":2,"time_now":"2026-12-31 23:59:59","port":"80"}}', true, 'JSON dynamic server_info timestamps ignored'],
        ['{"server_info":{"port":"80"}}', '{"server_info":{"port":8080}}', true, 'JSON server_info.port is an origin artifact'],
        ['{"a":1}', '{}', false, 'JSON missing key fails'],
        ['{"a":1}', '{"a":1,"b":2}', false, 'JSON extra key fails'],
        ['{"a":true}', '{"a":1}', false, 'JSON bool vs int fails'],
        ['{"a":[]}', '{"a":{}}', false, 'JSON array vs object fails'],
        [$m3uEqualA, $m3uEqualB, true, 'M3U attribute order/line endings survive normalization'],
        [$m3uOriginA, $m3uOriginB, true, 'M3U origin (host/port) differences normalized'],
        [$m3uEqualA, $m3uDiff, false, 'M3U missing EXTINF attribute fails'],
        [$xmlA, $xmlB, true, 'XMLTV attribute order/whitespace normalized'],
        [$xmlA, $xmlDiff, false, 'XMLTV channel identity change fails'],
    ];
}

function eqRunSelfTest(): int
{
    eqOut('== Xtream equivalence normalizer self-test ==');
    $failures = 0;
    $index = 0;
    foreach (eqSelfTestCases() as [$left, $right, $expectedEqual, $label]) {
        $index++;
        $diffs = [];
        try {
            if (str_starts_with(ltrim($left), '{') || str_starts_with(ltrim($left), '[')) {
                $leftCanon = eqCanonJsonString($left, 'left');
                $rightCanon = eqCanonJsonString($right, 'right');
                eqCompareCanon($leftCanon, $rightCanon, '$', $diffs);
            } elseif (str_contains($left, '#EXTM3U')) {
                $diffs = [];
                eqPlainCompare(eqNormalizeM3u($left), eqNormalizeM3u($right), '$m3u', $diffs);
            } else {
                $leftXml = eqNormalizeXmltv($left);
                $rightXml = eqNormalizeXmltv($right);
                if ($leftXml === null || $rightXml === null) {
                    $diffs[] = 'XMLTV failed to parse';
                } else {
                    eqPlainCompare($leftXml, $rightXml, '$xmltv', $diffs);
                }
            }
        } catch (Throwable $error) {
            $diffs[] = 'unexpected: ' . $error->getMessage();
        }
        $equal = $diffs === [];
        if ($equal === $expectedEqual) {
            eqOut('ok ' . $index . ' - ' . $label);
        } else {
            $failures++;
            eqOut('not ok ' . $index . ' - ' . $label . ' (expected '
                . ($expectedEqual ? 'equal' : 'different') . ', got ' . ($equal ? 'equal' : 'different') . ')');
            foreach ($diffs as $diff) {
                eqOut('  ' . $diff);
            }
        }
    }
    if ($failures > 0) {
        eqOut('SELF-TEST FAIL ' . $failures . '/' . $index);
        return 1;
    }
    eqOut('SELF-TEST PASS ' . $index . '/' . $index);
    return 0;
}

// ---------------------------------------------------------------------------
// HTTP + server helpers
// ---------------------------------------------------------------------------

/**
 * @return array{status: int, body: string, content_type: string, error: string}
 */
function eqHttp(string $url): array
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

function eqFreeTcpPort(): int
{
    $socket = @stream_socket_server('tcp://127.0.0.1:0', $errno, $error);
    if ($socket === false) {
        throw new EquivalenceFailure('cannot allocate a loopback port: ' . (string) $error);
    }
    $name = stream_socket_get_name($socket, false);
    fclose($socket);
    if (!is_string($name) || !str_contains($name, ':')) {
        throw new EquivalenceFailure('cannot read the allocated loopback port');
    }
    return (int) substr($name, strrpos($name, ':') + 1);
}

/**
 * @return array<string, mixed>
 */
function eqStartServer(int $port, string $serverRoot, string $panelJson, string $xmltvPath, string $publicBase, string $cacheDir): array
{
    $environment = getenv();
    if (!is_array($environment)) {
        $environment = [];
    }
    $environment['XTREAM_FIXTURES'] = $panelJson;
    $environment['XTREAM_XMLTV_FIXTURE'] = $xmltvPath;
    $environment['XTREAM_CACHE_DIR'] = $cacheDir;
    $environment['XTREAM_EPG_CACHE_TTL'] = '0';
    $environment['XTREAM_PUBLIC_URL'] = $publicBase;

    $stdout = sys_get_temp_dir() . '/xtream-equiv-' . getmypid() . '.out';
    $stderr = sys_get_temp_dir() . '/xtream-equiv-' . getmypid() . '.err';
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
        throw new EquivalenceFailure('proc_open() could not start the PHP built-in server');
    }
    if (isset($pipes[0]) && is_resource($pipes[0])) {
        fclose($pipes[0]);
    }

    $probe = 'http://127.0.0.1:' . $port . '/player_api.php?username=' . EQUIV_USER . '&password=' . EQUIV_PASS;
    $deadline = microtime(true) + 15.0;
    $lastProblem = 'no response';
    while (microtime(true) < $deadline) {
        $response = eqHttp($probe);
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
    eqStopServer(['process' => $process, 'stdout' => $stdout, 'stderr' => $stderr]);
    throw new EquivalenceFailure('replay server did not become ready: ' . $lastProblem
        . ($diagnostics !== '' ? "\n" . $diagnostics : ''));
}

/** @param array<string, mixed> $server */
function eqStopServer(array $server): void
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

function eqRemoveTree(string $path): void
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
            eqRemoveTree($child);
        } else {
            @unlink($child);
        }
    }
    @rmdir($path);
}

/** @return array{0: string, 1: string} */
function eqBlockedMessage(string $fixturesDir, array $problems): array
{
    $lines = [
        'BLOCKED: real-panel fixtures are not available or not valid.',
        '  fixtures directory: ' . $fixturesDir,
    ];
    foreach ($problems as $problem) {
        $lines[] = '  - ' . $problem;
    }
    $lines[] = '';
    $lines[] = '  capture reads these variables from the environment (values are never printed or committed):';
    $lines[] = '    OTT_XTREAM_URL';
    $lines[] = '    OTT_XTREAM_USER';
    $lines[] = '    OTT_XTREAM_PASS';
    $lines[] = '';
    $lines[] = '  exact capture command (PowerShell):';
    $lines[] = "    \$env:OTT_XTREAM_URL='http://<panel-host>:<port>'";
    $lines[] = "    \$env:OTT_XTREAM_USER='<panel-user>'";
    $lines[] = "    \$env:OTT_XTREAM_PASS='<panel-pass>'";
    $lines[] = '    php app/port/server/tools/capture_fixtures.php';
    $lines[] = '';
    $lines[] = '  then replay the equivalence suite:';
    $lines[] = '    php app/port/server/tests/equivalence.php';
    return [implode(PHP_EOL, $lines), 'BLOCKED'];
}

// ---------------------------------------------------------------------------
// Replay comparison
// ---------------------------------------------------------------------------

/**
 * @param array<string, mixed> $entry
 */
function eqReplayUrl(string $base, array $entry, string $user, string $pass): string
{
    $query = ['username' => $user, 'password' => $pass];
    $action = $entry['action'] ?? null;
    if (is_string($action) && $action !== '') {
        $query['action'] = $action;
    }
    $params = $entry['params'] ?? [];
    if (is_array($params)) {
        foreach ($params as $key => $value) {
            if (is_scalar($value)) {
                $query[(string) $key] = (string) $value;
            }
        }
    }
    $endpoint = (string) ($entry['endpoint'] ?? '');
    return rtrim($base, '/') . '/' . $endpoint . '?' . http_build_query($query, '', '&', PHP_QUERY_RFC3986);
}

/**
 * @param array<string, mixed> $entry
 * @return array<int, string>
 */
function eqCompareEntry(string $fixturesDir, string $base, array $entry, string $user, string $pass): array
{
    $diffs = [];
    $id = (string) ($entry['id'] ?? 'entry');
    $bodyFile = (string) ($entry['body_file'] ?? '');
    $capturedPath = $fixturesDir . '/' . ltrim($bodyFile, '/\\');
    $realBase = realpath($fixturesDir);
    $realCaptured = realpath($capturedPath);
    if (
        $realCaptured === false
        || $realBase === false
        || !str_starts_with(str_replace('\\', '/', $realCaptured), rtrim(str_replace('\\', '/', $realBase), '/') . '/')
    ) {
        return [$id . ': captured body is missing or outside the fixtures directory: ' . $bodyFile];
    }
    $captured = @file_get_contents($realCaptured);
    if (!is_string($captured)) {
        return [$id . ': captured body unreadable: ' . $bodyFile];
    }

    $replayUrl = eqReplayUrl($base, $entry, $user, $pass);
    $response = eqHttp($replayUrl);
    if ($response['status'] !== 200) {
        return [$id . ': replay HTTP ' . $response['status'] . ' (' . $response['error'] . ')'];
    }

    $endpoint = (string) ($entry['endpoint'] ?? '');
    if ($endpoint === 'get.php') {
        $left = eqNormalizeM3u($captured);
        $right = eqNormalizeM3u($response['body']);
        eqPlainCompare($left, $right, '$m3u', $diffs);
    } elseif ($endpoint === 'xmltv.php') {
        $left = eqNormalizeXmltv($captured);
        $right = eqNormalizeXmltv($response['body']);
        if ($left === null) {
            $diffs[] = $id . ': captured XMLTV is not well-formed';
        } elseif ($right === null) {
            $diffs[] = $id . ': replayed XMLTV is not well-formed';
        } else {
            eqPlainCompare($left, $right, '$xmltv', $diffs);
        }
    } else {
        try {
            $left = eqCanonJsonString($captured, $id . ' captured');
            $right = eqCanonJsonString($response['body'], $id . ' replay');
            eqCompareCanon($left, $right, '$', $diffs);
        } catch (EquivalenceFailure $failure) {
            $diffs[] = $failure->getMessage();
        }
    }

    return $diffs;
}

// ---------------------------------------------------------------------------
// Main
// ---------------------------------------------------------------------------

$exitCode = 2;
try {
    $options = eqParseOptions($argv);
    if ($options['help']) {
        eqUsage();
        exit(0);
    }

    if ($options['self_test']) {
        exit(eqRunSelfTest());
    }

    require dirname(__DIR__) . '/src/bootstrap.php';

    $serverRoot = dirname(__DIR__);
    $fixturesDir = $options['fixtures'] !== null
        ? (string) $options['fixtures']
        : $serverRoot . '/fixtures/real';
    if (!str_starts_with($fixturesDir, '/') && !preg_match('#^[A-Za-z]:[\\\\/]#', $fixturesDir)) {
        // Relative CLI paths resolve against the current directory.
        $fixturesDir = rtrim((string) getcwd(), '/\\') . '/' . ltrim($fixturesDir, './\\');
    }
    $fixturesDir = rtrim($fixturesDir, '/\\');

    $problems = [];
    $panel = null;
    $manifest = null;
    $panelPath = $fixturesDir . '/panel.json';
    $manifestPath = $fixturesDir . '/manifest.json';
    if (!is_dir($fixturesDir)) {
        $problems[] = 'fixtures directory is missing (run the capture first)';
    } else {
        if (is_file($panelPath)) {
            $panelRaw = @file_get_contents($panelPath);
            $panel = is_string($panelRaw) ? json_decode($panelRaw, true) : null;
            if (!is_array($panel)) {
                $problems[] = 'panel.json is not valid JSON';
            } elseif (($panel['synthetic'] ?? null) !== false) {
                $problems[] = 'panel.json is marked synthetic=true; refusing to treat synthetic fixtures as real-panel evidence';
            } elseif (!isset($panel['users'][0]['username'], $panel['users'][0]['password'])) {
                $problems[] = 'panel.json has no fixture user';
            }
        } else {
            $problems[] = 'panel.json is missing (run the capture first)';
        }
        if (is_file($manifestPath)) {
            $manifestRaw = @file_get_contents($manifestPath);
            $manifest = is_string($manifestRaw) ? json_decode($manifestRaw, true) : null;
            if (!is_array($manifest)) {
                $problems[] = 'manifest.json is not valid JSON';
            } elseif (!isset($manifest['entries']) || !is_array($manifest['entries'])) {
                $problems[] = 'manifest.json has no entries array';
            }
        } else {
            $problems[] = 'manifest.json is missing (run the capture first)';
        }
    }
    if ($problems !== []) {
        [$message] = eqBlockedMessage($fixturesDir, $problems);
        eqErr($message);
        exit(3);
    }

    $user = (string) $panel['users'][0]['username'];
    $pass = (string) $panel['users'][0]['password'];
    $publicBase = (string) ($manifest['panel']['public_base'] ?? '');
    if (!preg_match('#^https?://#i', $publicBase)) {
        $serverBlock = is_array($panel['server'] ?? null) ? $panel['server'] : [];
        $scheme = (string) ($serverBlock['server_protocol'] ?? 'http');
        $host = (string) ($serverBlock['url'] ?? '127.0.0.1');
        $port = (string) ($serverBlock['port'] ?? '80');
        $publicBase = $scheme . '://' . $host . ':' . $port;
    }

    $xmltvRelative = (string) ($panel['xmltv'] ?? 'xmltv.xml');
    $xmltvPath = $xmltvRelative !== '' && (str_starts_with($xmltvRelative, '/') || preg_match('#^[A-Za-z]:[\\\\/]#', $xmltvRelative))
        ? $xmltvRelative
        : $fixturesDir . '/' . ltrim($xmltvRelative !== '' ? $xmltvRelative : 'xmltv.xml', './\\');

    $cacheDir = sys_get_temp_dir() . '/xtream-equiv-cache-' . getmypid() . '-' . bin2hex(random_bytes(4));
    $server = null;

    eqOut('== Xtream real-panel equivalence ==');
    eqOut('fixtures : ' . $fixturesDir);
    eqOut('captured : ' . (string) ($manifest['captured_at'] ?? 'unknown'));
    eqOut('public   : ' . $publicBase);

    try {
        $port = eqFreeTcpPort();
        $server = eqStartServer($port, $serverRoot, $panelPath, $xmltvPath, $publicBase, $cacheDir);
        eqOut('replay   : ' . $server['base'] . ' (public base above)');
        eqOut('');

        $entries = $manifest['entries'];
        $compared = 0;
        $skipped = 0;
        $differences = [];
        $index = 0;
        foreach ($entries as $entry) {
            if (!is_array($entry)) {
                continue;
            }
            $index++;
            $id = (string) ($entry['id'] ?? ('entry-' . $index));
            if (($entry['skipped'] ?? false) === true) {
                $skipped++;
                eqOut('skip ' . $index . ' - ' . $id . ' (' . (string) ($entry['skip_reason'] ?? 'skipped') . ')');
                continue;
            }
            if ((int) ($entry['status'] ?? 0) !== 200) {
                $skipped++;
                eqOut('skip ' . $index . ' - ' . $id . ' (HTTP ' . (int) ($entry['status'] ?? 0) . ')');
                continue;
            }
            $diffs = eqCompareEntry($fixturesDir, $server['base'], $entry, $user, $pass);
            $compared++;
            if ($diffs === []) {
                eqOut('ok ' . $index . ' - ' . $id . ' (' . (int) ($entry['bytes'] ?? 0) . ' bytes)');
            } else {
                eqOut('DIFF ' . $index . ' - ' . $id);
                foreach ($diffs as $diff) {
                    eqOut('  ' . $diff);
                }
                $differences = array_merge($differences, $diffs);
            }
        }

        eqOut('');
        if ($compared === 0) {
            eqErr('BLOCKED: capture has no comparable endpoints (all skipped). Re-run the capture.');
            $exitCode = 3;
        } elseif ($differences !== []) {
            eqOut('FAIL ' . $compared . ' endpoint(s) compared, ' . count($differences) . ' difference(s), ' . $skipped . ' skipped');
            $exitCode = 1;
        } else {
            eqOut('PASS ' . $compared . '/' . $compared . ' endpoint(s), 0 structural/type differences, ' . $skipped . ' skipped');
            $exitCode = 0;
        }
    } finally {
        if (is_array($server)) {
            eqStopServer($server);
        }
        eqRemoveTree($cacheDir);
    }
} catch (EquivalenceFailure $failure) {
    eqErr('ERROR: ' . $failure->getMessage());
    $exitCode = 2;
} catch (Throwable $error) {
    eqErr('ERROR: unexpected ' . get_class($error) . ': ' . $error->getMessage());
    $exitCode = 2;
}

exit($exitCode);
