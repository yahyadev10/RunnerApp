package com.pacepilot.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.openai")
public class OpenAiProperties {

    private String apiKey = "";
    private String model = "gpt-4o-mini";
    private String baseUrl = "https://api.openai.com/v1";
    private double temperature = 0.3;
    private int maxToolRounds = 4;

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }
}
