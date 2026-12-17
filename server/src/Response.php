<?php

declare(strict_types=1);

namespace XtreamCompat;

/**
 * HTTP responses. Every method pins the status to 200.
 *
 * This is the "always 200" rule of the contract: authentication failure is a
 * JSON body, not a 401; unknown actions and bad parameters are empty bodies, not
 * 404/400. Clients (OTT Navigator included) branch on the body, not the status.
 */
final class Response
{
    public static function json(mixed $data): void
    {
        http_response_code(200);
        header('Content-Type: application/json; charset=utf-8');
        header('Cache-Control: no-store');
        $encoded = json_encode(
            $data,
            JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES | JSON_INVALID_UTF8_SUBSTITUTE
        );
        echo $encoded === false ? 'null' : $encoded;
    }

    public static function text(string $body, string $contentType = 'text/plain; charset=utf-8'): void
    {
        http_response_code(200);
        header('Content-Type: ' . $contentType);
        header('Cache-Control: no-store');
        echo $body;
    }

    /** @param array<string, string> $headers extra response headers (cache/error state) */
    public static function xml(string $body, array $headers = []): void
    {
        http_response_code(200);
        header('Content-Type: application/xml; charset=utf-8');
        header('Cache-Control: no-store');
        foreach ($headers as $name => $value) {
            if (is_string($name) && is_scalar($value)) {
                header($name . ': ' . (string) $value);
            }
        }
        echo $body;
    }
}
