package net.likelion.spring4aws.infra.config;

import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.app.auth.AuthTransportPolicy;
import net.likelion.spring4aws.infra.config.properties.AppJwtProperties;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AppAuthTransportPolicy implements AuthTransportPolicy {

    private final AppJwtProperties jwtProperties;

    @Override
    public boolean allowBearerFallback() {
        return jwtProperties.allowBearerFallback();
    }
}
