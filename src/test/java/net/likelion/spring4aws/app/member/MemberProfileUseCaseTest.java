package net.likelion.spring4aws.app.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;
import net.likelion.spring4aws.app.auth.MemberProfileView;
import net.likelion.spring4aws.domain.member.Member;
import net.likelion.spring4aws.domain.member.MemberRepository;
import net.likelion.spring4aws.domain.port.ObjectStoragePort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("MemberProfileUseCase 단위 테스트")
class MemberProfileUseCaseTest {

    private static final byte[] VALID_PNG = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x01};

    @Mock
    private MemberRepository memberRepository;
    @Mock
    private ObjectStoragePort objectStoragePort;

    private MemberProfileUseCase useCase;

    @BeforeEach
    void setUp() {
        AvatarPolicyConfig policyConfig = new AvatarPolicyConfig() {
            @Override
            public long maxSizeBytes() {
                return 5 * 1024 * 1024L;
            }

            @Override
            public List<String> allowedContentTypes() {
                return List.of("image/jpeg", "image/png", "image/webp");
            }

            @Override
            public List<String> allowedExtensions() {
                return List.of("jpg", "jpeg", "png", "webp");
            }
        };
        useCase = new MemberProfileUseCase(memberRepository, objectStoragePort, policyConfig);
    }

    @Test
    @DisplayName("아바타 교체 시 새 객체를 업로드하고 더티 체킹으로 키를 갱신하며 이전 객체를 정리한다")
    void uploadsNewAvatarUpdatesEntityAndDeletesPreviousObject() {
        Member member = Member.register("lion01", "{bcrypt}$2a$10$hash");
        setMemberId(member, 5L);
        member.updateAvatar("avatars/5/old.png");

        given(memberRepository.findById(5L)).willReturn(Optional.of(member));
        given(objectStoragePort.resolvePublicUrl(anyString()))
                .willAnswer(invocation -> "/local-storage/" + invocation.getArgument(0));

        MemberProfileView view = useCase.uploadAvatar(5L, "new.png", "image/png", VALID_PNG);

        assertThat(member.getAvatarKey()).startsWith("avatars/5/").endsWith(".png").isNotEqualTo("avatars/5/old.png");
        assertThat(view.avatarUrl()).isEqualTo("/local-storage/" + member.getAvatarKey());
        verify(objectStoragePort).upload(eq(member.getAvatarKey()), any(byte[].class), eq("image/png"));
        verify(objectStoragePort).deleteQuietly("avatars/5/old.png");
    }

    @Test
    @DisplayName("아바타 초기화 시 엔티티 키를 비우고 기존 스토리지 객체를 삭제한다")
    void resetsAvatarAndDeletesPreviousObject() {
        Member member = Member.register("lion01", "{bcrypt}$2a$10$hash");
        setMemberId(member, 5L);
        member.updateAvatar("avatars/5/old.png");

        given(memberRepository.findById(5L)).willReturn(Optional.of(member));
        given(objectStoragePort.resolvePublicUrl(null)).willReturn(null);

        MemberProfileView view = useCase.resetAvatar(5L);

        assertThat(member.getAvatarKey()).isNull();
        assertThat(view.avatarUrl()).isNull();
        verify(objectStoragePort).deleteQuietly("avatars/5/old.png");
    }

    private void setMemberId(Member member, Long id) {
        try {
            Field idField = Member.class.getDeclaredField("id");
            idField.setAccessible(true);
            idField.set(member, id);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
