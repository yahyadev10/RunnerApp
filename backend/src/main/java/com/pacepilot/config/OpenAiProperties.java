package com.pacepilot.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.openai")
public class OpenAiProperties {

    private String apiKey = "";
    private String model = "qwen/qwen3.8-27b";
    private String baseUrl = "https://api.groq.com/openai/v1";
    private double temperature = 0.3;
    private int maxTokens = 4096;
    private int maxToolRounds = 4;
    private int planHorizonWeeks = 2;

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }
}
