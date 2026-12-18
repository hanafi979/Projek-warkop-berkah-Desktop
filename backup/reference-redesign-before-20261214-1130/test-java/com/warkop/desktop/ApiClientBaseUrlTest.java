package com.warkop.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ApiClientBaseUrlTest {

    @Test
    void defaultsToLocalhostWhenEnvironmentValueIsMissingOrBlank() {
        assertEquals("http://localhost:8080", ApiClient.resolveBaseUrl(null));
        assertEquals("http://localhost:8080", ApiClient.resolveBaseUrl(""));
        assertEquals("http://localhost:8080", ApiClient.resolveBaseUrl("  \t"));
    }

    @Test
    void usesValidEnvironmentUrlAndRemovesTrailingSlash() {
        assertEquals("http://192.168.1.59:8080",
                ApiClient.resolveBaseUrl("http://192.168.1.59:8080/"));
    }

    @Test
    void acceptsHttpsUrl() {
        assertEquals("https://api.example.test:8443/warkop",
                ApiClient.resolveBaseUrl(" https://api.example.test:8443/warkop/ "));
    }

    @Test
    void rejectsMalformedAndUnsupportedUrlsWithoutEchoingTheValue() {
        for (String invalid : new String[] {
                "not-a-url",
                "ftp://api.example.test",
                "http:///missing-host",
                "http://user:pass@api.example.test",
                "http://api.example.test:65536",
                "http://api.example.test/path?token=hidden",
                "https://api.example.test/#fragment"
        }) {
            IllegalArgumentException error = assertThrows(
                    IllegalArgumentException.class,
                    () -> ApiClient.resolveBaseUrl(invalid));
            org.junit.jupiter.api.Assertions.assertFalse(error.getMessage().contains(invalid));
        }
    }
}
