package net.likelion.spring4aws.domain.port;

import java.util.Optional;

public interface TokenProviderPort {

    String issueAccessToken(Long memberId, String username, String sessionId);

    Optional<TokenClaims> parseAndVerify(String token);

    long accessExpirationSeconds();
}
