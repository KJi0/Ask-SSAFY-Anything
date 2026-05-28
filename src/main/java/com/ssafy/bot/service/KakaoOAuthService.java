package com.ssafy.bot.service;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.ssafy.bot.domain.User;
import com.ssafy.bot.exception.KakaoLoginException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class KakaoOAuthService {

    private static final String AUTHORIZE_URL = "https://kauth.kakao.com/oauth/authorize";
    private static final String TOKEN_URL = "https://kauth.kakao.com/oauth/token";
    private static final String USER_INFO_URL = "https://kapi.kakao.com/v2/user/me";

    private final RestClient restClient;
    private final UserService userService;
    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;

    public KakaoOAuthService(
            RestClient.Builder restClientBuilder,
            UserService userService,
            @Value("${app.kakao.client-id}") String clientId,
            @Value("${app.kakao.client-secret:}") String clientSecret,
            @Value("${app.kakao.redirect-uri}") String redirectUri
    ) {
        this.restClient = restClientBuilder.build();
        this.userService = userService;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.redirectUri = redirectUri;
    }

    public String createAuthorizationUrl(String state) {
        validateClientId();

        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(AUTHORIZE_URL)
                .queryParam("response_type", "code")
                .queryParam("client_id", clientId)
                .queryParam("redirect_uri", redirectUri);

        if (state != null && !state.isBlank()) {
            builder.queryParam("state", state);
        }

        return builder.encode().build().toUriString();
    }

    public User login(String code, String requestedRedirectUri) {
        validateClientId();

        KakaoTokenResponse tokenResponse = requestToken(code, resolveRedirectUri(requestedRedirectUri));
        KakaoUserResponse userResponse = requestUserInfo(tokenResponse.accessToken());
        if (userResponse == null || userResponse.id() == null) {
            throw new KakaoLoginException("Kakao user information is empty");
        }

        return userService.findOrCreateKakaoUser(
                String.valueOf(userResponse.id()),
                userResponse.email(),
                userResponse.nickname()
        );
    }

    private KakaoTokenResponse requestToken(String code, String resolvedRedirectUri) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("grant_type", "authorization_code");
        body.add("client_id", clientId);
        body.add("redirect_uri", resolvedRedirectUri);
        body.add("code", code);
        if (clientSecret != null && !clientSecret.isBlank()) {
            body.add("client_secret", clientSecret);
        }

        try {
            KakaoTokenResponse response = restClient.post()
                    .uri(TOKEN_URL)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(body)
                    .retrieve()
                    .body(KakaoTokenResponse.class);

            if (response == null || response.accessToken() == null || response.accessToken().isBlank()) {
                throw new KakaoLoginException("Kakao token response is empty");
            }
            return response;
        } catch (RestClientException e) {
            throw new KakaoLoginException("Failed to request Kakao token", e);
        }
    }

    private KakaoUserResponse requestUserInfo(String accessToken) {
        try {
            return restClient.get()
                    .uri(USER_INFO_URL)
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve()
                    .body(KakaoUserResponse.class);
        } catch (RestClientException e) {
            throw new KakaoLoginException("Failed to request Kakao user information", e);
        }
    }

    private String resolveRedirectUri(String requestedRedirectUri) {
        if (requestedRedirectUri != null && !requestedRedirectUri.isBlank()) {
            return requestedRedirectUri;
        }
        return redirectUri;
    }

    private void validateClientId() {
        if (clientId == null || clientId.isBlank()) {
            throw new KakaoLoginException("KAKAO_REST_API_KEY is not set");
        }
    }

    private record KakaoTokenResponse(
            @JsonProperty("access_token")
            String accessToken
    ) {
    }

    private record KakaoUserResponse(
            Long id,

            @JsonProperty("kakao_account")
            KakaoAccount kakaoAccount,

            KakaoProperties properties
    ) {
        String email() {
            return kakaoAccount == null ? null : kakaoAccount.email();
        }

        String nickname() {
            if (kakaoAccount != null && kakaoAccount.profile() != null
                    && kakaoAccount.profile().nickname() != null) {
                return kakaoAccount.profile().nickname();
            }
            return properties == null ? null : properties.nickname();
        }
    }

    private record KakaoAccount(
            String email,
            KakaoProfile profile
    ) {
    }

    private record KakaoProfile(
            String nickname
    ) {
    }

    private record KakaoProperties(
            String nickname
    ) {
    }
}
