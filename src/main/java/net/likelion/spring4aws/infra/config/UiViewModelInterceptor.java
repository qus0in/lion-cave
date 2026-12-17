package net.likelion.spring4aws.infra.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.infra.config.properties.AppUiProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.ModelAndView;

@Component
@RequiredArgsConstructor
public class UiViewModelInterceptor implements HandlerInterceptor {

    private final AppUiProperties appUiProperties;

    @Override
    public void postHandle(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler,
            ModelAndView modelAndView
    ) {
        if (modelAndView == null || isRedirectView(modelAndView)) {
            return;
        }
        modelAndView.addObject("zeroBuildDistBaseUrl", appUiProperties.zeroBuildDistBaseUrl());
    }

    private boolean isRedirectView(ModelAndView modelAndView) {
        String viewName = modelAndView.getViewName();
        return viewName != null && (viewName.startsWith("redirect:") || viewName.startsWith("forward:"));
    }
}
