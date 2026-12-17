package net.likelion.spring4aws.infra.config;

import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.app.auth.AuthCookieConfig;
import net.likelion.spring4aws.infra.config.properties.AppCookieProperties;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AppAuthCookieConfig implements AuthCookieConfig {

    private final AppCookieProperties cookieProperties;

    @Override
    public String name() {
        return cookieProperties.name();
    }

    @Override
    public boolean httpOnly() {
        return cookieProperties.httpOnly();
    }

    @Override
    public boolean secure() {
        return cookieProperties.secure();
    }

    @Override
    public String sameSiteHeaderValue() {
        return cookieProperties.sameSite().headerValue();
    }

    @Override
    public String path() {
        return cookieProperties.path();
    }
}
