package net.likelion.spring4aws.infra.persistence;

import static net.likelion.spring4aws.domain.chat.QChatMessage.chatMessage;
import static net.likelion.spring4aws.domain.member.QMember.member;

import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.impl.JPAQueryFactory;
import java.util.List;
import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.domain.chat.ChatMessage;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class QuerydslChatMessageRepository {

    private final JPAQueryFactory queryFactory;

    public List<ChatMessage> findRecentBefore(Long beforeId, int limit) {
        return queryFactory
                .selectFrom(chatMessage)
                .join(chatMessage.sender, member).fetchJoin()
                .where(idLessThan(beforeId))
                .orderBy(chatMessage.id.desc())
                .limit(limit)
                .fetch();
    }

    public List<ChatMessage> findAfter(Long afterId, int limit) {
        return queryFactory
                .selectFrom(chatMessage)
                .join(chatMessage.sender, member).fetchJoin()
                .where(chatMessage.id.gt(afterId))
                .orderBy(chatMessage.id.asc())
                .limit(limit)
                .fetch();
    }

    private BooleanExpression idLessThan(Long beforeId) {
        return beforeId != null ? chatMessage.id.lt(beforeId) : null;
    }
}
