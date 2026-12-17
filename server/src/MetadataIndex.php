<?php

declare(strict_types=1);

namespace XtreamCompat;

/**
 * Optional metadata/EPG sidecar index (t53).
 *
 * Crosses the panel's live streams with one XMLTV document (the document already
 * resolved by EpgProxy from XTREAM_EPG_URL or the local fixture) and returns:
 *
 *   {
 *     "generated_at": "...",
 *     "channels": {"<stream_id>": {
 *        "epg_id": string|null,
 *        "logo": string|null,
 *        "category": string|null,
 *        "current": {title,start,end,description}|null,
 *        "next":    {title,start,end,description}|null,
 *        "duplicate_group": string|null
 *     }},
 *     "stats": {streams,mapped_epg,with_current,with_next,
 *               duplicate_groups,duplicate_streams,
 *               xmltv_channels,xmltv_programmes}
 *   }
 *
 * This is a new, opt-in sidecar. It does not alter player_api.php, get.php or any
 * Xtream response shape, and it never invents device/model ceilings.
 *
 * Name normalization is only for matching/dedupe:
 *   - Unicode lowercase, common Latin accents transliterated, other non
 *     alphanumerics (separators such as ┃, |, -, ., _) become spaces;
 *   - coreName() additionally drops quality/format tokens (HD, SD, FHD, UHD,
 *     4K, 8K, 1080p, 2160p, HEVC, ...) so "Canal HD" and "Canal 4K" group;
 *   - a stream matches an XMLTV channel by epg_channel_id first, then by exact
 *     normalized name, then by core name, then by a unique suffix match (this
 *     tolerates country prefixes such as "NL┃ NPO 1 4K ULTRA" vs "NPO 1 4K ULTRA").
 *
 * XMLTV is the only metadata source implemented now. TMDB/TVDB/Gracenote would
 * require a key and a new client; they are explicitly not implemented here.
 */
final class MetadataIndex
{
    /** Quality/format suffixes removed for dedupe/matching (not a model ceiling). */
    private const QUALITY_TOKENS = [
        'hd', 'sd', 'fhd', 'uhd', '4k', '8k', '1080p', '2160p', '720p', '480p',
        'hevc', 'h265', 'h264', 'avc',
    ];

    /**
     * @param array<int, array<string, mixed>> $streams
     * @param array<int, array<string, mixed>> $categories
     * @return array<string, mixed>
     */
    public static function build(array $streams, array $categories, string $xmltvBody, ?int $now = null): array
    {
        $now ??= time();
        $parsed = self::parseXmltv($xmltvBody);
        $xmltvChannels = $parsed['channels'];

        $categoryNames = [];
        foreach ($categories as $category) {
            if (!is_array($category)) {
                continue;
            }
            $categoryId = (string) ($category['category_id'] ?? '');
            if ($categoryId !== '') {
                $categoryNames[$categoryId] = (string) ($category['category_name'] ?? '');
            }
        }

        [$byNormalized, $byCore, $byCoreSuffix] = self::buildNameIndexes($xmltvChannels);

        // Duplicate groups from the normalized core name (>= 2 streams).
        $byCoreName = [];
        foreach ($streams as $stream) {
            if (!is_array($stream)) {
                continue;
            }
            $streamId = (string) ($stream['stream_id'] ?? '');
            $core = self::coreName((string) ($stream['name'] ?? ''));
            if ($streamId !== '' && $core !== '') {
                $byCoreName[$core][] = $streamId;
            }
        }
        $duplicateGroups = [];
        $duplicateGroupCount = 0;
        $duplicateStreamCount = 0;
        foreach ($byCoreName as $core => $streamIds) {
            $streamIds = array_values(array_unique($streamIds));
            if (count($streamIds) < 2) {
                continue;
            }
            $duplicateGroupCount++;
            $group = 'dup-' . substr(hash('sha256', (string) $core), 0, 12);
            foreach ($streamIds as $streamId) {
                $duplicateGroups[$streamId] = $group;
            }
            $duplicateStreamCount += count($streamIds);
        }

        $channels = [];
        $mappedEpg = 0;
        $withCurrent = 0;
        $withNext = 0;

        foreach ($streams as $stream) {
            if (!is_array($stream)) {
                continue;
            }
            $streamId = (string) ($stream['stream_id'] ?? '');
            if ($streamId === '') {
                continue;
            }
            $name = (string) ($stream['name'] ?? '');
            $declaredEpgId = trim((string) ($stream['epg_channel_id'] ?? ''));

            $resolvedEpgId = null;
            if ($declaredEpgId !== '' && isset($xmltvChannels[$declaredEpgId])) {
                $resolvedEpgId = $declaredEpgId;
            }
            if ($resolvedEpgId === null) {
                $resolvedEpgId = self::matchChannelByName($name, $byNormalized, $byCore, $byCoreSuffix);
            }
            $epgId = $resolvedEpgId;
            if ($epgId === null && $declaredEpgId !== '') {
                // Declared by the panel but absent from this XMLTV document:
                // still expose the identifier, without current/next data.
                $epgId = $declaredEpgId;
            }

            $xmltvChannel = $resolvedEpgId !== null ? ($xmltvChannels[$resolvedEpgId] ?? null) : null;
            $logo = trim((string) ($stream['stream_icon'] ?? ''));
            if ($logo === '' && $xmltvChannel !== null) {
                $logo = (string) ($xmltvChannel['icon'] ?? '');
            }
            if ($logo === '') {
                $logo = null;
            }

            $categoryId = (string) ($stream['category_id'] ?? '');
            $category = $categoryId !== '' ? ($categoryNames[$categoryId] ?? null) : null;
            if ($category === '') {
                $category = null;
            }

            [$current, $next] = $xmltvChannel !== null
                ? self::currentNext($xmltvChannel['programmes'], $now)
                : [null, null];

            if ($epgId !== null) {
                $mappedEpg++;
            }
            if ($current !== null) {
                $withCurrent++;
            }
            if ($next !== null) {
                $withNext++;
            }

            $channels[$streamId] = [
                'epg_id' => $epgId,
                'logo' => $logo,
                'category' => $category,
                'current' => $current,
                'next' => $next,
                'duplicate_group' => $duplicateGroups[$streamId] ?? null,
            ];
        }

        return [
            'generated_at' => gmdate('c', $now),
            'channels' => $channels,
            'stats' => [
                'streams' => count($channels),
                'mapped_epg' => $mappedEpg,
                'with_current' => $withCurrent,
                'with_next' => $withNext,
                'duplicate_groups' => $duplicateGroupCount,
                'duplicate_streams' => $duplicateStreamCount,
                'xmltv_channels' => count($xmltvChannels),
                'xmltv_programmes' => $parsed['programme_count'],
            ],
        ];
    }

    /** @return array<string, mixed> */
    public static function fromFixtures(Fixtures $fixtures, string $xmltvBody, ?int $now = null): array
    {
        return self::build(
            $fixtures->action('get_live_streams'),
            $fixtures->action('get_live_categories'),
            $xmltvBody,
            $now
        );
    }

    /** Lowercase, accent-free, separator-free form (keeps quality tokens). */
    public static function normalizeName(string $name): string
    {
        $name = trim($name);
        if ($name === '') {
            return '';
        }
        $lower = function_exists('mb_strtolower') ? mb_strtolower($name, 'UTF-8') : strtolower($name);
        $latin = [
            'á' => 'a', 'à' => 'a', 'â' => 'a', 'ä' => 'a', 'ã' => 'a', 'å' => 'a',
            'é' => 'e', 'è' => 'e', 'ê' => 'e', 'ë' => 'e',
            'í' => 'i', 'ì' => 'i', 'î' => 'i', 'ï' => 'i',
            'ó' => 'o', 'ò' => 'o', 'ô' => 'o', 'ö' => 'o', 'õ' => 'o',
            'ú' => 'u', 'ù' => 'u', 'û' => 'u', 'ü' => 'u',
            'ñ' => 'n', 'ç' => 'c', 'ß' => 'ss', 'ý' => 'y', 'ÿ' => 'y',
            'æ' => 'ae', 'ø' => 'o', 'œ' => 'oe', 'đ' => 'd', 'ł' => 'l',
            'ż' => 'z', 'ź' => 'z', 'ś' => 's', 'ć' => 'c', 'ę' => 'e',
            'ą' => 'a', 'č' => 'c', 'š' => 's', 'ž' => 'z', 'ř' => 'r',
            'ě' => 'e', 'ů' => 'u', 'ń' => 'n', 'ő' => 'o', 'ű' => 'u',
            'ğ' => 'g', 'ş' => 's', 'ı' => 'i', 'İ' => 'i',
        ];
        $lower = strtr($lower, $latin);
        if (function_exists('iconv')) {
            $transliterated = @iconv('UTF-8', 'ASCII//TRANSLIT//IGNORE', $lower);
            if (is_string($transliterated) && $transliterated !== '') {
                $lower = $transliterated;
            }
        }
        $lower = preg_replace('/[\x{0300}-\x{036F}]/u', '', $lower) ?? $lower;
        $lower = preg_replace('/[^a-z0-9]+/', ' ', $lower) ?? '';
        $lower = preg_replace('/\s+/', ' ', trim($lower)) ?? '';
        return $lower;
    }

    /** normalizeName() without quality/format tokens (dedupe/match form). */
    public static function coreName(string $name): string
    {
        $normalized = self::normalizeName($name);
        if ($normalized === '') {
            return '';
        }
        $tokens = array_values(array_filter(
            explode(' ', $normalized),
            static fn (string $token): bool => !in_array($token, self::QUALITY_TOKENS, true)
        ));
        return implode(' ', $tokens);
    }

    // -----------------------------------------------------------------------
    // XMLTV parsing
    // -----------------------------------------------------------------------

    /**
     * @return array{channels: array<string, array{id:string,names:array<int,string>,icon:?string,programmes:array<int,array<string,mixed>>}>, programme_count:int}
     */
    private static function parseXmltv(string $body): array
    {
        if (trim($body) === '') {
            throw new \RuntimeException('EPG XMLTV body is empty');
        }
        $previous = libxml_use_internal_errors(true);
        $xml = simplexml_load_string($body, \SimpleXMLElement::class, LIBXML_NONET);
        $errors = libxml_get_errors();
        libxml_clear_errors();
        libxml_use_internal_errors($previous);
        if ($xml === false || $errors !== []) {
            throw new \RuntimeException('EPG XMLTV is malformed');
        }
        if ($xml->getName() !== 'tv') {
            throw new \RuntimeException('EPG XMLTV root is not <tv>');
        }

        $channels = [];
        foreach ($xml->channel as $channel) {
            $id = trim((string) ($channel['id'] ?? ''));
            if ($id === '') {
                continue;
            }
            $names = [];
            foreach ($channel->{'display-name'} as $displayName) {
                $text = trim((string) $displayName);
                if ($text !== '') {
                    $names[] = $text;
                }
            }
            $names = array_values(array_unique($names));
            $icon = null;
            foreach ($channel->icon as $iconElement) {
                $source = trim((string) ($iconElement['src'] ?? ''));
                if ($source !== '') {
                    $icon = $source;
                    break;
                }
            }
            $channels[$id] = [
                'id' => $id,
                'names' => $names,
                'icon' => $icon,
                'programmes' => [],
            ];
        }

        $programmeCount = 0;
        foreach ($xml->programme as $programme) {
            $channelId = trim((string) ($programme['channel'] ?? ''));
            if ($channelId === '' || !isset($channels[$channelId])) {
                continue;
            }
            $start = self::parseXmltvTime((string) ($programme['start'] ?? ''));
            $stop = self::parseXmltvTime((string) ($programme['stop'] ?? ''));
            if ($start === null || $stop === null || $stop <= $start) {
                continue;
            }
            $title = '';
            foreach ($programme->title as $titleElement) {
                $text = trim((string) $titleElement);
                if ($text !== '') {
                    $title = $text;
                    break;
                }
            }
            if ($title === '') {
                continue;
            }
            $description = null;
            foreach ($programme->desc as $descriptionElement) {
                $text = trim((string) $descriptionElement);
                if ($text !== '') {
                    $description = $text;
                    break;
                }
            }
            $channels[$channelId]['programmes'][] = [
                'start' => $start,
                'stop' => $stop,
                'title' => $title,
                'description' => $description,
            ];
            $programmeCount++;
        }
        foreach ($channels as &$channel) {
            usort($channel['programmes'], static fn (array $a, array $b): int => $a['start'] <=> $b['start']);
        }
        unset($channel);

        return ['channels' => $channels, 'programme_count' => $programmeCount];
    }

    private static function parseXmltvTime(string $value): ?int
    {
        $value = trim($value);
        if (preg_match('/^(\d{14})\s*([+-]\d{4})$/', $value, $matches) !== 1) {
            return null;
        }
        $date = \DateTimeImmutable::createFromFormat('YmdHis O', $matches[1] . ' ' . $matches[2]);
        if ($date === false) {
            return null;
        }
        return $date->getTimestamp();
    }

    // -----------------------------------------------------------------------
    // Channel matching
    // -----------------------------------------------------------------------

    /**
     * @param array<string, array{names:array<int,string>}> $channels
     * @return array{0: array<string, array<int,string>>, 1: array<string, array<int,string>>, 2: array<string, array<int,string>>}
     */
    private static function buildNameIndexes(array $channels): array
    {
        $byNormalized = [];
        $byCore = [];
        $byCoreSuffix = [];
        foreach ($channels as $channelId => $channel) {
            foreach ($channel['names'] as $displayName) {
                $normalized = self::normalizeName($displayName);
                if ($normalized !== '') {
                    $byNormalized[$normalized][] = (string) $channelId;
                }
                $core = self::coreName($displayName);
                if ($core === '') {
                    continue;
                }
                $byCore[$core][] = (string) $channelId;
                $tokens = explode(' ', $core);
                $max = min(4, count($tokens));
                for ($length = 2; $length <= $max; $length++) {
                    $suffix = implode(' ', array_slice($tokens, -$length));
                    $byCoreSuffix[$suffix][] = (string) $channelId;
                }
            }
        }
        return [$byNormalized, $byCore, $byCoreSuffix];
    }

    /**
     * @param array<string, array<int,string>> $byNormalized
     * @param array<string, array<int,string>> $byCore
     * @param array<string, array<int,string>> $byCoreSuffix
     */
    private static function matchChannelByName(
        string $name,
        array $byNormalized,
        array $byCore,
        array $byCoreSuffix
    ): ?string {
        $normalized = self::normalizeName($name);
        if ($normalized !== '') {
            $match = self::uniqueIndexMatch($byNormalized, $normalized);
            if ($match !== null) {
                return $match;
            }
        }
        $core = self::coreName($name);
        if ($core === '') {
            return null;
        }
        $match = self::uniqueIndexMatch($byCore, $core);
        if ($match !== null) {
            return $match;
        }
        $tokens = explode(' ', $core);
        $max = min(4, count($tokens));
        for ($length = $max; $length >= 2; $length--) {
            $suffix = implode(' ', array_slice($tokens, -$length));
            $match = self::uniqueIndexMatch($byCoreSuffix, $suffix);
            if ($match !== null) {
                return $match;
            }
        }
        return null;
    }

    /** @param array<string, array<int,string>> $index */
    private static function uniqueIndexMatch(array $index, string $key): ?string
    {
        if (!isset($index[$key])) {
            return null;
        }
        $ids = array_values(array_unique($index[$key]));
        return count($ids) === 1 ? $ids[0] : null;
    }

    // -----------------------------------------------------------------------
    // current / next
    // -----------------------------------------------------------------------

    /**
     * @param array<int, array{start:int,stop:int,title:string,description:?string}> $programmes
     * @return array{0: ?array<string, mixed>, 1: ?array<string, mixed>}
     */
    private static function currentNext(array $programmes, int $now): array
    {
        $current = null;
        $next = null;
        foreach ($programmes as $programme) {
            if ($programme['start'] <= $now && $now < $programme['stop']) {
                $current = $programme;
            } elseif ($current === null && $next === null && $programme['start'] > $now) {
                $next = $programme;
            }
        }
        if ($current !== null) {
            $next = null;
            foreach ($programmes as $programme) {
                if ($programme['start'] > $current['start']) {
                    $next = $programme;
                    break;
                }
            }
        }
        return [self::formatProgramme($current), self::formatProgramme($next)];
    }

    /** @return array<string, mixed>|null */
    private static function formatProgramme(?array $programme): ?array
    {
        if ($programme === null) {
            return null;
        }
        return [
            'title' => (string) $programme['title'],
            'start' => gmdate('c', (int) $programme['start']),
            'end' => gmdate('c', (int) $programme['stop']),
            'description' => $programme['description'],
        ];
    }
}
