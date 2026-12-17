package net.likelion.spring4aws.infra.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import net.likelion.spring4aws.domain.member.Member;
import net.likelion.spring4aws.infra.config.QuerydslConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

@Tag("regression")
@DataJpaTest
@Import({QuerydslConfig.class, QuerydslMemberRepository.class, MemberRepositoryAdapter.class})
@DisplayName("QuerydslMemberRepository OpenFeign QueryDSL 회귀 테스트")
class QuerydslMemberRepositoryTest {

    @Autowired
    private MemberRepositoryAdapter memberRepository;

    @Test
    @DisplayName("Flyway V1__init.sql 스키마 위에서 120자 이상 Argon2id 해시 저장 및 OpenFeign QueryDSL username 조회를 검증한다")
    void findsAndChecksExistenceByUsernameViaQuerydsl() {
        String longArgon2Hash = "{argon2}$argon2id$v=19$m=16384,t=2,p=1$" + "a".repeat(90);
        Member saved = memberRepository.save(Member.register("querydsl_lion", longArgon2Hash));

        Optional<Member> found = memberRepository.findByUsername("querydsl_lion");

        assertThat(found).isPresent();
        assertThat(found.get().getId()).isEqualTo(saved.getId());
        assertThat(found.get().getPasswordHash()).isEqualTo(longArgon2Hash);
        assertThat(memberRepository.existsByUsername("querydsl_lion")).isTrue();
        assertThat(memberRepository.existsByUsername("nobody")).isFalse();
    }
}
