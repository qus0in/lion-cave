package net.likelion.spring4aws.app.auth;

public interface AuthTransportPolicy {

    boolean allowBearerFallback();
}
