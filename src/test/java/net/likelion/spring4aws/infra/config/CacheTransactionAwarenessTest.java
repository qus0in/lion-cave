package net.likelion.spring4aws.infra.config;

import static org.assertj.core.api.Assertions.assertThat;

import net.likelion.spring4aws.app.auth.AuthUseCase;
import net.likelion.spring4aws.app.member.MemberProfileUseCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.transaction.support.TransactionTemplate;

@Tag("regression")
@SpringBootTest
@DisplayName("트랜잭션 인지 캐시(CacheConfig) 회귀 테스트")
class CacheTransactionAwarenessTest {

    @Autowired
    private AuthUseCase authUseCase;
    @Autowired
    private MemberProfileUseCase memberProfileUseCase;
    @Autowired
    private TransactionTemplate transactionTemplate;
    // The raw store behind the transaction-aware proxy that the cache annotations go through.
    @Autowired
    private CacheManager cacheManager;

    private Cache profileCache;

    @BeforeEach
    void setUp() {
        profileCache = cacheManager.getCache(MemberProfileUseCase.CACHE_MEMBER_PROFILE);
        assertThat(profileCache).isNotNull();
    }

    @Test
    @DisplayName("트랜잭션 안의 캐시 무효화는 커밋 전까지 미뤄지고 커밋 후에 반영된다")
    void defersEvictionUntilCommit() {
        Long memberId = authUseCase.signup("cache_commit_lion", "password123").memberId();
        memberProfileUseCase.getProfile(memberId);
        assertThat(profileCache.get(memberId)).isNotNull();

        transactionTemplate.executeWithoutResult(status -> {
            memberProfileUseCase.resetAvatar(memberId);
            // Still served from the cache: evicting now would let a concurrent reader re-cache pre-commit data.
            assertThat(profileCache.get(memberId)).isNotNull();
        });

        assertThat(profileCache.get(memberId)).isNull();
    }

    @Test
    @DisplayName("트랜잭션이 롤백되면 캐시 무효화도 일어나지 않는다")
    void skipsEvictionOnRollback() {
        Long memberId = authUseCase.signup("cache_rollback_lion", "password123").memberId();
        memberProfileUseCase.getProfile(memberId);

        transactionTemplate.executeWithoutResult(status -> {
            memberProfileUseCase.resetAvatar(memberId);
            status.setRollbackOnly();
        });

        assertThat(profileCache.get(memberId)).isNotNull();
    }
}
