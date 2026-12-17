<?php

declare(strict_types=1);

namespace XtreamCompat;

/**
 * Disk cache for fetched XMLTV documents.
 *
 * Layout (all under the configured EPG cache directory, default server/cache):
 *   xmltv-<40 hex>.xml         validated XMLTV body
 *   xmltv-<40 hex>.meta.json   metadata (key hash, fetched_at, expires_at, bytes, sha256)
 *
 * The cache key is a SHA-256 of the upstream URL + username, so no credential,
 * username or upstream host ever appears in a file name or in the metadata.
 *
 * Freshness is computed from `fetched_at` against the *current* TTL, so changing
 * XTREAM_EPG_CACHE_TTL applies to existing entries. TTL <= 0 means "always
 * refetch" while the previous body stays available as a stale candidate.
 */
final class HttpCache
{
    public const SCHEMA = 'uhdextreme.epg-cache/1';

    public function __construct(
        private readonly string $directory,
        private readonly int $ttlSeconds,
        private readonly string $staleMode = 'off',
        private readonly int $staleMaxAgeSeconds = 604800
    ) {
    }

    public function directory(): string
    {
        return $this->directory;
    }

    public function ttlSeconds(): int
    {
        return $this->ttlSeconds;
    }

    /** Opaque cache key: no URL/username/host in the key itself. */
    public static function keyFor(string $sourceUrl, string $username): string
    {
        return hash('sha256', 'epg|' . $sourceUrl . '|' . $username);
    }

    /** @return array{body_file: string, meta_file: string} */
    public function filesFor(string $key): array
    {
        $prefix = 'xmltv-' . substr($key, 0, 40);
        return [
            'body_file' => rtrim($this->directory, '/\\') . DIRECTORY_SEPARATOR . $prefix . '.xml',
            'meta_file' => rtrim($this->directory, '/\\') . DIRECTORY_SEPARATOR . $prefix . '.meta.json',
        ];
    }

    /**
     * @return array{body: string, meta: array<string, mixed>}|null
     */
    public function read(string $key): ?array
    {
        $files = $this->filesFor($key);
        if (!is_file($files['meta_file']) || !is_file($files['body_file'])) {
            return null;
        }
        $metaRaw = @file_get_contents($files['meta_file']);
        $body = @file_get_contents($files['body_file']);
        if (!is_string($metaRaw) || !is_string($body)) {
            return null;
        }
        try {
            $meta = json_decode($metaRaw, true, 64, JSON_THROW_ON_ERROR);
        } catch (\JsonException) {
            return null;
        }
        if (!is_array($meta) || ($meta['schema'] ?? null) !== self::SCHEMA || ($meta['key'] ?? null) !== $key) {
            return null;
        }
        if (!isset($meta['fetched_at'], $meta['bytes']) || (int) $meta['bytes'] !== strlen($body)) {
            return null;
        }
        return ['body' => $body, 'meta' => $meta];
    }

    /** @param array<string, mixed> $meta */
    public function isFresh(array $meta, ?int $now = null): bool
    {
        if ($this->ttlSeconds <= 0) {
            return false;
        }
        $fetchedAt = (int) ($meta['fetched_at'] ?? 0);
        $now ??= time();
        return $fetchedAt > 0 && ($now - $fetchedAt) < $this->ttlSeconds;
    }

    /** @param array<string, mixed> $meta */
    public function canServeStale(array $meta, ?int $now = null): bool
    {
        if ($this->staleMode !== 'on-error' || $this->staleMaxAgeSeconds <= 0) {
            return false;
        }
        $fetchedAt = (int) ($meta['fetched_at'] ?? 0);
        if ($fetchedAt <= 0) {
            return false;
        }
        $now ??= time();
        $age = $now - $fetchedAt;
        return $age >= 0 && $age <= $this->staleMaxAgeSeconds;
    }

    /**
     * Store a validated body + metadata atomically (body first, metadata last;
     * a reader only sees an entry when the metadata exists and the byte count
     * matches).
     *
     * @param array<string, mixed> $extra
     * @return array<string, mixed> the metadata written
     */
    public function store(string $key, string $body, array $extra = []): array
    {
        $this->ensureDirectory();
        $files = $this->filesFor($key);
        $now = time();
        $meta = array_merge($extra, [
            'schema' => self::SCHEMA,
            'key' => $key,
            'fetched_at' => $now,
            'expires_at' => $this->ttlSeconds > 0 ? $now + $this->ttlSeconds : $now,
            'bytes' => strlen($body),
            'sha256' => hash('sha256', $body),
        ]);
        $this->writeAtomic($files['body_file'], $body);
        $this->writeAtomic(
            $files['meta_file'],
            json_encode($meta, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES | JSON_THROW_ON_ERROR) . PHP_EOL
        );
        return $meta;
    }

    public function remove(string $key): void
    {
        $files = $this->filesFor($key);
        foreach ([$files['body_file'], $files['meta_file']] as $file) {
            if (is_file($file)) {
                @unlink($file);
            }
        }
    }

    public function ensureDirectory(): void
    {
        $directory = rtrim($this->directory, '/\\');
        if (!is_dir($directory) && !@mkdir($directory, 0775, true) && !is_dir($directory)) {
            throw new \RuntimeException('EPG cache directory is not writable: ' . $directory);
        }
    }

    /** Lock directory next to the cache files (hashed names, no secrets). */
    public function lockDirectory(): string
    {
        return rtrim($this->directory, '/\\') . DIRECTORY_SEPARATOR . 'locks';
    }

    private function writeAtomic(string $path, string $contents): void
    {
        $directory = dirname($path);
        if (!is_dir($directory) && !@mkdir($directory, 0775, true) && !is_dir($directory)) {
            throw new \RuntimeException('EPG cache directory is not writable: ' . $directory);
        }
        $temporary = $path . '.' . bin2hex(random_bytes(6)) . '.tmp';
        if (@file_put_contents($temporary, $contents) === false) {
            throw new \RuntimeException('EPG cache write failed');
        }
        if (!@rename($temporary, $path)) {
            // Windows rename() refuses to overwrite an existing target.
            @unlink($path);
            if (!@rename($temporary, $path)) {
                @unlink($temporary);
                throw new \RuntimeException('EPG cache rename failed');
            }
        }
    }
}
