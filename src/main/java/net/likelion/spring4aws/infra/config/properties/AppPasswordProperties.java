package net.likelion.spring4aws.infra.config.properties;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.password")
public record AppPasswordProperties(
        @NotNull Algorithm algorithm,
        @Min(4) @Max(31) int bcryptStrength,
        boolean upgradeOnLogin,
        @NotNull @Valid Argon2 argon2
) {

    public enum Algorithm {
        BCRYPT("bcrypt"),
        ARGON2("argon2");

        private final String encoderId;

        Algorithm(String encoderId) {
            this.encoderId = encoderId;
        }

        public String encoderId() {
            return encoderId;
        }
    }

    public record Argon2(
            @Min(8) @Max(64) int saltLength,
            @Min(16) @Max(64) int hashLength,
            @Min(1) @Max(4) int parallelism,
            @Min(4096) @Max(262144) int memoryKib,
            @Min(1) @Max(10) int iterations
    ) {
    }
}
