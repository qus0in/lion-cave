package net.likelion.spring4aws.app.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;

@DisplayName("TransactionCallbacks 단위 테스트")
class TransactionCallbacksTest {

    private final List<String> executed = new ArrayList<>();

    @AfterEach
    void clearSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Nested
    @DisplayName("트랜잭션이 없을 때")
    class WithoutTransaction {

        @Test
        @DisplayName("afterCommit 작업은 즉시 실행하고 afterRollback 작업은 실행하지 않는다")
        void runsCommitActionImmediatelyAndSkipsRollbackAction() {
            TransactionCallbacks.afterCommit("commit", () -> executed.add("commit"));
            TransactionCallbacks.afterRollback("rollback", () -> executed.add("rollback"));

            assertThat(executed).containsExactly("commit");
        }

        @Test
        @DisplayName("작업이 실패해도 호출자에게 예외를 전파하지 않는다")
        void swallowsActionFailure() {
            assertThatCode(() -> TransactionCallbacks.afterCommit("commit", () -> {
                throw new IllegalStateException("boom");
            })).doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("트랜잭션이 진행 중일 때")
    class WithinTransaction {

        @Test
        @DisplayName("커밋되면 afterCommit 작업만 커밋 이후에 실행한다")
        void runsOnlyCommitActionAfterCommit() {
            TransactionSynchronizationManager.initSynchronization();
            TransactionCallbacks.afterCommit("commit", () -> executed.add("commit"));
            TransactionCallbacks.afterRollback("rollback", () -> executed.add("rollback"));

            assertThat(executed).isEmpty();

            TransactionSynchronizationUtils.triggerAfterCommit();
            TransactionSynchronizationUtils.triggerAfterCompletion(TransactionSynchronization.STATUS_COMMITTED);

            assertThat(executed).containsExactly("commit");
        }

        @Test
        @DisplayName("롤백되면 afterRollback 작업만 실행한다")
        void runsOnlyRollbackActionAfterRollback() {
            TransactionSynchronizationManager.initSynchronization();
            TransactionCallbacks.afterCommit("commit", () -> executed.add("commit"));
            TransactionCallbacks.afterRollback("rollback", () -> executed.add("rollback"));

            TransactionSynchronizationUtils.triggerAfterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);

            assertThat(executed).containsExactly("rollback");
        }

        @Test
        @DisplayName("커밋 후 작업 하나가 실패해도 뒤따르는 작업은 계속 실행한다")
        void failureOfOneActionDoesNotBlockTheNext() {
            TransactionSynchronizationManager.initSynchronization();
            TransactionCallbacks.afterCommit("first", () -> {
                throw new IllegalStateException("boom");
            });
            TransactionCallbacks.afterCommit("second", () -> executed.add("second"));

            assertThatCode(TransactionSynchronizationUtils::triggerAfterCommit).doesNotThrowAnyException();

            assertThat(executed).containsExactly("second");
        }
    }
}
