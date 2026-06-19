package com.ssafy.bot.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
public class RestClientConfig {

	@Value("${app.rag.base-url}")
    private String ragBaseUrl;

    @Value("${app.rag.connect-timeout-ms:3000}")
    private long connectTimeoutMs;

    @Value("${app.rag.read-timeout-ms:10000}")
    private long readTimeoutMs;

    @Bean
    public RestClient customRestClient() {
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                .build();

        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMs));

        return RestClient.builder()
                .baseUrl(ragBaseUrl)
                .requestFactory(requestFactory)
                .build();
    }
}