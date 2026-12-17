package net.likelion.spring4aws.ui.advice;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.likelion.spring4aws.app.ui.UiAssetProvider;
import net.likelion.spring4aws.domain.error.BusinessException;
import net.likelion.spring4aws.domain.error.ErrorCode;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

@Slf4j
@ControllerAdvice(basePackages = "net.likelion.spring4aws.ui.web")
@Order(Ordered.LOWEST_PRECEDENCE)
@RequiredArgsConstructor
public class WebExceptionHandler {

    private final UiAssetProvider uiAssetProvider;

    @ExceptionHandler(BusinessException.class)
    public String handleBusinessException(
            BusinessException ex,
            HttpServletRequest request,
            HttpServletResponse response,
            Model model
    ) {
        ErrorCode errorCode = ex.getErrorCode();
        log.warn("Web business exception code={} path={}", errorCode.getCode(), request.getRequestURI());
        response.setStatus(errorCode.getHttpStatus());
        populateCommonErrorAttributes(model, errorCode.getHttpStatus());
        return resolveErrorView(errorCode.getHttpStatus());
    }

    @ExceptionHandler(Exception.class)
    public String handleUnexpected(
            Exception ex,
            HttpServletRequest request,
            HttpServletResponse response,
            Model model
    ) {
        log.error("Unhandled web exception path={}", request.getRequestURI(), ex);
        response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        populateCommonErrorAttributes(model, HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        return "error/500";
    }

    private void populateCommonErrorAttributes(Model model, int status) {
        model.addAttribute("status", status);
        model.addAttribute("zeroBuildDistBaseUrl", uiAssetProvider.zeroBuildDistBaseUrl());
    }

    private String resolveErrorView(int status) {
        return switch (status) {
            case 403 -> "error/403";
            case 404 -> "error/404";
            case 500 -> "error/500";
            default -> "error/error";
        };
    }
}
