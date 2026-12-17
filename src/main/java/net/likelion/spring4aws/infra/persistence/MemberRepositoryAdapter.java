package net.likelion.spring4aws.infra.persistence;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.domain.member.Member;
import net.likelion.spring4aws.domain.member.MemberRepository;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class MemberRepositoryAdapter implements MemberRepository {

    private final SpringDataMemberJpaRepository jpaRepository;
    private final QuerydslMemberRepository querydslMemberRepository;

    @Override
    public Member save(Member member) {
        return jpaRepository.save(member);
    }

    @Override
    public Optional<Member> findById(Long id) {
        return jpaRepository.findById(id);
    }

    @Override
    public Optional<Member> findByUsername(String username) {
        return querydslMemberRepository.findByUsername(username);
    }

    @Override
    public boolean existsByUsername(String username) {
        return querydslMemberRepository.existsByUsername(username);
    }
}
