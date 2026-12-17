package net.likelion.spring4aws.infra.config;

import net.likelion.spring4aws.infra.config.properties.AppAvatarProperties;
import net.likelion.spring4aws.infra.config.properties.AppChatProperties;
import net.likelion.spring4aws.infra.config.properties.AppCookieProperties;
import net.likelion.spring4aws.infra.config.properties.AppJwtProperties;
import net.likelion.spring4aws.infra.config.properties.AppPasswordProperties;
import net.likelion.spring4aws.infra.config.properties.AppStorageProperties;
import net.likelion.spring4aws.infra.config.properties.AppUiProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({
        AppUiProperties.class,
        AppJwtProperties.class,
        AppCookieProperties.class,
        AppPasswordProperties.class,
        AppAvatarProperties.class,
        AppStorageProperties.class,
        AppChatProperties.class
})
public class AppPropertiesConfig {
}
