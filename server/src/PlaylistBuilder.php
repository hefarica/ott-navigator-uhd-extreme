<?php

declare(strict_types=1);

namespace XtreamCompat;

/**
 * Builds the M3U playlist served by `get.php`.
 *
 * Shapes implemented: Xtream `type=m3u_plus` (the one OTT Navigator uses) and the
 * plain `type=m3u` variant. `output=ts|m3u8` selects the live URL extension only;
 * movie and episode URLs keep their fixture `container_extension`.
 *
 * Every `m3u_plus` entry carries the complete Xtream attribute set:
 *   #EXTINF:-1 tvg-id="..." tvg-name="..." tvg-logo="..." group-title="...",Name
 */
final class PlaylistBuilder
{
    public function __construct(
        private readonly Config $config,
        private readonly Fixtures $fixtures
    ) {
    }

    public function build(string $username, string $password, string $type = 'm3u_plus', string $output = 'ts'): string
    {
        $type = in_array($type, ['m3u', 'm3u_plus'], true) ? $type : 'm3u_plus';
        $output = in_array($output, ['ts', 'm3u8'], true) ? $output : 'ts';
        $base = $this->config->publicBaseUrl();
        $plus = $type === 'm3u_plus';

        $lines = [
            '#EXTM3U url-tvg="' . $this->attribute(Contract::xmltvUrl($base, $username, $password)) . '"',
        ];

        $liveCategories = $this->categoryNames('get_live_categories');
        foreach ($this->fixtures->action('get_live_streams') as $stream) {
            if (!is_array($stream)) {
                continue;
            }
            $name = (string) ($stream['name'] ?? '');
            $this->appendEntry(
                $lines,
                $plus,
                [
                    'tvg-id' => (string) ($stream['epg_channel_id'] ?? ''),
                    'tvg-name' => $name,
                    'tvg-logo' => (string) ($stream['stream_icon'] ?? ''),
                    'group-title' => $liveCategories[(string) ($stream['category_id'] ?? '')] ?? '',
                ],
                $name,
                Contract::liveUrl(
                    $base,
                    $username,
                    $password,
                    (string) ($stream['stream_id'] ?? ''),
                    $output
                )
            );
        }

        $vodCategories = $this->categoryNames('get_vod_categories');
        foreach ($this->fixtures->action('get_vod_streams') as $movie) {
            if (!is_array($movie)) {
                continue;
            }
            $name = (string) ($movie['name'] ?? '');
            $this->appendEntry(
                $lines,
                $plus,
                [
                    'tvg-id' => '',
                    'tvg-name' => $name,
                    'tvg-logo' => (string) ($movie['stream_icon'] ?? ''),
                    'group-title' => $vodCategories[(string) ($movie['category_id'] ?? '')] ?? '',
                ],
                $name,
                Contract::movieUrl(
                    $base,
                    $username,
                    $password,
                    (string) ($movie['stream_id'] ?? ''),
                    (string) ($movie['container_extension'] ?? 'mkv')
                )
            );
        }

        $seriesCategories = $this->categoryNames('get_series_categories');
        $seriesInfo = $this->fixtures->action('series_info');
        foreach ($this->fixtures->action('get_series') as $series) {
            if (!is_array($series)) {
                continue;
            }
            $seriesId = (string) ($series['series_id'] ?? '');
            $seriesName = (string) ($series['name'] ?? '');
            $episodesBySeason = $seriesInfo[$seriesId]['episodes'] ?? [];
            if (!is_array($episodesBySeason)) {
                continue;
            }
            foreach ($episodesBySeason as $seasonNumber => $episodes) {
                if (!is_array($episodes)) {
                    continue;
                }
                foreach ($episodes as $episode) {
                    if (!is_array($episode)) {
                        continue;
                    }
                    $episodeNumber = (string) ($episode['episode_num'] ?? '');
                    $episodeTitle = (string) ($episode['title'] ?? '');
                    $display = trim(sprintf(
                        '%s S%02dE%02d %s',
                        $seriesName,
                        (int) $seasonNumber,
                        (int) $episodeNumber,
                        $episodeTitle
                    ));
                    $this->appendEntry(
                        $lines,
                        $plus,
                        [
                            'tvg-id' => '',
                            'tvg-name' => $seriesName,
                            'tvg-logo' => (string) ($series['cover'] ?? ''),
                            'group-title' => $seriesCategories[(string) ($series['category_id'] ?? '')] ?? '',
                        ],
                        $display,
                        Contract::seriesUrl(
                            $base,
                            $username,
                            $password,
                            (string) ($episode['id'] ?? ''),
                            (string) ($episode['container_extension'] ?? 'mp4')
                        )
                    );
                }
            }
        }

        return implode("\n", $lines) . "\n";
    }

    /**
     * @param array<int, string> $lines
     * @param array<string, string> $attributes
     */
    private function appendEntry(array &$lines, bool $plus, array $attributes, string $displayName, string $url): void
    {
        if ($plus) {
            $lines[] = sprintf(
                '#EXTINF:-1 tvg-id="%s" tvg-name="%s" tvg-logo="%s" group-title="%s",%s',
                $this->attribute($attributes['tvg-id'] ?? ''),
                $this->attribute($attributes['tvg-name'] ?? ''),
                $this->attribute($attributes['tvg-logo'] ?? ''),
                $this->attribute($attributes['group-title'] ?? ''),
                $this->displayName($displayName)
            );
        } else {
            $lines[] = '#EXTINF:-1,' . $this->displayName($displayName);
        }
        $lines[] = $url;
    }

    /** @return array<string, string> category_id => category_name */
    private function categoryNames(string $action): array
    {
        $names = [];
        foreach ($this->fixtures->action($action) as $category) {
            if (!is_array($category)) {
                continue;
            }
            $id = (string) ($category['category_id'] ?? '');
            $name = (string) ($category['category_name'] ?? '');
            if ($id !== '' && $name !== '') {
                $names[$id] = $name;
            }
        }
        return $names;
    }

    private function attribute(string $value): string
    {
        $clean = str_replace(["\r", "\n", '"'], [' ', ' ', "'"], $value);
        return $clean;
    }

    private function displayName(string $value): string
    {
        $clean = str_replace(["\r", "\n"], ' ', $value);
        return $clean === '' ? 'unknown' : $clean;
    }
}
