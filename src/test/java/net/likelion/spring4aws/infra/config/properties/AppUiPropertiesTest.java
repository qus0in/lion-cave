package net.likelion.spring4aws.infra.config.properties;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("AppUiProperties 단위 테스트")
class AppUiPropertiesTest {

    @Test
    @DisplayName("고정된 0build 버전과 베이스 URL로 dist 경로를 조합한다")
    void buildsZeroBuildDistBaseUrl() {
        // given
        AppUiProperties properties = new AppUiProperties(
                "0.8.14",
                "https://cdn.jsdelivr.net/gh/0builddotdev/0build"
        );

        // when
        String distBaseUrl = properties.zeroBuildDistBaseUrl();

        // then
        assertThat(distBaseUrl)
                .isEqualTo("https://cdn.jsdelivr.net/gh/0builddotdev/0build@0.8.14/dist");
    }
}
