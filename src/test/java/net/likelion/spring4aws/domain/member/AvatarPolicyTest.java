package net.likelion.spring4aws.domain.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.List;
import net.likelion.spring4aws.domain.error.BusinessException;
import net.likelion.spring4aws.domain.error.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("AvatarPolicy 단위 테스트")
class AvatarPolicyTest {

    private static final long MAX_BYTES = 1024L * 1024L;
    private static final List<String> ALLOWED_TYPES = List.of("image/jpeg", "image/png", "image/webp");
    private static final List<String> ALLOWED_EXTS = List.of("jpg", "jpeg", "png", "webp");

    private static final byte[] VALID_PNG = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
    private static final byte[] VALID_JPEG = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};
    private static final byte[] VALID_WEBP = new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'};

    @Nested
    @DisplayName("유효한 이미지 검증")
    class ValidImages {

        @Test
        @DisplayName("PNG, JPEG, WebP 매직 바이트가 일치하면 불변 UUID 아바타 키를 생성한다")
        void acceptsValidImageSignatures() {
            AvatarPolicy.ValidatedAvatar png = AvatarPolicy.validateAndBuildKey(
                    7L, "me.png", "image/png", VALID_PNG, MAX_BYTES, ALLOWED_TYPES, ALLOWED_EXTS);
            AvatarPolicy.ValidatedAvatar jpg = AvatarPolicy.validateAndBuildKey(
                    7L, "photo.jpeg", "image/jpeg", VALID_JPEG, MAX_BYTES, ALLOWED_TYPES, ALLOWED_EXTS);
            AvatarPolicy.ValidatedAvatar webp = AvatarPolicy.validateAndBuildKey(
                    7L, "avatar.webp", "image/webp", VALID_WEBP, MAX_BYTES, ALLOWED_TYPES, ALLOWED_EXTS);

            assertThat(png.objectKey()).startsWith("avatars/7/").endsWith(".png");
            assertThat(jpg.objectKey()).startsWith("avatars/7/").endsWith(".jpg");
            assertThat(webp.objectKey()).startsWith("avatars/7/").endsWith(".webp");
        }
    }

    @Nested
    @DisplayName("비정상·위조 파일 차단")
    class InvalidImages {

        @Test
        @DisplayName("확장자와 Content-Type을 PNG로 위장한 일반 텍스트는 매직 바이트 불일치로 차단한다")
        void rejectsSpoofedMagicBytes() {
            byte[] fakePng = "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8);

            assertThatThrownBy(() -> AvatarPolicy.validateAndBuildKey(
                    7L, "evil.png", "image/png", fakePng, MAX_BYTES, ALLOWED_TYPES, ALLOWED_EXTS))
                    .isInstanceOf(BusinessException.class)
                    .extracting(ex -> ((BusinessException) ex).getDetailMessageKey())
                    .isEqualTo("error.avatar.invalid-signature");
        }

        @Test
        @DisplayName("최대 허용 용량을 초과하면 PAYLOAD_TOO_LARGE 예외를 던진다")
        void rejectsOversizedAvatar() {
            byte[] oversized = new byte[2048];
            System.arraycopy(VALID_PNG, 0, oversized, 0, VALID_PNG.length);

            assertThatThrownBy(() -> AvatarPolicy.validateAndBuildKey(
                    7L, "big.png", "image/png", oversized, 1024L, ALLOWED_TYPES, ALLOWED_EXTS))
                    .isInstanceOf(BusinessException.class)
                    .extracting(ex -> ((BusinessException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.PAYLOAD_TOO_LARGE);
        }

        @Test
        @DisplayName("빈 바이트 배열은 BAD_REQUEST 예외를 던진다")
        void rejectsEmptyFile() {
            assertThatThrownBy(() -> AvatarPolicy.validateAndBuildKey(
                    7L, "empty.png", "image/png", new byte[0], MAX_BYTES, ALLOWED_TYPES, ALLOWED_EXTS))
                    .isInstanceOf(BusinessException.class)
                    .extracting(ex -> ((BusinessException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.BAD_REQUEST);
        }
    }
}
