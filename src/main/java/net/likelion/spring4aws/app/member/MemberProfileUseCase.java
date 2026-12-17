package net.likelion.spring4aws.app.member;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.likelion.spring4aws.app.auth.MemberProfileView;
import net.likelion.spring4aws.domain.error.BusinessException;
import net.likelion.spring4aws.domain.error.ErrorCode;
import net.likelion.spring4aws.domain.member.AvatarPolicy;
import net.likelion.spring4aws.domain.member.Member;
import net.likelion.spring4aws.domain.member.MemberRepository;
import net.likelion.spring4aws.domain.port.ObjectStoragePort;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class MemberProfileUseCase {

    public static final String CACHE_MEMBER_PROFILE = "memberProfile";

    private final MemberRepository memberRepository;
    private final ObjectStoragePort objectStoragePort;
    private final AvatarPolicyConfig avatarPolicyConfig;

    @Cacheable(cacheNames = CACHE_MEMBER_PROFILE, key = "#memberId")
    @Transactional(readOnly = true)
    public MemberProfileView getProfile(Long memberId) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        return toView(member);
    }

    @CacheEvict(cacheNames = CACHE_MEMBER_PROFILE, key = "#memberId")
    @Transactional
    public MemberProfileView uploadAvatar(
            Long memberId,
            String originalFilename,
            String contentType,
            byte[] bytes
    ) {
        AvatarPolicy.ValidatedAvatar validated = AvatarPolicy.validateAndBuildKey(
                memberId,
                originalFilename,
                contentType,
                bytes,
                avatarPolicyConfig.maxSizeBytes(),
                avatarPolicyConfig.allowedContentTypes(),
                avatarPolicyConfig.allowedExtensions()
        );

        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));

        String previousAvatarKey = member.getAvatarKey();
        objectStoragePort.upload(validated.objectKey(), validated.bytes(), validated.contentType());

        try {
            // Persisted via JPA Dirty Checking within @Transactional boundary
            member.updateAvatar(validated.objectKey());
        } catch (RuntimeException ex) {
            objectStoragePort.deleteQuietly(validated.objectKey());
            throw ex;
        }

        if (previousAvatarKey != null && !previousAvatarKey.equals(validated.objectKey())) {
            objectStoragePort.deleteQuietly(previousAvatarKey);
        }

        log.info("Updated member avatar via dirty checking memberId={} key={}", memberId, validated.objectKey());
        return toView(member);
    }

    @CacheEvict(cacheNames = CACHE_MEMBER_PROFILE, key = "#memberId")
    @Transactional
    public MemberProfileView resetAvatar(Long memberId) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));

        String previousAvatarKey = member.getAvatarKey();
        // Persisted via JPA Dirty Checking within @Transactional boundary
        member.clearAvatar();

        if (previousAvatarKey != null) {
            objectStoragePort.deleteQuietly(previousAvatarKey);
        }

        log.info("Reset member avatar to default memberId={}", memberId);
        return toView(member);
    }

    private MemberProfileView toView(Member member) {
        return new MemberProfileView(
                member.getId(),
                member.getUsername(),
                objectStoragePort.resolvePublicUrl(member.getAvatarKey())
        );
    }
}
