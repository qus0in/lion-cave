package net.likelion.spring4aws.ui.api;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.app.auth.AuthCookieFactory;
import net.likelion.spring4aws.app.auth.AuthResult;
import net.likelion.spring4aws.app.auth.AuthTransportPolicy;
import net.likelion.spring4aws.app.auth.AuthUseCase;
import net.likelion.spring4aws.app.auth.AuthenticatedMember;
import net.likelion.spring4aws.ui.dto.AuthResponse;
import net.likelion.spring4aws.ui.dto.LoginRequest;
import net.likelion.spring4aws.ui.dto.SignupRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthApiController {

    public static final String AUTH_TRANSPORT_HEADER = "X-Auth-Transport";
    public static final String TRANSPORT_BEARER = "bearer";

    private final AuthUseCase authUseCase;
    private final AuthCookieFactory authCookieFactory;
    private final AuthTransportPolicy authTransportPolicy;

    @PostMapping("/signup")
    public ResponseEntity<AuthResponse> signup(
            @Valid @RequestBody SignupRequest request,
            @RequestHeader(name = AUTH_TRANSPORT_HEADER, required = false) String transport
    ) {
        AuthResult result = authUseCase.signup(request.username(), request.password());
        return buildAuthResponse(HttpStatus.CREATED, result, transport);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request,
            @RequestHeader(name = AUTH_TRANSPORT_HEADER, required = false) String transport
    ) {
        AuthResult result = authUseCase.login(request.username(), request.password());
        return buildAuthResponse(HttpStatus.OK, result, transport);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal AuthenticatedMember principal) {
        if (principal != null) {
            authUseCase.logout(principal.memberId(), principal.sessionId());
        }
        ResponseCookie expired = authCookieFactory.createExpiredCookie();
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, expired.toString())
                .build();
    }

    private ResponseEntity<AuthResponse> buildAuthResponse(
            HttpStatus status,
            AuthResult result,
            String transport
    ) {
        ResponseCookie cookie = authCookieFactory.createAccessTokenCookie(
                result.accessToken(),
                result.expiresInSeconds()
        );
        boolean useBearerFallback = authTransportPolicy.allowBearerFallback()
                && TRANSPORT_BEARER.equalsIgnoreCase(transport);
        AuthResponse body = useBearerFallback
                ? AuthResponse.bearerMode(result.memberId(), result.username(), result.accessToken())
                : AuthResponse.cookieMode(result.memberId(), result.username());
        return ResponseEntity.status(status)
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(body);
    }
}
