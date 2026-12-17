package net.likelion.spring4aws.ui.web;

import net.likelion.spring4aws.app.auth.AuthenticatedMember;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class LoungePageController {

    @GetMapping("/lounge")
    public String lounge(@AuthenticationPrincipal AuthenticatedMember principal, Model model) {
        model.addAttribute("currentUser", principal);
        return "pages/lounge/index";
    }

    @GetMapping("/profile")
    public String profile(@AuthenticationPrincipal AuthenticatedMember principal, Model model) {
        model.addAttribute("currentUser", principal);
        return "pages/profile/index";
    }
}
