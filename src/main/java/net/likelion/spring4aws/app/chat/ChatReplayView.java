package net.likelion.spring4aws.app.chat;

import java.util.List;
import net.likelion.spring4aws.domain.port.ChatMessageEvent;

/**
 * Messages a reconnecting subscriber missed. {@code overflow} means the gap is larger than one page,
 * so the subscriber must reload the latest history instead of replaying a partial, non-contiguous range.
 */
public record ChatReplayView(
        List<ChatMessageEvent> messages,
        boolean overflow
) {
    public static ChatReplayView none() {
        return new ChatReplayView(List.of(), false);
    }

    public static ChatReplayView tooFarBehind() {
        return new ChatReplayView(List.of(), true);
    }
}
