package com.warkop.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public class TokenRefreshResponse {

    private final String accessToken;
    private final String refreshToken;
    @JsonProperty("expires_in")
    private final long expiresIn;

    public TokenRefreshResponse(String accessToken, String refreshToken, long expiresIn) {
        this.accessToken = accessToken;
        this.refreshToken = refreshToken;
        this.expiresIn = expiresIn;
    }

    public String getAccessToken() { return accessToken; }
    public String getRefreshToken() { return refreshToken; }
    public long getExpiresIn() { return expiresIn; }
}
