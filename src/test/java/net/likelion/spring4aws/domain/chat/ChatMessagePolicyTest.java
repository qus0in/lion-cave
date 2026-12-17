package net.likelion.spring4aws.domain.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import net.likelion.spring4aws.domain.error.BusinessException;
import net.likelion.spring4aws.domain.error.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ChatMessagePolicy 단위 테스트")
class ChatMessagePolicyTest {

    @Test
    @DisplayName("앞뒤 공백을 제거하고 CRLF 줄바꿈을 LF로 정규화해 반환한다")
    void normalizesTrimAndLineEndings() {
        String result = ChatMessagePolicy.validateAndNormalize("  안녕\r\n사자굴!  ", 1000);
        assertThat(result).isEqualTo("안녕\n사자굴!");
    }

    @Test
    @DisplayName("공백만 있는 빈 메시지는 VALIDATION_FAILED 예외를 던진다")
    void rejectsBlankMessage() {
        assertThatThrownBy(() -> ChatMessagePolicy.validateAndNormalize("   \n\t ", 1000))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
    }

    @Test
    @DisplayName("최대 글자 수를 초과하면 VALIDATION_FAILED 예외와 maxLength 인자를 던진다")
    void rejectsOversizedMessage() {
        assertThatThrownBy(() -> ChatMessagePolicy.validateAndNormalize("a".repeat(101), 100))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                    assertThat(be.getDetailMessageKey()).isEqualTo("error.chat.message-too-long");
                    assertThat(be.getMessageArgs()).containsExactly(100);
                });
    }
}
