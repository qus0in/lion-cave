package net.likelion.spring4aws.infra.persistence;

import static net.likelion.spring4aws.domain.member.QMember.member;

import com.querydsl.jpa.impl.JPAQueryFactory;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.domain.member.Member;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class QuerydslMemberRepository {

    private final JPAQueryFactory queryFactory;

    public Optional<Member> findByUsername(String username) {
        Member found = queryFactory
                .selectFrom(member)
                .where(member.username.eq(username))
                .fetchOne();
        return Optional.ofNullable(found);
    }

    public boolean existsByUsername(String username) {
        Integer found = queryFactory
                .selectOne()
                .from(member)
                .where(member.username.eq(username))
                .fetchFirst();
        return found != null;
    }
}
