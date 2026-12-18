package net.likelion.spring4aws.ui.web;

import net.likelion.spring4aws.app.auth.AuthenticatedMember;
import net.likelion.spring4aws.domain.port.SessionEndReason;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class AuthPageController {

    @GetMapping("/login")
    public String loginPage(
            @RequestParam(name = "reason", required = false) String reason,
            @AuthenticationPrincipal AuthenticatedMember principal,
            Model model
    ) {
        if (principal != null) {
            return "redirect:/lounge";
        }
        model.addAttribute("duplicateLoginWarning", SessionEndReason.DUPLICATE_LOGIN.code().equals(reason));
        model.addAttribute("sessionExpiredNotice", SessionEndReason.EXPIRED.code().equals(reason));
        return "pages/auth/login";
    }

    @GetMapping("/signup")
    public String signupPage(@AuthenticationPrincipal AuthenticatedMember principal) {
        if (principal != null) {
            return "redirect:/lounge";
        }
        return "pages/auth/signup";
    }
}
