package net.likelion.spring4aws.ui.web;

import net.likelion.spring4aws.app.auth.AuthenticatedMember;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class AuthPageController {

    private static final String DUPLICATE_LOGIN_REASON = "duplicate_login";

    @GetMapping("/login")
    public String loginPage(
            @RequestParam(name = "reason", required = false) String reason,
            @AuthenticationPrincipal AuthenticatedMember principal,
            Model model
    ) {
        if (principal != null) {
            return "redirect:/lounge";
        }
        model.addAttribute("duplicateLoginWarning", DUPLICATE_LOGIN_REASON.equals(reason));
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
