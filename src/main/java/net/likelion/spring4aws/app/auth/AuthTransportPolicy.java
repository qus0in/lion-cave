package net.likelion.spring4aws.app.auth;

public interface AuthTransportPolicy {

    String TRANSPORT_HEADER = "X-Auth-Transport";
    String TRANSPORT_BEARER = "bearer";

    boolean allowBearerFallback();
}
