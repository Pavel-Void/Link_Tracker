package io.github.pavelvoid.linktracker.ai.properties;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Getter
@Setter
@NoArgsConstructor
@Validated
@ConfigurationProperties(prefix = "ai-agent.huggingface")
public class HuggingFaceProperties {

    @NotBlank
    private String baseUrl;

    @NotBlank
    private String model;

    @NotBlank
    private String token;

    @Min(1)
    private int maxLength = 180;

    @Min(1)
    private int minLength = 60;

    private boolean doSample = false;
}
