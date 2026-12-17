package net.likelion.spring4aws.app.auth;

public interface AuthCookieConfig {

    String name();

    boolean httpOnly();

    boolean secure();

    String sameSiteHeaderValue();

    String path();
}
