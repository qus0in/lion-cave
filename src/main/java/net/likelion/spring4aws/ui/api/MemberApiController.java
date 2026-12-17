package net.likelion.spring4aws.ui.api;

import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.app.auth.AuthUseCase;
import net.likelion.spring4aws.app.auth.AuthenticatedMember;
import net.likelion.spring4aws.app.auth.MemberProfileView;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/members")
@RequiredArgsConstructor
public class MemberApiController {

    private final AuthUseCase authUseCase;

    @GetMapping("/me")
    public ResponseEntity<MemberProfileView> me(@AuthenticationPrincipal AuthenticatedMember principal) {
        return ResponseEntity.ok(authUseCase.getProfile(principal.memberId()));
    }
}
