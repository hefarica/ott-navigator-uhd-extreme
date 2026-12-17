<?php

declare(strict_types=1);

namespace XtreamCompat;

/**
 * Per-user advisory lock around an upstream EPG fetch.
 *
 * Xtream panels advertise `max_connections=1`: a second concurrent EPG fetch for
 * the same user could evict the first one. The proxy takes this lock before
 * touching the upstream, waiting at most a short configured interval. If the
 * lock cannot be acquired in time the caller returns an explicit `busy` error
 * instead of opening a second upstream connection.
 *
 * Lock files live next to the cache and are named from a SHA-256 of the lock
 * scope (no username, URL or credential in the path).
 */
final class UserLock
{
    /** @var resource|null */
    private $handle = null;

    private readonly string $path;

    public function __construct(string $directory, string $scope)
    {
        $directory = rtrim($directory, '/\\');
        if (!is_dir($directory) && !@mkdir($directory, 0775, true) && !is_dir($directory)) {
            throw new \RuntimeException('EPG lock directory is not writable: ' . $directory);
        }
        $this->path = $directory . DIRECTORY_SEPARATOR . 'epg-user-' . hash('sha256', $scope) . '.lock';
    }

    public static function forUser(string $directory, string $username): self
    {
        return new self($directory, 'epg|' . $username);
    }

    /**
     * Try to acquire the lock, waiting at most $waitMillis.
     *
     * Returns false when the lock is still held by another request; the caller
     * must report `busy` and must not fetch upstream.
     */
    public function acquire(int $waitMillis): bool
    {
        $handle = @fopen($this->path, 'c');
        if (!is_resource($handle)) {
            throw new \RuntimeException('Cannot open the EPG lock file');
        }
        $waitMillis = max(0, $waitMillis);
        $deadline = microtime(true) + ($waitMillis / 1000);
        do {
            if (@flock($handle, LOCK_EX | LOCK_NB)) {
                $this->handle = $handle;
                return true;
            }
            if ($waitMillis <= 0) {
                break;
            }
            usleep(20000);
        } while (microtime(true) < $deadline);

        @fclose($handle);
        return false;
    }

    public function release(): void
    {
        if (is_resource($this->handle)) {
            @flock($this->handle, LOCK_UN);
            @fclose($this->handle);
        }
        $this->handle = null;
    }

    public function __destruct()
    {
        $this->release();
    }

    public function path(): string
    {
        return $this->path;
    }
}
