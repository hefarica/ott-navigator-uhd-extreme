<?php

declare(strict_types=1);

namespace XtreamCompat;

/**
 * Read-only access to the synthetic panel snapshot.
 *
 * The snapshot mirrors raw Xtream responses under `actions.*`, so the endpoints
 * can replay captured/real response bodies with almost no transformation. See
 * fixtures/README.md for the schema and the replacement plan (t30).
 */
final class Fixtures
{
    /** @var array<string, mixed> */
    private array $data;

    private string $path;

    private string $hash;

    public function __construct(?string $path = null)
    {
        $config = new Config();
        $this->path = $path ?? $config->fixturesPath();

        $raw = @file_get_contents($this->path);
        if ($raw === false || trim($raw) === '') {
            throw new \RuntimeException('Fixture file is missing or empty: ' . $this->path);
        }
        try {
            $decoded = json_decode($raw, true, 512, JSON_THROW_ON_ERROR);
        } catch (\JsonException $error) {
            throw new \RuntimeException(
                'Fixture file is not valid JSON: ' . $this->path . ' (' . $error->getMessage() . ')'
            );
        }
        if (!is_array($decoded)) {
            throw new \RuntimeException('Fixture file must decode to an object: ' . $this->path);
        }
        foreach (['users', 'server', 'actions'] as $required) {
            if (!array_key_exists($required, $decoded)) {
                throw new \RuntimeException('Fixture is missing the "' . $required . '" section: ' . $this->path);
            }
        }
        $this->data = $decoded;
        $this->hash = hash('sha256', $raw);
    }

    public function path(): string
    {
        return $this->path;
    }

    /** Stable digest of the fixture bytes; used in EPG cache keys. */
    public function versionHash(): string
    {
        return $this->hash;
    }

    /** @return array<string, mixed> */
    public function data(): array
    {
        return $this->data;
    }

    /** @return array<int, array<string, mixed>> */
    public function users(): array
    {
        $users = $this->data['users'] ?? [];
        return is_array($users) ? array_values(array_filter($users, 'is_array')) : [];
    }

    /**
     * Constant-time credential check against the fixture accounts.
     *
     * @return array<string, mixed>|null the fixture user on success, null otherwise
     */
    public function authenticate(string $username, string $password): ?array
    {
        if ($username === '' || $password === '') {
            return null;
        }
        foreach ($this->users() as $user) {
            $storedUser = (string) ($user['username'] ?? '');
            $storedPass = (string) ($user['password'] ?? '');
            if (
                $storedUser !== ''
                && hash_equals($storedUser, $username)
                && hash_equals($storedPass, $password)
            ) {
                return $user;
            }
        }
        return null;
    }

    /** @return array<string, mixed> */
    public function server(): array
    {
        $server = $this->data['server'] ?? [];
        return is_array($server) ? $server : [];
    }

    /**
     * Raw response body for one list/info action, or [] when absent.
     *
     * @return array<int|string, mixed>
     */
    public function action(string $name): array
    {
        $actions = $this->data['actions'] ?? [];
        if (!is_array($actions) || !array_key_exists($name, $actions)) {
            return [];
        }
        $value = $actions[$name];
        return is_array($value) ? $value : [];
    }

    /**
     * One fixture object keyed by an id, e.g. vod_info["2001"].
     *
     * @return array<int|string, mixed>
     */
    public function info(string $fixtureName, string $id): array
    {
        if ($id === '') {
            return [];
        }
        $map = $this->action($fixtureName);
        if (!array_key_exists($id, $map)) {
            return [];
        }
        $value = $map[$id];
        return is_array($value) ? $value : [];
    }

    /** @return array<int|string, mixed> */
    public function shortEpg(string $streamId): array
    {
        return $this->info('short_epg', $streamId);
    }

    /**
     * Captured `panel_api.php` dump, if the active fixture has one.
     *
     * The committed synthetic fixture has no panel_api snapshot, so the endpoint
     * answers [] there. Real-panel captures include the dump and the endpoint
     * replays it verbatim (the t30 capture/equivalence layer).
     *
     * @return array<int|string, mixed>|null
     */
    public function panelApi(): ?array
    {
        $actions = $this->data['actions'] ?? [];
        if (!is_array($actions) || !array_key_exists('panel_api', $actions)) {
            return null;
        }
        $value = $actions['panel_api'];
        return is_array($value) ? $value : null;
    }

    public function xmltvFile(): string
    {
        $relative = (string) ($this->data['xmltv'] ?? 'xmltv.xml');
        if ($relative === '') {
            $relative = 'xmltv.xml';
        }
        if (str_starts_with($relative, '/') || str_starts_with($relative, '\\') || preg_match('#^[A-Za-z]:#', $relative)) {
            return $relative;
        }
        return dirname($this->path) . '/' . ltrim($relative, './\\');
    }
}
