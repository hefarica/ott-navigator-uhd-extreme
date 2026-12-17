<?php

declare(strict_types=1);

namespace XtreamCompat;

/**
 * Request router for the three public endpoints.
 *
 * The public PHP files are one-liners calling playerApi(), playlist() or xmltv().
 * Every path is wrapped so that even an internal failure stays HTTP 200 with a
 * safe, minimal body; details go to the PHP error log.
 */
final class Router
{
    private const EMPTY_XMLTV = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
        . "<tv generator-info-name=\"uhdextreme synthetic xtream fixture\"></tv>\n";

    private const M3U_CONTENT_TYPE = 'audio/x-mpegurl; charset=utf-8';
    private const EMPTY_PLAYLIST = "#EXTM3U\n";

    private ?Fixtures $fixtures = null;

    private ?PlayerApi $playerApi = null;

    private ?PlaylistBuilder $playlistBuilder = null;

    private ?EpgProxy $epgProxy = null;

    public function __construct(private readonly ?Config $config = null)
    {
    }

    public function playerApi(): void
    {
        try {
            $request = array_merge($_GET, $_POST);
            Response::json($this->api()->handle($request));
        } catch (\Throwable $error) {
            $this->logFailure('player_api', $error);
            Response::json([]);
        }
    }

    public function playlist(): void
    {
        try {
            $request = array_merge($_GET, $_POST);
            $username = (string) ($request['username'] ?? '');
            $password = (string) ($request['password'] ?? '');
            if ($this->fixtures()->authenticate($username, $password) === null) {
                Response::text(self::EMPTY_PLAYLIST, self::M3U_CONTENT_TYPE);
                return;
            }
            $type = (string) ($request['type'] ?? 'm3u_plus');
            $output = (string) ($request['output'] ?? 'ts');
            $body = $this->playlistBuilder()->build($username, $password, $type, $output);
            Response::text($body, self::M3U_CONTENT_TYPE);
        } catch (\Throwable $error) {
            $this->logFailure('get.php', $error);
            Response::text(self::EMPTY_PLAYLIST, self::M3U_CONTENT_TYPE);
        }
    }

    public function xmltv(): void
    {
        try {
            $request = array_merge($_GET, $_POST);
            $username = (string) ($request['username'] ?? '');
            $password = (string) ($request['password'] ?? '');
            if ($this->fixtures()->authenticate($username, $password) === null) {
                Response::xml(self::EMPTY_XMLTV, ['X-EPG-Cache' => 'AUTH_FAILURE']);
                return;
            }
            $document = $this->epg()->document($username);
            Response::xml($document->body, $document->headers());
        } catch (\Throwable $error) {
            $this->logFailure('xmltv.php', $error);
            $code = 'internal_error';
            Response::xml(EpgProxy::errorXml($code), [
                'X-EPG-Cache' => 'ERROR',
                'X-EPG-Error' => $code,
            ]);
        }
    }

    /**
     * Optional metadata/EPG sidecar (t53). Same fixture authentication as the
     * panel; opt-in through XTREAM_METADATA_ENABLED=1. The Xtream endpoints are
     * untouched; this handler never throws to the client and never logs
     * credentials.
     */
    public function metadata(): void
    {
        try {
            $request = array_merge($_GET, $_POST);
            $username = (string) ($request['username'] ?? '');
            $password = (string) ($request['password'] ?? '');
            if ($this->fixtures()->authenticate($username, $password) === null) {
                Response::json(['error' => 'unauthorized']);
                return;
            }
            if (!$this->config()->metadataEnabled()) {
                Response::json(['error' => 'metadata_disabled']);
                return;
            }

            try {
                $document = $this->epg()->document($username);
            } catch (\Throwable $error) {
                $this->logFailure('metadata', $error);
                Response::json([
                    'error' => 'epg_unavailable',
                    'epg_error' => 'epg_exception',
                ]);
                return;
            }
            if ($document->isError()) {
                Response::json([
                    'error' => 'epg_unavailable',
                    'epg_error' => $document->error,
                ]);
                return;
            }

            try {
                $payload = MetadataIndex::fromFixtures($this->fixtures(), $document->body);
            } catch (\RuntimeException $error) {
                $this->logFailure('metadata', $error);
                Response::json([
                    'error' => 'epg_unavailable',
                    'epg_error' => 'invalid_xmltv',
                ]);
                return;
            }
            $payload['channels'] = (object) $payload['channels'];
            Response::json($payload);
        } catch (\Throwable $error) {
            $this->logFailure('metadata', $error);
            Response::json(['error' => 'metadata_failed']);
        }
    }

    /**
     * Captured V2 dump replay (`panel_api.php`). The synthetic fixture has no
     * snapshot, so the body is [] until a real capture is installed; the t30
     * equivalence suite compares the captured dump against this endpoint.
     */
    public function panelApi(): void
    {
        try {
            $request = array_merge($_GET, $_POST);
            $username = (string) ($request['username'] ?? '');
            $password = (string) ($request['password'] ?? '');
            if ($this->fixtures()->authenticate($username, $password) === null) {
                Response::json(Contract::AUTH_FAILURE);
                return;
            }
            Response::json($this->api()->panelApi());
        } catch (\Throwable $error) {
            $this->logFailure('panel_api', $error);
            Response::json([]);
        }
    }

    private function config(): Config
    {
        return $this->config ?? new Config();
    }

    private function fixtures(): Fixtures
    {
        if ($this->fixtures === null) {
            $this->fixtures = new Fixtures($this->config()->fixturesPath());
        }
        return $this->fixtures;
    }

    private function api(): PlayerApi
    {
        if ($this->playerApi === null) {
            $this->playerApi = new PlayerApi($this->config(), $this->fixtures(), $this->epg());
        }
        return $this->playerApi;
    }

    private function playlistBuilder(): PlaylistBuilder
    {
        if ($this->playlistBuilder === null) {
            $this->playlistBuilder = new PlaylistBuilder($this->config(), $this->fixtures());
        }
        return $this->playlistBuilder;
    }

    private function epg(): EpgProxy
    {
        if ($this->epgProxy === null) {
            $this->epgProxy = new EpgProxy(
                $this->config(),
                $this->fixtures(),
                new Cache($this->config()->epgCacheDir())
            );
        }
        return $this->epgProxy;
    }

    private function logFailure(string $endpoint, \Throwable $error): void
    {
        error_log(sprintf(
            '[xtream-compat] %s failed: %s (%s:%d)',
            $endpoint,
            $error->getMessage(),
            $error->getFile(),
            $error->getLine()
        ));
    }
}
