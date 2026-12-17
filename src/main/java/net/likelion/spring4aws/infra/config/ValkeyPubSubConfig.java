package net.likelion.spring4aws.infra.config;

import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.infra.config.properties.AppChatProperties;
import net.likelion.spring4aws.infra.security.ValkeySessionEvictionListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

@Configuration
@Profile("prod")
@RequiredArgsConstructor
public class ValkeyPubSubConfig {

    private final AppChatProperties chatProperties;

    @Bean
    public RedisMessageListenerContainer sessionEvictionListenerContainer(
            RedisConnectionFactory connectionFactory,
            ValkeySessionEvictionListener listener
    ) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(listener.listenerAdapter(),
                new ChannelTopic(chatProperties.sessionEvictedChannel()));
        return container;
    }
}
