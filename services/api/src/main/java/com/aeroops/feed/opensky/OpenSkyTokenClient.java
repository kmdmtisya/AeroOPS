package com.aeroops.feed.opensky;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.time.Instant;

/**
 * OAuth2 client-credentials token exchange against OpenSky Network's real documented auth
 * endpoint. OpenSky's {@code /flights/arrival} and {@code /flights/departure} endpoints —
 * the only ones with real flight-number/route data, which is what this adapter needs — are
 * not usable on the fully-anonymous tier (that tier only covers {@code /states/all}, live
 * aircraft positions with no flight number). A free OpenSky account's API client credentials
 * are required; see {@link OpenSkyFeedProperties} and
 * docs/AEROOPS_EXECUTION_PLAN_PHASE6.md Step 6.7 for exactly how to obtain them.
 *
 * <p>Single-threaded caller (only {@link OpenSkyFeedScheduler} ever calls this, never
 * concurrently with itself), so a plain cached field — no need for a more elaborate
 * thread-safe cache — is sufficient. Not a Spring {@code @Bean}-scoped singleton issue either
 * way, since there is exactly one tenant/one set of credentials configured at a time.
 */
@Component
public class OpenSkyTokenClient {

    private static final String TOKEN_URL =
            "https://auth.opensky-network.org/auth/realms/opensky-network/protocol/openid-connect/token";

    /** Refresh this long before actual expiry, so a token never expires mid-request. */
    private static final long EXPIRY_SAFETY_MARGIN_SECONDS = 30;

    private final RestClient restClient;

    private String cachedToken;
    private Instant cachedTokenExpiresAt = Instant.EPOCH;

    public OpenSkyTokenClient() {
        this.restClient = RestClient.create();
    }

    /** Returns a currently-valid bearer token, fetching or refreshing it from OpenSky as needed. */
    public String getAccessToken(OpenSkyFeedProperties properties) {
        if (cachedToken != null && Instant.now().isBefore(cachedTokenExpiresAt)) {
            return cachedToken;
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", properties.getClientId());
        form.add("client_secret", properties.getClientSecret());

        TokenResponse response = restClient.post()
                .uri(TOKEN_URL)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(TokenResponse.class);

        if (response == null || response.accessToken() == null) {
            throw new IllegalStateException("OpenSky token response did not include an access_token");
        }

        cachedToken = response.accessToken();
        cachedTokenExpiresAt = Instant.now().plusSeconds(
                Math.max(0, response.expiresIn() - EXPIRY_SAFETY_MARGIN_SECONDS));
        return cachedToken;
    }

    private record TokenResponse(
            @JsonProperty("access_token") String accessToken,
            @JsonProperty("expires_in") long expiresIn
    ) {
    }
}
