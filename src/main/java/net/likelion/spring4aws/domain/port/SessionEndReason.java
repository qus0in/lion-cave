package net.likelion.spring4aws.domain.port;

/**
 * Why an authenticated session stopped being valid. {@link #code()} is the wire value shared by the
 * login redirect query ({@code /login?reason=...}) and the SSE {@code session-expired} event payload.
 */
public enum SessionEndReason {

    DUPLICATE_LOGIN("duplicate_login"),
    LOGOUT("logout"),
    EXPIRED("session_expired");

    private final String code;

    SessionEndReason(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
