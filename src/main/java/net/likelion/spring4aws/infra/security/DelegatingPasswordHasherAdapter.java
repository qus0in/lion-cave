package net.likelion.spring4aws.infra.security;

import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import net.likelion.spring4aws.domain.port.PasswordHasherPort;
import net.likelion.spring4aws.infra.config.properties.AppPasswordProperties;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class DelegatingPasswordHasherAdapter implements PasswordHasherPort {

    private final AppPasswordProperties passwordProperties;
    private final DelegatingPasswordEncoder delegatingPasswordEncoder;

    public DelegatingPasswordHasherAdapter(AppPasswordProperties passwordProperties) {
        this.passwordProperties = passwordProperties;

        PasswordEncoder bcryptEncoder = new BCryptPasswordEncoder(passwordProperties.bcryptStrength());
        AppPasswordProperties.Argon2 argon2Props = passwordProperties.argon2();
        PasswordEncoder argon2Encoder = new Argon2PasswordEncoder(
                argon2Props.saltLength(),
                argon2Props.hashLength(),
                argon2Props.parallelism(),
                argon2Props.memoryKib(),
                argon2Props.iterations()
        );

        Map<String, PasswordEncoder> encoders = Map.of(
                AppPasswordProperties.Algorithm.BCRYPT.encoderId(), bcryptEncoder,
                AppPasswordProperties.Algorithm.ARGON2.encoderId(), argon2Encoder
        );

        DelegatingPasswordEncoder delegating = new DelegatingPasswordEncoder(
                passwordProperties.algorithm().encoderId(),
                encoders
        );
        // Backward compatibility for legacy unprefixed BCrypt hashes ($2a$/$2b$)
        delegating.setDefaultPasswordEncoderForMatches(bcryptEncoder);
        this.delegatingPasswordEncoder = delegating;

        log.info("Initialized DelegatingPasswordHasherAdapter activeAlgorithm={} upgradeOnLogin={}",
                passwordProperties.algorithm().encoderId(), passwordProperties.upgradeOnLogin());
    }

    @Override
    public String encode(String rawPassword) {
        return delegatingPasswordEncoder.encode(rawPassword);
    }

    @Override
    public boolean matches(String rawPassword, String encodedPassword) {
        if (rawPassword == null || encodedPassword == null || encodedPassword.isBlank()) {
            return false;
        }
        return delegatingPasswordEncoder.matches(rawPassword, encodedPassword);
    }

    @Override
    public boolean upgradeEncoding(String encodedPassword) {
        if (!passwordProperties.upgradeOnLogin() || encodedPassword == null || encodedPassword.isBlank()) {
            return false;
        }
        return delegatingPasswordEncoder.upgradeEncoding(encodedPassword);
    }
}
