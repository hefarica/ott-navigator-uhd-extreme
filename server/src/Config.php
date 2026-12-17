<?php

declare(strict_types=1);

namespace XtreamCompat;

/**
 * Environment-backed configuration.
 *
 * The server reads plain environment variables (no .env parser, no Composer
 * dotenv package). `.env.example` in the server root documents every variable;
 * export them in the shell before starting the built-in server.
 */
final class Config
{
    public const DEFAULT_PUBLIC_URL = 'http://127.0.0.1:8080';
    public const DEFAULT_CACHE_TTL = 300;

    public function env(string $name, ?string $default = null): ?string
    {
        $value = getenv($name);
        if ($value === false || $value === '') {
            return $default;
        }
        return $value;
    }

    public function fixturesPath(): string
    {
        return (string) $this->env(
            'XTREAM_FIXTURES',
            XTREAM_COMPAT_SERVER_ROOT . '/fixtures/panel.json'
        );
    }

    public function xmltvFixturePath(): string
    {
        return (string) $this->env(
            'XTREAM_XMLTV_FIXTURE',
            XTREAM_COMPAT_SERVER_ROOT . '/fixtures/xmltv.xml'
        );
    }

    public function cacheDir(): string
    {
        return (string) $this->env(
            'XTREAM_CACHE_DIR',
            XTREAM_COMPAT_SERVER_ROOT . '/var/cache'
        );
    }

    /** 0 disables the cache (used by the contract tests for determinism). */
    public function cacheTtl(): int
    {
        return max(0, (int) $this->env('XTREAM_EPG_CACHE_TTL', (string) self::DEFAULT_CACHE_TTL));
    }

    /**
     * Upstream XMLTV URL. When set, xmltv.php proxies the remote panel through
     * the TTL disk cache + per-user lock; when unset the local fixture path is
     * served exactly as in t24 (offline contract tests).
     */
    public function epgUrl(): ?string
    {
        $value = $this->env('XTREAM_EPG_URL');
        if ($value === null || trim($value) === '') {
            return null;
        }
        return trim($value);
    }

    /**
     * EPG cache directory. Defaults to server/cache (git-ignored); the legacy
     * XTREAM_CACHE_DIR is honoured as a fallback so existing tests can point all
     * caches at a temporary directory.
     */
    public function epgCacheDir(): string
    {
        $value = (string) $this->env(
            'XTREAM_EPG_CACHE_DIR',
            $this->env('XTREAM_CACHE_DIR', XTREAM_COMPAT_SERVER_ROOT . '/cache')
        );
        if (!str_starts_with($value, '/') && !preg_match('#^[A-Za-z]:[\\\\/]#', $value)) {
            $value = XTREAM_COMPAT_SERVER_ROOT . '/' . ltrim($value, './\\');
        }
        return rtrim($value, '/\\');
    }

    /** stale policy: `off` (default) or `on-error` (serve expired cache marked STALE). */
    public function epgStaleMode(): string
    {
        $value = strtolower((string) $this->env('XTREAM_EPG_STALE_MODE', 'off'));
        return in_array($value, ['off', 'on-error'], true) ? $value : 'off';
    }

    public function epgStaleMaxAge(): int
    {
        return max(0, (int) $this->env('XTREAM_EPG_STALE_MAX_AGE', '604800'));
    }

    /** Bounded wait for the per-user EPG lock before returning a busy error. */
    public function epgLockWaitMs(): int
    {
        return max(0, (int) $this->env('XTREAM_EPG_LOCK_WAIT_MS', '1500'));
    }

    /** Upstream request timeout in seconds (fractions allowed). */
    public function epgTimeoutSeconds(): float
    {
        $value = (float) $this->env('XTREAM_EPG_TIMEOUT', '20');
        return max(0.1, $value);
    }

    public function epgMaxBytes(): int
    {
        return max(1, (int) $this->env('XTREAM_EPG_MAX_BYTES', '33554432'));
    }

    public function epgInsecure(): bool
    {
        $value = strtolower((string) $this->env('XTREAM_EPG_INSECURE', '0'));
        return in_array($value, ['1', 'true', 'yes'], true);
    }

    public function epgUserAgent(): string
    {
        return (string) $this->env('XTREAM_EPG_USER_AGENT', 'UHDXtreme-epg-proxy/1');
    }

    public function epgLockDir(): string
    {
        return $this->epgCacheDir() . '/locks';
    }

    /**
     * Optional metadata/EPG sidecar endpoint (metadata.php). Opt-in and off by
     * default: it never affects player_api.php/get.php/xmltv.php.
     */
    public function metadataEnabled(): bool
    {
        $value = strtolower((string) $this->env('XTREAM_METADATA_ENABLED', '0'));
        return in_array($value, ['1', 'true', 'yes'], true);
    }

    /**
     * The absolute base clients use to reach this server. It feeds server_info
     * (url/port/protocol) and every playback/M3U URL, so it must match the
     * address the client actually calls. Defaults to the documented
     * `php -S 127.0.0.1:8080 -t public` origin.
     */
    public function publicBaseUrl(): string
    {
        $candidate = rtrim((string) $this->env('XTREAM_PUBLIC_URL', self::DEFAULT_PUBLIC_URL), '/');
        $parts = parse_url($candidate);
        if (
            $parts === false
            || !isset($parts['scheme'], $parts['host'])
            || !in_array(strtolower((string) $parts['scheme']), ['http', 'https'], true)
        ) {
            return self::DEFAULT_PUBLIC_URL;
        }
        return $candidate;
    }

    /** @return array{scheme?: string, host?: string, port?: int, path?: string} */
    public function publicBaseParts(): array
    {
        $parts = parse_url($this->publicBaseUrl());
        return is_array($parts) ? $parts : [];
    }
}
