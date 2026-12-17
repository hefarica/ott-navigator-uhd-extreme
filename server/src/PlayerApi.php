<?php

declare(strict_types=1);

namespace XtreamCompat;

/**
 * Builds the JSON responses of `player_api.php`.
 *
 * Everything is answered with HTTP 200 (the public router enforces that): a
 * failed login is a 200 with `{"user_info":{"auth":0}}`, not 401, because that is
 * what Xtream clients expect and parse.
 */
final class PlayerApi
{
    public function __construct(
        private readonly Config $config,
        private readonly Fixtures $fixtures,
        private readonly EpgProxy $epg
    ) {
    }

    /**
     * @param array<string, mixed> $request merged query + form parameters
     * @return array<int|string, mixed>
     */
    public function handle(array $request): array
    {
        $username = (string) ($request['username'] ?? '');
        $password = (string) ($request['password'] ?? '');
        $user = $this->fixtures->authenticate($username, $password);
        if ($user === null) {
            return Contract::AUTH_FAILURE;
        }

        $action = (string) ($request['action'] ?? '');
        if ($action === '') {
            return [
                'user_info' => $this->userInfo($user),
                'server_info' => $this->serverInfo(),
            ];
        }

        if (array_key_exists($action, Contract::LIST_ACTIONS)) {
            $rows = $this->fixtures->action($action);
            $filterParameter = Contract::LIST_ACTIONS[$action];
            if ($filterParameter !== null) {
                $rows = $this->filterByCategory($rows, $request, $filterParameter);
            }
            return $rows;
        }

        if (array_key_exists($action, Contract::INFO_ACTIONS)) {
            $definition = Contract::INFO_ACTIONS[$action];
            return $this->fixtures->info(
                $definition['fixture'],
                (string) ($request[$definition['parameter']] ?? '')
            );
        }

        if ($action === 'get_short_epg') {
            return $this->epg->shortEpg(
                (string) ($request['stream_id'] ?? ''),
                $this->limit($request, EpgProxy::DEFAULT_SHORT_EPG_LIMIT)
            );
        }

        if ($action === 'get_simple_data_table') {
            return $this->epg->simpleDataTable(
                (string) ($request['stream_id'] ?? ''),
                $this->limit($request, EpgProxy::DEFAULT_SIMPLE_TABLE_LIMIT)
            );
        }

        // Unknown actions are a 200 with an empty JSON array, matching real panels
        // that answer with `[]` instead of an error object.
        return [];
    }

    /**
     * Captured `panel_api.php` dump replay. The committed synthetic fixture has
     * no panel_api snapshot, so this is [] until a real capture is installed.
     *
     * @return array<int|string, mixed>
     */
    public function panelApi(): array
    {
        return $this->fixtures->panelApi() ?? [];
    }

    /**
     * Exact user_info key set and types (see Contract::USER_INFO_FIELDS).
     *
     * @param array<string, mixed> $user
     * @return array<string, mixed>
     */
    public function userInfo(array $user): array
    {
        $formats = $user['allowed_output_formats'] ?? [];
        if (!is_array($formats)) {
            $formats = [];
        }

        return [
            'username' => (string) ($user['username'] ?? ''),
            'password' => (string) ($user['password'] ?? ''),
            'message' => (string) ($user['message'] ?? ''),
            'auth' => 1,
            'status' => (string) ($user['status'] ?? 'Active'),
            // These four are strings in the Xtream wire format.
            'exp_date' => (string) ($user['exp_date'] ?? ''),
            'is_trial' => (string) ($user['is_trial'] ?? '0'),
            'active_cons' => (string) ($user['active_cons'] ?? '0'),
            'created_at' => (string) ($user['created_at'] ?? ''),
            'max_connections' => (string) ($user['max_connections'] ?? '1'),
            'allowed_output_formats' => array_values(array_map('strval', $formats)),
        ];
    }

    /** @return array<string, mixed> */
    public function serverInfo(): array
    {
        $parts = $this->config->publicBaseParts();
        $server = $this->fixtures->server();

        $protocol = strtolower((string) ($parts['scheme'] ?? $server['server_protocol'] ?? 'http'));
        $url = (string) ($parts['host'] ?? $server['url'] ?? '127.0.0.1');
        // The public base URL is the authority for the served origin, so its
        // explicit port wins; otherwise use the scheme default.
        $port = (string) ($parts['port'] ?? ($protocol === 'https' ? '443' : '80'));
        $timezoneName = (string) $this->config->env('XTREAM_TIMEZONE', (string) ($server['timezone'] ?? 'UTC'));

        try {
            $timezone = new \DateTimeZone($timezoneName);
        } catch (\Exception) {
            $timezoneName = 'UTC';
            $timezone = new \DateTimeZone($timezoneName);
        }
        $now = new \DateTimeImmutable('now', $timezone);

        return [
            'url' => $url,
            'port' => $port,
            'https_port' => (string) $this->config->env('XTREAM_HTTPS_PORT', (string) ($server['https_port'] ?? '443')),
            'rtmp_port' => (string) $this->config->env('XTREAM_RTMP_PORT', (string) ($server['rtmp_port'] ?? '1935')),
            'server_protocol' => $protocol,
            'timezone' => $timezoneName,
            'timestamp_now' => $now->getTimestamp(),
            'time_now' => $now->format('Y-m-d H:i:s'),
            'process' => true,
        ];
    }

    /**
     * @param array<int|string, mixed> $rows
     * @param array<string, mixed>  $request
     * @return array<int|string, mixed>
     */
    private function filterByCategory(array $rows, array $request, string $parameter): array
    {
        $filter = (string) ($request[$parameter] ?? '');
        if ($filter === '') {
            return array_values($rows);
        }
        $filtered = [];
        foreach ($rows as $row) {
            if (is_array($row) && (string) ($row[$parameter] ?? '') === $filter) {
                $filtered[] = $row;
            }
        }
        return $filtered;
    }

    private function limit(array $request, int $default): int
    {
        $value = $request['limit'] ?? null;
        if ($value === null || $value === '') {
            return $default;
        }
        return max(0, (int) $value);
    }
}
