package net.likelion.spring4aws.app.member;

import java.util.List;

public interface AvatarPolicyConfig {

    long maxSizeBytes();

    List<String> allowedContentTypes();

    List<String> allowedExtensions();
}
