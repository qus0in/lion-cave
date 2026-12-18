package net.likelion.spring4aws.ui.web;

import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.app.auth.AuthenticatedMember;
import net.likelion.spring4aws.app.member.AvatarPolicyConfig;
import net.likelion.spring4aws.app.member.MemberProfileUseCase;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@RequiredArgsConstructor
public class ProfilePageController {

    private final MemberProfileUseCase memberProfileUseCase;
    private final AvatarPolicyConfig avatarPolicyConfig;

    @GetMapping("/profile")
    public String profile(@AuthenticationPrincipal AuthenticatedMember principal, Model model) {
        model.addAttribute("profilePage", true);
        model.addAttribute("profile", memberProfileUseCase.getProfile(principal.memberId()));
        model.addAttribute("avatarMaxSizeBytes", avatarPolicyConfig.maxSizeBytes());
        model.addAttribute("avatarAcceptMime", String.join(",", avatarPolicyConfig.allowedContentTypes()));
        return "pages/profile/index";
    }
}
