package net.likelion.spring4aws.infra.config.properties;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("regression")
@DisplayName("@ConfigurationProperties 교차 검증 회귀 테스트")
class AppPropertiesValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Nested
    @DisplayName("AppJwtProperties")
    class JwtPropertiesValidation {

        @Test
        @DisplayName("UTF-8 32바이트 미만 시크릿은 검증에 실패한다")
        void rejectsShortJwtSecret() {
            AppJwtProperties props = new AppJwtProperties("spring4aws", "too-short-secret", 3600, true);
            Set<ConstraintViolation<AppJwtProperties>> violations = validator.validate(props);
            assertThat(violations).isNotEmpty();
        }

        @Test
        @DisplayName("UTF-8 32바이트 이상 시크릿은 통과한다")
        void acceptsSufficientJwtSecret() {
            AppJwtProperties props = new AppJwtProperties(
                    "spring4aws",
                    "0123456789abcdef0123456789abcdef",
                    3600,
                    true
            );
            assertThat(validator.validate(props)).isEmpty();
        }
    }

    @Nested
    @DisplayName("AppCookieProperties")
    class CookiePropertiesValidation {

        @Test
        @DisplayName("SameSite=NONE인데 secure=false이면 검증에 실패한다")
        void rejectsSameSiteNoneWithoutSecure() {
            AppCookieProperties props = new AppCookieProperties(
                    "ACCESS_TOKEN", true, false, AppCookieProperties.SameSite.NONE, "/"
            );
            assertThat(validator.validate(props)).isNotEmpty();
        }

        @Test
        @DisplayName("SameSite=NONE이고 secure=true이면 통과한다")
        void acceptsSameSiteNoneWithSecure() {
            AppCookieProperties props = new AppCookieProperties(
                    "ACCESS_TOKEN", true, true, AppCookieProperties.SameSite.NONE, "/"
            );
            assertThat(validator.validate(props)).isEmpty();
        }
    }

    @Nested
    @DisplayName("AppStorageProperties")
    class StoragePropertiesValidation {

        @Test
        @DisplayName("S3 모드에서 bucket 또는 cloudFrontBaseUrl이 비어 있으면 검증에 실패한다")
        void rejectsS3WithoutBucketOrCloudFront() {
            AppStorageProperties props = new AppStorageProperties(
                    AppStorageProperties.StorageType.S3, "", "", "/local-storage"
            );
            assertThat(validator.validate(props)).isNotEmpty();
        }

        @Test
        @DisplayName("MEMORY 모드에서는 S3 버킷 없이도 통과한다")
        void acceptsMemoryWithoutBucket() {
            AppStorageProperties props = new AppStorageProperties(
                    AppStorageProperties.StorageType.MEMORY, "", "", "/local-storage"
            );
            assertThat(validator.validate(props)).isEmpty();
        }
    }

    @Nested
    @DisplayName("AppChatProperties")
    class ChatPropertiesValidation {

        @Test
        @DisplayName("defaultPageSize가 maxPageSize보다 크면 검증에 실패한다")
        void rejectsDefaultPageSizeExceedingMax() {
            AppChatProperties props = new AppChatProperties(
                    1000, 120, 100, 1800000, 25000, "chat:lounge", "auth:session-evicted"
            );
            assertThat(validator.validate(props)).isNotEmpty();
        }
    }
}
