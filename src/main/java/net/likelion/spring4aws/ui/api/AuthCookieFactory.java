package net.likelion.spring4aws.ui.api;

import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.app.auth.AuthCookieConfig;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AuthCookieFactory {

    private final AuthCookieConfig cookieConfig;

    public ResponseCookie createAccessTokenCookie(String token, long maxAgeSeconds) {
        return ResponseCookie.from(cookieConfig.name(), token)
                .httpOnly(cookieConfig.httpOnly())
                .secure(cookieConfig.secure())
                .sameSite(cookieConfig.sameSiteHeaderValue())
                .path(cookieConfig.path())
                .maxAge(maxAgeSeconds)
                .build();
    }

    public ResponseCookie createExpiredCookie() {
        return ResponseCookie.from(cookieConfig.name(), "")
                .httpOnly(cookieConfig.httpOnly())
                .secure(cookieConfig.secure())
                .sameSite(cookieConfig.sameSiteHeaderValue())
                .path(cookieConfig.path())
                .maxAge(0)
                .build();
    }
}
