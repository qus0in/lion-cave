package net.likelion.spring4aws.infra.config;

import java.time.Duration;
import net.likelion.spring4aws.app.auth.MemberProfileView;
import net.likelion.spring4aws.app.member.MemberProfileUseCase;
import org.springframework.boot.cache.autoconfigure.CacheProperties;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import tools.jackson.databind.ObjectMapper;

/**
 * Stores cached values in Valkey as plain JSON of a declared type. The Spring Data Redis default is JDK
 * serialization, which cannot write the (non-Serializable) view records at all and would also tie stored
 * entries to class internals across deployments.
 * Every cache name used with {@code @Cacheable} needs its value type declared here.
 */
@Configuration
@Profile("prod")
public class ValkeyCacheConfig {

    @Bean
    public RedisCacheManagerBuilderCustomizer memberProfileCacheCustomizer(
            CacheProperties cacheProperties,
            ObjectMapper objectMapper
    ) {
        RedisCacheConfiguration configuration = jsonCacheConfiguration(
                cacheProperties.getRedis().getTimeToLive(), objectMapper, MemberProfileView.class);
        return builder -> builder.withCacheConfiguration(MemberProfileUseCase.CACHE_MEMBER_PROFILE, configuration);
    }

    static RedisCacheConfiguration jsonCacheConfiguration(
            Duration timeToLive,
            ObjectMapper objectMapper,
            Class<?> valueType
    ) {
        RedisCacheConfiguration configuration = RedisCacheConfiguration.defaultCacheConfig()
                .serializeValuesWith(SerializationPair.fromSerializer(
                        new JacksonJsonRedisSerializer<>(objectMapper, valueType)));
        return timeToLive != null ? configuration.entryTtl(timeToLive) : configuration;
    }
}
