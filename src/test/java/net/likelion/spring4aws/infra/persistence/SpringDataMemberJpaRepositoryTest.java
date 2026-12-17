package net.likelion.spring4aws.infra.persistence;

import static org.assertj.core.api.Assertions.assertThat;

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
@DisplayName("SpringDataMemberJpaRepository 파생 쿼리 회귀 테스트")
class SpringDataMemberJpaRepositoryTest {

    @Autowired
    private SpringDataMemberJpaRepository memberRepository;

    @Test
    @DisplayName("username으로 파생 조회와 존재 여부를 확인한다")
    void derivedQueriesByUsername() {
        memberRepository.save(Member.register("derived_lion", "{bcrypt}$2a$10$testhashvalue..................."));

        assertThat(memberRepository.findByUsername("derived_lion")).isPresent();
        assertThat(memberRepository.existsByUsername("derived_lion")).isTrue();
        assertThat(memberRepository.existsByUsername("no_such_user")).isFalse();
    }
}
