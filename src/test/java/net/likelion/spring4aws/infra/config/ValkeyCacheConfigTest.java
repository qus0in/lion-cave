package net.likelion.spring4aws.infra.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import net.likelion.spring4aws.app.auth.MemberProfileView;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import tools.jackson.databind.json.JsonMapper;

@Tag("regression")
@DisplayName("ValkeyCacheConfig 캐시 값 직렬화 회귀 테스트")
class ValkeyCacheConfigTest {

    private final RedisCacheConfiguration configuration = ValkeyCacheConfig.jsonCacheConfiguration(
            Duration.ofMinutes(10), new JsonMapper(), MemberProfileView.class
    );

    @Test
    @DisplayName("Serializable이 아닌 프로필 뷰 레코드를 JSON으로 저장하고 같은 값으로 복원한다")
    void storesProfileViewAsJsonAndRestoresIt() {
        MemberProfileView view = new MemberProfileView(7L, "lion01", "https://cdn.example.com/avatars/7/a.png");

        ByteBuffer stored = configuration.getValueSerializationPair().write(view);

        assertThat(StandardCharsets.UTF_8.decode(stored.duplicate()).toString())
                .contains("\"memberId\":7")
                .contains("\"username\":\"lion01\"");
        assertThat(configuration.getValueSerializationPair().read(stored)).isEqualTo(view);
    }

    @Test
    @DisplayName("설정한 TTL을 캐시 항목에 적용한다")
    void appliesConfiguredTimeToLive() {
        assertThat(configuration.getTtlFunction().getTimeToLive("memberProfile::7", null))
                .isEqualTo(Duration.ofMinutes(10));
    }
}
