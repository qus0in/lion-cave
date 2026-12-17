package net.likelion.spring4aws.infra.persistence;

import net.likelion.spring4aws.domain.member.Member;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SpringDataMemberJpaRepository extends JpaRepository<Member, Long> {
}
