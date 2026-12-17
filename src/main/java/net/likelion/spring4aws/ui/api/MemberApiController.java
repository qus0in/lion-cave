package net.likelion.spring4aws.ui.api;

import java.io.IOException;
import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.app.auth.AuthenticatedMember;
import net.likelion.spring4aws.app.auth.MemberProfileView;
import net.likelion.spring4aws.app.member.MemberProfileUseCase;
import net.likelion.spring4aws.domain.error.BusinessException;
import net.likelion.spring4aws.domain.error.ErrorCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/members")
@RequiredArgsConstructor
public class MemberApiController {

    private final MemberProfileUseCase memberProfileUseCase;

    @GetMapping("/me")
    public ResponseEntity<MemberProfileView> me(@AuthenticationPrincipal AuthenticatedMember principal) {
        return ResponseEntity.ok(memberProfileUseCase.getProfile(principal.memberId()));
    }

    @PostMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MemberProfileView> uploadAvatar(
            @AuthenticationPrincipal AuthenticatedMember principal,
            @RequestParam("file") MultipartFile file
    ) {
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "error.avatar.read-failed");
        }
        MemberProfileView updated = memberProfileUseCase.uploadAvatar(
                principal.memberId(),
                file.getOriginalFilename(),
                file.getContentType(),
                bytes
        );
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/me/avatar")
    public ResponseEntity<MemberProfileView> resetAvatar(@AuthenticationPrincipal AuthenticatedMember principal) {
        return ResponseEntity.ok(memberProfileUseCase.resetAvatar(principal.memberId()));
    }
}
