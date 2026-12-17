package net.likelion.spring4aws;

import static org.assertj.core.api.Assertions.assertThat;

import com.querydsl.jpa.impl.JPAQueryFactory;
import net.likelion.spring4aws.infra.config.properties.AppAvatarProperties;
import net.likelion.spring4aws.infra.config.properties.AppChatProperties;
import net.likelion.spring4aws.infra.config.properties.AppCookieProperties;
import net.likelion.spring4aws.infra.config.properties.AppJwtProperties;
import net.likelion.spring4aws.infra.config.properties.AppStorageProperties;
import net.likelion.spring4aws.infra.config.properties.AppUiProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@Tag("smoke")
@SpringBootTest
@DisplayName("애플리케이션 컨텍스트 스모크 테스트")
class Spring4awsApplicationTests {

    @Autowired
    private JPAQueryFactory jpaQueryFactory;

    @Autowired
    private AppUiProperties appUiProperties;

    @Autowired
    private AppJwtProperties appJwtProperties;

    @Autowired
    private AppCookieProperties appCookieProperties;

    @Autowired
    private AppAvatarProperties appAvatarProperties;

    @Autowired
    private AppStorageProperties appStorageProperties;

    @Autowired
    private AppChatProperties appChatProperties;

    @Test
    @DisplayName("local 기본 프로파일에서 핵심 설정 빈과 QueryDSL 팩토리가 정상 기동된다")
    void contextLoads() {
        assertThat(jpaQueryFactory).isNotNull();
        assertThat(appUiProperties.zeroBuildDistBaseUrl()).contains("/dist");
        assertThat(appJwtProperties.isSecretByteLengthValid()).isTrue();
        assertThat(appCookieProperties.httpOnly()).isTrue();
        assertThat(appCookieProperties.sameSite()).isEqualTo(AppCookieProperties.SameSite.LAX);
        assertThat(appAvatarProperties.allowedContentTypes()).contains("image/png", "image/jpeg", "image/webp");
        assertThat(appStorageProperties.type()).isEqualTo(AppStorageProperties.StorageType.MEMORY);
        assertThat(appChatProperties.maxMessageLength()).isPositive();
    }
}
