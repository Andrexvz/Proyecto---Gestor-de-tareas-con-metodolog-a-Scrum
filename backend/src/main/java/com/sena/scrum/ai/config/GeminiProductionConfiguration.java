package com.sena.scrum.ai.config;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Validate bound properties, including higher-priority environment overrides. */
@Component
@Profile("prod")
@RequiredArgsConstructor
@Slf4j
public class GeminiProductionConfiguration {
    private final AiProperties properties;

    @PostConstruct
    public void validate() {
        boolean selected = "gemini".equalsIgnoreCase(properties.getProvider())
                || ("auto".equalsIgnoreCase(properties.getProvider())
                    && properties.getGeminiApiKey() != null && !properties.getGeminiApiKey().isBlank());
        if (!selected) return; // Other providers retain their own configuration.
        if (!"gemini-3.5-flash-lite".equals(properties.getGeminiModelFast())
                || !"gemini-3.5-flash-lite".equals(properties.getGeminiModelDeep())
                || !"https://generativelanguage.googleapis.com/v1beta".equals(properties.getGeminiBaseUrl())) {
            // Never include actual configuration values: an invalid URL can contain credentials.
            throw new IllegalStateException("Gemini production configuration differs from the verified model/endpoint. "
                    + "Check AI_MODEL_FAST, AI_MODEL_DEEP, GEMINI_BASE_URL and agile.ai property overrides.");
        }
        log.info("Gemini production configuration verified: gemini-3.5-flash-lite for fast/deep routes");
    }
}
