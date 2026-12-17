<?php

declare(strict_types=1);

namespace XtreamCompat;

/**
 * The wire contract this server promises to Xtream clients.
 *
 * The field lists are the exact key sets of every response object. The contract
 * tests in `tests/contract.php` intentionally repeat them as literals instead of
 * importing these constants, so a change here cannot silently weaken the tests.
 *
 * Types are deliberately the ones real Xtream Codes panels emit, not the
 * convenient ones:
 *   - user_info.auth is an int; the four timestamp/counter fields
 *     (exp_date, max_connections, active_cons, created_at) are strings.
 *   - server_info port fields are strings; timestamp_now is an int; process a bool.
 *   - category_id and the live stream's category_id are strings, parent_id is int 0.
 */
final class Contract
{
    public const AUTH_FAILURE = ['user_info' => ['auth' => 0]];

    public const USER_INFO_FIELDS = [
        'username',
        'password',
        'message',
        'auth',
        'status',
        'exp_date',
        'is_trial',
        'active_cons',
        'created_at',
        'max_connections',
        'allowed_output_formats',
    ];

    public const SERVER_INFO_FIELDS = [
        'url',
        'port',
        'https_port',
        'rtmp_port',
        'server_protocol',
        'timezone',
        'timestamp_now',
        'time_now',
        'process',
    ];

    public const CATEGORY_FIELDS = ['category_id', 'category_name', 'parent_id'];

    public const LIVE_STREAM_FIELDS = [
        'num',
        'name',
        'stream_type',
        'stream_id',
        'stream_icon',
        'epg_channel_id',
        'added',
        'category_id',
        'custom_sid',
        'tv_archive',
        'direct_source',
        'tv_archive_duration',
    ];

    public const VOD_STREAM_FIELDS = [
        'num',
        'name',
        'stream_type',
        'stream_id',
        'stream_icon',
        'rating',
        'rating_5based',
        'added',
        'category_id',
        'container_extension',
        'custom_sid',
        'direct_source',
    ];

    public const SERIES_FIELDS = [
        'num',
        'name',
        'series_id',
        'cover',
        'plot',
        'cast',
        'director',
        'genre',
        'releaseDate',
        'rating',
        'rating_5based',
        'backdrop_path',
        'youtube_trailer',
        'episode_run_time',
        'category_id',
    ];

    public const EPG_LISTING_FIELDS = [
        'id',
        'epg_id',
        'title',
        'lang',
        'start',
        'end',
        'description',
        'channel_id',
        'start_timestamp',
        'stop_timestamp',
    ];

    /** Actions answered from a plain fixture array (with optional category filter). */
    public const LIST_ACTIONS = [
        'get_live_categories' => null,
        'get_live_streams' => 'category_id',
        'get_vod_categories' => null,
        'get_vod_streams' => 'category_id',
        'get_series_categories' => null,
        'get_series' => 'category_id',
    ];

    /** Actions answered by one fixture object keyed by an id parameter. */
    public const INFO_ACTIONS = [
        'get_vod_info' => ['fixture' => 'vod_info', 'parameter' => 'vod_id'],
        'get_series_info' => ['fixture' => 'series_info', 'parameter' => 'series_id'],
    ];

    public static function liveUrl(string $base, string $user, string $pass, int|string $id, string $output = 'ts'): string
    {
        $extension = strtolower($output) === 'm3u8' ? 'm3u8' : 'ts';
        return sprintf(
            '%s/live/%s/%s/%s.%s',
            rtrim($base, '/'),
            rawurlencode($user),
            rawurlencode($pass),
            rawurlencode((string) $id),
            $extension
        );
    }

    public static function movieUrl(string $base, string $user, string $pass, int|string $id, string $extension = 'mkv'): string
    {
        return sprintf(
            '%s/movie/%s/%s/%s.%s',
            rtrim($base, '/'),
            rawurlencode($user),
            rawurlencode($pass),
            rawurlencode((string) $id),
            self::normaliseExtension($extension)
        );
    }

    public static function seriesUrl(string $base, string $user, string $pass, int|string $id, string $extension = 'mp4'): string
    {
        return sprintf(
            '%s/series/%s/%s/%s.%s',
            rtrim($base, '/'),
            rawurlencode($user),
            rawurlencode($pass),
            rawurlencode((string) $id),
            self::normaliseExtension($extension)
        );
    }

    public static function timeshiftUrl(
        string $base,
        string $user,
        string $pass,
        int|string $streamId,
        string $start,
        int $durationMinutes
    ): string {
        return sprintf(
            '%s/streaming/timeshift.php?username=%s&password=%s&stream=%s&start=%s&duration=%d',
            rtrim($base, '/'),
            rawurlencode($user),
            rawurlencode($pass),
            rawurlencode((string) $streamId),
            rawurlencode($start),
            max(0, $durationMinutes)
        );
    }

    public static function xmltvUrl(string $base, string $user, string $pass): string
    {
        return sprintf(
            '%s/xmltv.php?username=%s&password=%s',
            rtrim($base, '/'),
            rawurlencode($user),
            rawurlencode($pass)
        );
    }

    public static function playlistUrl(string $base, string $user, string $pass, string $type = 'm3u_plus', string $output = 'ts'): string
    {
        return sprintf(
            '%s/get.php?username=%s&password=%s&type=%s&output=%s',
            rtrim($base, '/'),
            rawurlencode($user),
            rawurlencode($pass),
            rawurlencode($type),
            rawurlencode($output)
        );
    }

    public static function normaliseExtension(string $extension): string
    {
        $clean = strtolower(preg_replace('/[^A-Za-z0-9]/', '', $extension) ?? '');
        return $clean === '' ? 'mp4' : $clean;
    }
}
