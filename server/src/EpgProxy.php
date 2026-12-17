<?php

declare(strict_types=1);

namespace XtreamCompat;

/**
 * EPG access point ("proxy") with a TTL disk cache and a per-user concurrency
 * guard.
 *
 * Two source modes:
 *
 *  1. Remote (XTREAM_EPG_URL set): xmltv.php fetches the panel's XMLTV document
 *     through curl, caches it under server/cache/ (hashed key, atomic writes),
 *     serves fresh cache without refetching, and — only when configured with
 *     XTREAM_EPG_STALE_MODE=on-error — serves an expired cache document marked
 *     as STALE when the upstream fails. Failures are explicit EpgDocument errors
 *     (timeout, 4xx/5xx, malformed/empty XML, busy, cache errors), never a
 *     valid-looking empty EPG.
 *
 *  2. Fixture (XTREAM_EPG_URL unset): the original t24 behaviour is preserved for
 *     the offline contract/equivalence suites; the local XMLTV fixture is served
 *     through the legacy string Cache.
 *
 * A per-user flock (UserLock) serializes upstream fetches so a panel with
 * max_connections=1 is never asked for two EPG connections at once. A second
 * simultaneous request either waits briefly and then reads the freshly cached
 * document, or returns an explicit `busy` error; it never fetches in parallel.
 *
 * `get_short_epg` / `get_simple_data_table` remain fixture-backed for now; they
 * are documented as not proxied so the t24 behavior is unchanged.
 */
final class EpgProxy
{
    public const DEFAULT_SHORT_EPG_LIMIT = 10;
    public const DEFAULT_SIMPLE_TABLE_LIMIT = 24;

    private ?Cache $cache;

    public function __construct(
        private readonly Config $config,
        private readonly Fixtures $fixtures,
        ?Cache $cache = null
    ) {
        $this->cache = $cache;
    }

    /**
     * Resolve the EPG document for one user, including cache state / error state.
     */
    public function document(string $username): EpgDocument
    {
        $url = $this->config->epgUrl();
        if ($url === null) {
            return $this->fixtureDocument($username);
        }
        return $this->remoteDocument($username, $url);
    }

    /**
     * Backwards-compatible body accessor used by older callers. The router uses
     * document() so it can emit the cache/error headers; this returns the body
     * (an error document when the proxy failed).
     */
    public function xmltv(string $username): string
    {
        return $this->document($username)->body;
    }

    /** @return array{epg_listings: array<int, array<string, mixed>>} */
    public function shortEpg(string $streamId, int $limit = self::DEFAULT_SHORT_EPG_LIMIT): array
    {
        $response = $this->fixtures->shortEpg($streamId);
        if ($response === []) {
            return ['epg_listings' => []];
        }
        $listings = $response['epg_listings'] ?? [];
        if (!is_array($listings)) {
            $listings = [];
        }
        return ['epg_listings' => array_slice(array_values($listings), 0, max(0, $limit))];
    }

    /** @return array{epg_listings: array<int, array<string, mixed>>} */
    public function simpleDataTable(string $streamId, int $limit = self::DEFAULT_SIMPLE_TABLE_LIMIT): array
    {
        return $this->shortEpg($streamId, $limit);
    }

    public function cache(): Cache
    {
        return $this->cache ??= new Cache($this->config->epgCacheDir());
    }

    public static function errorXml(string $code, ?string $message = null): string
    {
        return EpgDocument::errorXml($code, $message);
    }

    // -----------------------------------------------------------------------
    // Fixture mode (t24 behaviour, offline)
    // -----------------------------------------------------------------------

    private function fixtureDocument(string $username): EpgDocument
    {
        // Honour an explicit XTREAM_XMLTV_FIXTURE (including a deliberately
        // invalid/missing test fixture); otherwise resolve the XMLTV file next to
        // the active panel fixture, preserving the t24 default behaviour.
        $explicitFixture = $this->config->env('XTREAM_XMLTV_FIXTURE');
        $file = $explicitFixture !== null ? $explicitFixture : $this->fixtures->xmltvFile();
        $fileMtime = is_file($file) ? (string) filemtime($file) : '0';
        $cacheKey = 'xmltv-' . $this->fixtures->versionHash() . '-' . hash('sha256', $username) . '-' . $fileMtime;

        $body = $this->cache()->remember($cacheKey, $this->config->cacheTtl(), static function () use ($file): string {
            $xml = @file_get_contents($file);
            if ($xml === false || trim($xml) === '') {
                throw new \RuntimeException('XMLTV fixture is missing or empty: ' . $file);
            }
            $inspection = self::inspectXmltv($xml);
            if (!$inspection['ok']) {
                throw new \RuntimeException('XMLTV fixture is not valid XMLTV: ' . $file . ' (' . $inspection['error'] . ')');
            }
            return $xml;
        });

        return EpgDocument::fixture($body);
    }

    // -----------------------------------------------------------------------
    // Remote mode (t31)
    // -----------------------------------------------------------------------

    private function remoteDocument(string $username, string $url): EpgDocument
    {
        if (preg_match('#^https?://#i', $url) !== 1) {
            return EpgDocument::error('bad_config');
        }

        $key = HttpCache::keyFor($url, $username);
        $cache = new HttpCache(
            $this->config->epgCacheDir(),
            $this->config->cacheTtl(),
            $this->config->epgStaleMode(),
            $this->config->epgStaleMaxAge()
        );

        try {
            $cached = $cache->read($key);
        } catch (\Throwable) {
            return EpgDocument::error('cache_error');
        }
        if ($cached !== null && $cache->isFresh($cached['meta'])) {
            return EpgDocument::cached($cached['body'], (int) $cached['meta']['fetched_at']);
        }

        $lock = null;
        try {
            $lock = UserLock::forUser($cache->lockDirectory(), $username);
            if (!$lock->acquire($this->config->epgLockWaitMs())) {
                return EpgDocument::error('busy');
            }

            // Another request may have filled the cache while we waited for the
            // lock; re-check before touching the upstream again.
            $rechecked = $cache->read($key);
            if ($rechecked !== null) {
                $cached = $rechecked;
                if ($cache->isFresh($cached['meta'])) {
                    return EpgDocument::cached($cached['body'], (int) $cached['meta']['fetched_at']);
                }
            }

            $fetch = $this->fetch($url);
            if (!$fetch['ok']) {
                return $this->failure((string) $fetch['error'], $cached, $cache);
            }

            $inspection = self::inspectXmltv($fetch['body']);
            if (!$inspection['ok']) {
                return $this->failure((string) $inspection['error'], $cached, $cache);
            }

            try {
                $meta = $cache->store($key, $fetch['body'], [
                    'http_status' => (int) $fetch['status'],
                    'content_type' => (string) $fetch['content_type'],
                ]);
            } catch (\Throwable) {
                return EpgDocument::error('cache_error');
            }

            return EpgDocument::fetched($fetch['body'], (int) $meta['fetched_at']);
        } catch (\Throwable) {
            return EpgDocument::error('cache_error');
        } finally {
            $lock?->release();
        }
    }

    /**
     * @param array{body: string, meta: array<string, mixed>}|null $cached
     */
    private function failure(string $code, ?array $cached, HttpCache $cache): EpgDocument
    {
        if ($cached !== null && $cache->canServeStale($cached['meta'])) {
            $fetchedAt = (int) $cached['meta']['fetched_at'];
            $body = self::markStale($cached['body'], $fetchedAt, $code);
            return EpgDocument::stale($body, $fetchedAt, $code);
        }
        return EpgDocument::error($code);
    }

    /**
     * @return array{ok: bool, body: string, status: int, content_type: string, error: string}
     */
    private function fetch(string $url): array
    {
        $failure = static fn (string $code): array => [
            'ok' => false,
            'body' => '',
            'status' => 0,
            'content_type' => '',
            'error' => $code,
        ];
        if (!function_exists('curl_init')) {
            return $failure('upstream_transport_error');
        }

        $timeoutMs = max(1, (int) round($this->config->epgTimeoutSeconds() * 1000));
        $maxBytes = $this->config->epgMaxBytes();
        $body = '';
        $tooLarge = false;
        $handle = curl_init();
        if ($handle === false) {
            return $failure('upstream_transport_error');
        }
        curl_setopt_array($handle, [
            CURLOPT_URL => $url,
            CURLOPT_RETURNTRANSFER => false,
            CURLOPT_FOLLOWLOCATION => true,
            CURLOPT_MAXREDIRS => 3,
            CURLOPT_CONNECTTIMEOUT_MS => min(10000, $timeoutMs),
            CURLOPT_TIMEOUT_MS => $timeoutMs,
            CURLOPT_SSL_VERIFYPEER => !$this->config->epgInsecure(),
            CURLOPT_SSL_VERIFYHOST => $this->config->epgInsecure() ? 0 : 2,
            CURLOPT_USERAGENT => $this->config->epgUserAgent(),
            CURLOPT_ENCODING => '',
            CURLOPT_NOSIGNAL => true,
            CURLOPT_HTTPHEADER => ['Accept: application/xml, text/xml, */*', 'Cache-Control: no-cache'],
            CURLOPT_WRITEFUNCTION => static function ($curl, string $chunk) use (&$body, &$tooLarge, $maxBytes): int {
                if (strlen($body) + strlen($chunk) > $maxBytes) {
                    $tooLarge = true;
                    return 0;
                }
                $body .= $chunk;
                return strlen($chunk);
            },
        ]);
        @curl_exec($handle);
        $status = (int) curl_getinfo($handle, CURLINFO_RESPONSE_CODE);
        $contentType = (string) (curl_getinfo($handle, CURLINFO_CONTENT_TYPE) ?? '');
        $errno = curl_errno($handle);
        $curlError = (string) curl_error($handle);
        curl_close($handle);

        if ($tooLarge) {
            return $failure('upstream_too_large');
        }
        if ($errno !== 0) {
            if ($errno === CURLE_OPERATION_TIMEDOUT || stripos($curlError, 'timed out') !== false) {
                return $failure('upstream_timeout');
            }
            if (in_array($errno, [CURLE_COULDNT_CONNECT, CURLE_COULDNT_RESOLVE_HOST, CURLE_COULDNT_RESOLVE_PROXY], true)) {
                return $failure('upstream_unreachable');
            }
            return $failure('upstream_transport_error');
        }
        if ($status >= 500) {
            return $failure('upstream_http_5xx');
        }
        if ($status >= 400) {
            return $failure('upstream_http_4xx');
        }
        if ($status >= 300) {
            return $failure('upstream_http_3xx');
        }
        if ($status !== 200) {
            return $failure('upstream_transport_error');
        }

        return [
            'ok' => true,
            'body' => $body,
            'status' => $status,
            'content_type' => $contentType,
            'error' => '',
        ];
    }

    /**
     * Validate an XMLTV body: well-formed, root <tv>, at least one <channel>.
     * An empty but well-formed <tv/> is rejected on purpose: it must never look
     * like a successful EPG to the client.
     *
     * @return array{ok: bool, error: string}
     */
    private static function inspectXmltv(string $body): array
    {
        if (trim($body) === '') {
            return ['ok' => false, 'error' => 'empty_response'];
        }
        $previous = libxml_use_internal_errors(true);
        $parsed = simplexml_load_string($body, \SimpleXMLElement::class, LIBXML_NONET);
        $errors = libxml_get_errors();
        libxml_clear_errors();
        libxml_use_internal_errors($previous);

        if ($parsed === false || $errors !== []) {
            return ['ok' => false, 'error' => 'malformed_xml'];
        }
        if ($parsed->getName() !== 'tv') {
            return ['ok' => false, 'error' => 'unexpected_root'];
        }
        if (count($parsed->channel) < 1) {
            return ['ok' => false, 'error' => 'empty_response'];
        }
        return ['ok' => true, 'error' => ''];
    }

    /**
     * Mark a stale cached document: response header (see EpgDocument::headers)
     * plus an XML comment right after the declaration, so even a consumer that
     * ignores headers cannot mistake it for a fresh document.
     */
    private static function markStale(string $body, int $fetchedAt, string $reason): string
    {
        $reason = preg_replace('/[^a-zA-Z0-9_]/', '', $reason) ?: 'upstream_error';
        $comment = '<!-- epg-proxy: stale cache served; fetched_at="' . gmdate('c', $fetchedAt)
            . '"; reason="' . $reason . '" -->';
        if (preg_match('/^\s*<\?xml[^>]*\?>/', $body, $matches) === 1) {
            $declaration = $matches[0];
            return $declaration . "\n" . $comment . substr($body, strlen($declaration));
        }
        return $comment . "\n" . $body;
    }
}
