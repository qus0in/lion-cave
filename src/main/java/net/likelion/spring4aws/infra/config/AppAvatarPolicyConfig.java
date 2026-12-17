package net.likelion.spring4aws.infra.config;

import java.util.List;
import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.app.member.AvatarPolicyConfig;
import net.likelion.spring4aws.infra.config.properties.AppAvatarProperties;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AppAvatarPolicyConfig implements AvatarPolicyConfig {

    private final AppAvatarProperties avatarProperties;

    @Override
    public long maxSizeBytes() {
        return avatarProperties.maxSizeBytes();
    }

    @Override
    public List<String> allowedContentTypes() {
        return avatarProperties.allowedContentTypes();
    }

    @Override
    public List<String> allowedExtensions() {
        return avatarProperties.allowedExtensions();
    }
}
