package net.likelion.spring4aws.infra.persistence;

import java.util.Optional;
import net.likelion.spring4aws.domain.member.Member;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SpringDataMemberJpaRepository extends JpaRepository<Member, Long> {

    Optional<Member> findByUsername(String username);

    boolean existsByUsername(String username);
}
