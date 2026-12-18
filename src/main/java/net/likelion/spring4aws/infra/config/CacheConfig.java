package net.likelion.spring4aws.infra.config;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.transaction.TransactionAwareCacheManagerProxy;
import org.springframework.context.annotation.Configuration;

/**
 * Makes annotation-driven caching transaction-aware: inside a transaction, {@code @CacheEvict} and
 * {@code @Cacheable} writes are deferred until after commit, so a concurrent reader cannot re-populate
 * the cache with pre-commit data and a rolled-back change never touches it.
 * The underlying manager stays the Boot auto-configured one ({@code spring.cache.type}: simple / redis).
 */
@Configuration
@EnableCaching
@RequiredArgsConstructor
public class CacheConfig implements CachingConfigurer {

    private final ObjectProvider<CacheManager> cacheManagerProvider;

    @Override
    public CacheManager cacheManager() {
        return new TransactionAwareCacheManagerProxy(cacheManagerProvider.getObject());
    }
}
