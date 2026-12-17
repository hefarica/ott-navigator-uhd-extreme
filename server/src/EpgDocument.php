<?php

declare(strict_types=1);

namespace XtreamCompat;

/**
 * One EPG document result: the body to serve plus the cache/error state that
 * xmltv.php turns into response headers. Immutable and free of secrets (no URL,
 * no credentials, no cache path).
 */
final class EpgDocument
{
    public const STATE_FIXTURE = 'fixture';
    public const STATE_MISS = 'miss';
    public const STATE_HIT = 'hit';
    public const STATE_STALE = 'stale';
    public const STATE_ERROR = 'error';

    public function __construct(
        public readonly string $body,
        public readonly string $state,
        public readonly ?string $error = null,
        public readonly ?int $fetchedAt = null,
        public readonly ?string $staleReason = null
    ) {
    }

    public static function fixture(string $body): self
    {
        return new self($body, self::STATE_FIXTURE);
    }

    public static function fetched(string $body, int $fetchedAt): self
    {
        return new self($body, self::STATE_MISS, null, $fetchedAt);
    }

    public static function cached(string $body, int $fetchedAt): self
    {
        return new self($body, self::STATE_HIT, null, $fetchedAt);
    }

    public static function stale(string $body, int $fetchedAt, string $reason): self
    {
        return new self($body, self::STATE_STALE, null, $fetchedAt, $reason);
    }

    public static function error(string $code): self
    {
        return new self(self::errorXml($code), self::STATE_ERROR, $code);
    }

    public function isError(): bool
    {
        return $this->state === self::STATE_ERROR;
    }

    /** @return array<string, string> headers to send with the XML body */
    public function headers(): array
    {
        if ($this->state === self::STATE_ERROR) {
            return [
                'X-EPG-Cache' => 'ERROR',
                'X-EPG-Error' => (string) $this->error,
            ];
        }
        $headers = ['X-EPG-Cache' => strtoupper($this->state)];
        if ($this->fetchedAt !== null) {
            $headers['X-EPG-Fetched-At'] = gmdate('c', $this->fetchedAt);
        }
        if ($this->state === self::STATE_STALE) {
            $headers['X-EPG-Stale'] = '1';
            if ($this->staleReason !== null && $this->staleReason !== '') {
                $headers['X-EPG-Stale-Reason'] = $this->staleReason;
            }
        }
        return $headers;
    }

    /**
     * Explicit, non-XMLTV error document. Root element is NOT <tv>, so a client
     * can never mistake it for a valid-but-empty EPG.
     */
    public static function errorXml(string $code, ?string $message = null): string
    {
        $code = preg_replace('/[^a-z0-9_]/', '', strtolower($code)) ?: 'internal_error';
        $message ??= self::messageFor($code);
        return '<?xml version="1.0" encoding="UTF-8"?>' . "\n"
            . '<epg-proxy-error code="' . htmlspecialchars($code, ENT_XML1 | ENT_QUOTES, 'UTF-8') . '"'
            . ' generated_at="' . gmdate('c') . '"'
            . ' cache="error">'
            . '<message>' . htmlspecialchars($message, ENT_XML1 | ENT_QUOTES, 'UTF-8') . '</message>'
            . '</epg-proxy-error>' . "\n";
    }

    public static function messageFor(string $code): string
    {
        return match ($code) {
            'upstream_timeout' => 'EPG upstream request timed out',
            'upstream_http_4xx' => 'EPG upstream returned a client error',
            'upstream_http_5xx' => 'EPG upstream returned a server error',
            'upstream_http_3xx' => 'EPG upstream returned an unexpected redirect',
            'upstream_unreachable' => 'EPG upstream could not be reached',
            'upstream_transport_error' => 'EPG upstream transport failed',
            'upstream_too_large' => 'EPG upstream response exceeded the configured size limit',
            'malformed_xml' => 'EPG upstream returned malformed XMLTV',
            'empty_response' => 'EPG upstream returned an empty EPG document',
            'unexpected_root' => 'EPG upstream document is not XMLTV',
            'busy' => 'an EPG fetch is already in progress for this user',
            'bad_config' => 'EPG proxy configuration is invalid',
            'cache_error' => 'EPG cache is not readable or writable',
            default => 'EPG proxy internal error',
        };
    }
}
