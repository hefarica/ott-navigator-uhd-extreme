<?php

declare(strict_types=1);

namespace XtreamCompat;

/**
 * Tiny file cache used by the EPG proxy.
 *
 * Not a general-purpose cache: values are strings (the XMLTV document), keys are
 * hashed into safe file names, writes are atomic-ish (temp file then rename) and
 * `ttl <= 0` bypasses the cache entirely. The contract tests use TTL 0 so the
 * served document always reflects the fixture on disk.
 */
final class Cache
{
    public function __construct(private readonly string $directory)
    {
    }

    public function directory(): string
    {
        return $this->directory;
    }

    public function remember(string $key, int $ttlSeconds, callable $producer): string
    {
        if ($ttlSeconds <= 0) {
            return (string) $producer();
        }

        $file = $this->pathFor($key);
        if (is_file($file)) {
            $mtime = @filemtime($file);
            if ($mtime !== false && (time() - $mtime) < $ttlSeconds) {
                $cached = @file_get_contents($file);
                if ($cached !== false) {
                    return $cached;
                }
            }
        }

        $value = (string) $producer();
        $this->store($file, $value);
        return $value;
    }

    public function pathFor(string $key): string
    {
        $safe = preg_replace('/[^A-Za-z0-9._-]+/', '-', $key) ?? 'cache';
        $safe = trim($safe, '.-');
        if ($safe === '') {
            $safe = 'cache';
        }
        if (strlen($safe) > 120) {
            $safe = substr($safe, 0, 96) . '-' . substr(hash('sha256', $key), 0, 16);
        }
        return rtrim($this->directory, '/\\') . DIRECTORY_SEPARATOR . $safe . '.cache';
    }

    public function forget(string $key): void
    {
        $file = $this->pathFor($key);
        if (is_file($file)) {
            @unlink($file);
        }
    }

    public function clear(): void
    {
        if (!is_dir($this->directory)) {
            return;
        }
        foreach (glob(rtrim($this->directory, '/\\') . DIRECTORY_SEPARATOR . '*.cache') ?: [] as $file) {
            @unlink($file);
        }
    }

    private function store(string $file, string $value): void
    {
        $directory = dirname($file);
        if (!is_dir($directory) && !@mkdir($directory, 0775, true) && !is_dir($directory)) {
            throw new \RuntimeException('Cache directory is not writable: ' . $directory);
        }
        $temporary = $file . '.' . bin2hex(random_bytes(6)) . '.tmp';
        if (@file_put_contents($temporary, $value) === false) {
            throw new \RuntimeException('Cache write failed: ' . $temporary);
        }
        if (!@rename($temporary, $file)) {
            // Windows rename() refuses to overwrite an existing target.
            @unlink($file);
            if (!@rename($temporary, $file)) {
                @unlink($temporary);
                throw new \RuntimeException('Cache rename failed: ' . $file);
            }
        }
    }
}
