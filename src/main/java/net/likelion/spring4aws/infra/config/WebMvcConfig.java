package net.likelion.spring4aws.infra.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final UiViewModelInterceptor uiViewModelInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(uiViewModelInterceptor)
                .excludePathPatterns("/api/**", "/css/**", "/js/**", "/favicon.svg", "/actuator/**");
    }
}
