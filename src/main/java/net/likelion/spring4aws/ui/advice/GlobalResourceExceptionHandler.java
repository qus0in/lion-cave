package net.likelion.spring4aws.ui.advice;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.app.ui.UiAssetProvider;
import net.likelion.spring4aws.domain.error.ErrorCode;
import net.likelion.spring4aws.domain.error.ErrorDescriptor;
import net.likelion.spring4aws.domain.error.ErrorDescriptorResolver;
import net.likelion.spring4aws.infra.web.HttpRequestClassifier;
import net.likelion.spring4aws.infra.web.ProblemDetailConverter;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@ControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@RequiredArgsConstructor
public class GlobalResourceExceptionHandler {

    private final ErrorDescriptorResolver errorDescriptorResolver;
    private final UiAssetProvider uiAssetProvider;

    @ExceptionHandler(NoResourceFoundException.class)
    public Object handleNoResourceFound(
            NoResourceFoundException ex,
            HttpServletRequest request
    ) {
        if (HttpRequestClassifier.isApiRequest(request)) {
            ErrorDescriptor descriptor = errorDescriptorResolver.resolve(ErrorCode.NOT_FOUND, request.getRequestURI());
            ProblemDetail problem = ProblemDetailConverter.toProblemDetail(descriptor);
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .body(problem);
        }
        ModelAndView mav = new ModelAndView("error/404", HttpStatus.NOT_FOUND);
        mav.addObject("status", HttpStatus.NOT_FOUND.value());
        mav.addObject("zeroBuildDistBaseUrl", uiAssetProvider.zeroBuildDistBaseUrl());
        return mav;
    }

}
