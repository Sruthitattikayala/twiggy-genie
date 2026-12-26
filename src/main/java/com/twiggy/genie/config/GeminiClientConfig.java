package com.twiggy.genie.config;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

/**
 * Configures the Google GenAI Client with an explicit HTTP timeout because
 * Spring AI 2.1.1's GoogleGenAiChatProperties does not expose a timeout option.
 */
@Configuration
public class GeminiClientConfig {

    private static final String GEMINI_API_VERSION = "v1beta";

    @Bean(destroyMethod = "close")
    @ConditionalOnProperty(prefix = "spring.ai.google.genai", name = "api-key")
    public Client googleGenAiClient(
            @Value("${spring.ai.google.genai.api-key}") String apiKey,
            @Value("${app.gemini.timeout-ms:45000}") int timeoutMs
    ) {
        if (!StringUtils.hasText(apiKey)) {
            throw new IllegalStateException("spring.ai.google.genai.api-key (GEMINI_API_KEY) must not be blank");
        }
        int safeTimeoutMs = Math.max(1000, timeoutMs);
        HttpOptions httpOptions = HttpOptions.builder()
                .apiVersion(GEMINI_API_VERSION)
                .timeout(safeTimeoutMs)
                .build();
        return Client.builder()
                .apiKey(apiKey.trim())
                .httpOptions(httpOptions)
                .build();
    }
}
