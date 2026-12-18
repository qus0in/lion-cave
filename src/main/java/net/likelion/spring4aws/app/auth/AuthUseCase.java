package net.likelion.spring4aws.app.auth;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.likelion.spring4aws.domain.error.BusinessException;
import net.likelion.spring4aws.domain.error.ErrorCode;
import net.likelion.spring4aws.domain.member.Member;
import net.likelion.spring4aws.domain.member.MemberRepository;
import net.likelion.spring4aws.domain.member.PasswordPolicy;
import net.likelion.spring4aws.domain.member.UsernamePolicy;
import net.likelion.spring4aws.domain.port.ActiveSessionPort;
import net.likelion.spring4aws.domain.port.PasswordHasherPort;
import net.likelion.spring4aws.domain.port.SessionEndReason;
import net.likelion.spring4aws.domain.port.SessionEvictionPublisherPort;
import net.likelion.spring4aws.domain.port.TokenProviderPort;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthUseCase {

    private final MemberRepository memberRepository;
    private final PasswordHasherPort passwordHasherPort;
    private final TokenProviderPort tokenProviderPort;
    private final ActiveSessionPort activeSessionPort;
    private final SessionEvictionPublisherPort sessionEvictionPublisherPort;

    @Transactional
    public AuthResult signup(String rawUsername, String rawPassword) {
        String username = UsernamePolicy.validateAndNormalize(rawUsername);
        PasswordPolicy.validate(rawPassword);

        if (memberRepository.existsByUsername(username)) {
            throw new BusinessException(ErrorCode.CONFLICT, "error.auth.duplicate-username");
        }

        String encodedPassword = passwordHasherPort.encode(rawPassword);
        Member saved;
        try {
            saved = memberRepository.save(Member.register(username, encodedPassword));
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(ErrorCode.CONFLICT, "error.auth.duplicate-username");
        }

        log.info("Member signed up memberId={} username={}", saved.getId(), saved.getUsername());
        return issueSingleSession(saved);
    }

    @Transactional
    public AuthResult login(String rawUsername, String rawPassword) {
        if (rawUsername == null || rawUsername.isBlank() || rawPassword == null || rawPassword.isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "error.auth.invalid-credentials");
        }
        String normalizedUsername = rawUsername.trim();
        Member member = memberRepository.findByUsername(normalizedUsername)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "error.auth.invalid-credentials"));

        if (!passwordHasherPort.matches(rawPassword, member.getPasswordHash())) {
            log.warn("Failed login attempt username={}", normalizedUsername);
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "error.auth.invalid-credentials");
        }

        if (passwordHasherPort.upgradeEncoding(member.getPasswordHash())) {
            member.updatePasswordHash(passwordHasherPort.encode(rawPassword));
            log.info("Upgraded password hash via dirty checking memberId={}", member.getId());
        }

        AuthResult result = issueSingleSession(member);
        log.info("Member logged in memberId={} username={}", member.getId(), member.getUsername());
        return result;
    }

    public void logout(Long memberId, String sessionId) {
        if (memberId == null || sessionId == null || sessionId.isBlank()) {
            return;
        }
        boolean cleared = activeSessionPort.clearIfMatches(memberId, sessionId);
        if (cleared) {
            // Other tabs of this session may still hold an open SSE stream; close them right away.
            publishSessionEvictedQuietly(memberId, sessionId, SessionEndReason.LOGOUT);
        }
        log.info("Member logout memberId={} sessionCleared={}", memberId, cleared);
    }

    private AuthResult issueSingleSession(Member member) {
        String newSessionId = UUID.randomUUID().toString();
        long ttlSeconds = tokenProviderPort.accessExpirationSeconds();
        Optional<String> previousSessionId = activeSessionPort.register(
                member.getId(),
                newSessionId,
                Duration.ofSeconds(ttlSeconds)
        );
        if (previousSessionId.isPresent() && !previousSessionId.get().equals(newSessionId)) {
            log.warn("Duplicate login detected; evicting previous session memberId={}", member.getId());
            publishSessionEvictedQuietly(member.getId(), previousSessionId.get(), SessionEndReason.DUPLICATE_LOGIN);
        }
        String accessToken = tokenProviderPort.issueAccessToken(member.getId(), member.getUsername(), newSessionId);
        return new AuthResult(member.getId(), member.getUsername(), newSessionId, accessToken, ttlSeconds);
    }

    /**
     * The session is already invalid for every new request at this point. The notification only closes
     * streams that are still open, so a broker failure must not fail the login or logout itself.
     */
    private void publishSessionEvictedQuietly(Long memberId, String sessionId, SessionEndReason reason) {
        try {
            sessionEvictionPublisherPort.publishSessionEvicted(memberId, sessionId, reason);
        } catch (RuntimeException ex) {
            log.warn("Failed to publish session eviction memberId={} reason={}", memberId, reason.code(), ex);
        }
    }
}
