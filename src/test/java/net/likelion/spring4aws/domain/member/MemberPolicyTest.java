package net.likelion.spring4aws.domain.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import net.likelion.spring4aws.domain.error.BusinessException;
import net.likelion.spring4aws.domain.error.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("Member 도메인 및 정책 단위 테스트")
class MemberPolicyTest {

    @Nested
    @DisplayName("UsernamePolicy")
    class UsernameValidation {

        @Test
        @DisplayName("영문·숫자·한글·밑줄 조합(3~20자)은 앞뒤 공백을 제거하고 통과한다")
        void normalizesAndAcceptsValidUsername() {
            assertThat(UsernamePolicy.validateAndNormalize("  사자_01  ")).isEqualTo("사자_01");
            assertThat(UsernamePolicy.validateAndNormalize("lion_king")).isEqualTo("lion_king");
        }

        @Test
        @DisplayName("2자 이하이거나 허용되지 않은 특수문자가 포함되면 VALIDATION_FAILED 예외를 던진다")
        void rejectsInvalidUsername() {
            assertThatThrownBy(() -> UsernamePolicy.validateAndNormalize("ab"))
                    .isInstanceOf(BusinessException.class)
                    .extracting(ex -> ((BusinessException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.VALIDATION_FAILED);

            assertThatThrownBy(() -> UsernamePolicy.validateAndNormalize("bad-name!"))
                    .isInstanceOf(BusinessException.class)
                    .extracting(ex -> ((BusinessException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.VALIDATION_FAILED);
        }
    }

    @Nested
    @DisplayName("PasswordPolicy")
    class PasswordValidation {

        @Test
        @DisplayName("6자 미만이나 UTF-8 72바이트를 초과하는 비밀번호는 거부한다")
        void rejectsTooShortOrOver72Utf8Bytes() {
            assertThatThrownBy(() -> PasswordPolicy.validate("12345"))
                    .isInstanceOf(BusinessException.class)
                    .extracting(ex -> ((BusinessException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.VALIDATION_FAILED);

            // Korean char is 3 bytes in UTF-8 -> 25 chars = 75 bytes (> 72)
            String over72Bytes = "가".repeat(25);
            assertThatThrownBy(() -> PasswordPolicy.validate(over72Bytes))
                    .isInstanceOf(BusinessException.class)
                    .extracting(ex -> ((BusinessException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.VALIDATION_FAILED);
        }
    }

    @Test
    @DisplayName("Member 도메인 메서드로 아바타 키를 갱신하고 초기화할 수 있다")
    void updatesAndClearsAvatarViaDomainMethods() {
        Member member = Member.register("lion01", "$2a$10$hash");
        assertThat(member.getAvatarKey()).isNull();

        member.updateAvatar("avatars/1/abc.png");
        assertThat(member.getAvatarKey()).isEqualTo("avatars/1/abc.png");

        member.clearAvatar();
        assertThat(member.getAvatarKey()).isNull();
    }
}
