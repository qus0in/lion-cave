package net.likelion.spring4aws.infra.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import net.likelion.spring4aws.domain.member.Member;
import net.likelion.spring4aws.infra.config.JpaAuditingConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

@Tag("regression")
@DataJpaTest
@Import(JpaAuditingConfig.class)
@DisplayName("Member 아바타 JPA 더티 체킹 회귀 테스트")
class MemberAvatarDirtyCheckingTest {

    @Autowired
    private SpringDataMemberJpaRepository memberRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("save() 재호출 없이 도메인 메서드로 아바타를 변경·초기화하면 더티 체킹으로 DB에 반영된다")
    void persistsAvatarUpdateAndClearViaDirtyChecking() {
        Member saved = memberRepository.save(Member.register("dirty_lion", "{bcrypt}$2a$10$hash"));
        entityManager.flush();
        entityManager.clear();

        Member managed = memberRepository.findById(saved.getId()).orElseThrow();
        managed.updateAvatar("avatars/1/new.png");
        entityManager.flush();
        entityManager.clear();

        Member reloaded = memberRepository.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.getAvatarKey()).isEqualTo("avatars/1/new.png");

        reloaded.clearAvatar();
        entityManager.flush();
        entityManager.clear();

        assertThat(memberRepository.findById(saved.getId()).orElseThrow().getAvatarKey()).isNull();
    }
}
