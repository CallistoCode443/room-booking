package io.github.callistocode443.roombooking.common.exception;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.Errors;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(ApiException.class)
    protected ProblemDetail handleApiError(ApiException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(exception.status(), exception.getMessage());
        problem.setType(URI.create("urn:room-booking:problem:" + exception.code()));
        problem.setProperty("code", exception.code());
        return problem;
    }

    @ExceptionHandler(Exception.class)
    protected ResponseEntity<Object> handleUnexpected(Exception exception, WebRequest request) {
        return handleExceptionInternal(exception, null, new HttpHeaders(),
                HttpStatus.INTERNAL_SERVER_ERROR, request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception exception, Object body,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        String code;
        if (status.is5xxServerError()) {
            logger.error("Request failed: " + exception.getClass().getName());
            code = "INTERNAL_ERROR";
            problem.setDetail("Не удалось обработать запрос.");
        } else if (status.value() == 400) {
            code = "VALIDATION_ERROR";
            problem.setDetail("Проверьте параметры и тело запроса.");
            List<Violation> violations = violations(exception);
            if (!violations.isEmpty()) {
                problem.setProperty("errors", violations);
            }
        } else {
            HttpStatus knownStatus = HttpStatus.resolve(status.value());
            code = knownStatus == null ? "REQUEST_ERROR" : knownStatus.name();
            problem.setDetail("Запрос отклонён.");
        }
        problem.setType(URI.create("urn:room-booking:problem:" + code));
        problem.setProperty("code", code);
        return super.handleExceptionInternal(exception, problem, headers, status, request);
    }

    private List<Violation> violations(Exception exception) {
        List<Violation> violations = new ArrayList<>();
        if (exception instanceof MethodArgumentNotValidException invalid) {
            addFieldErrors(invalid.getBindingResult(), violations);
        } else if (exception instanceof HandlerMethodValidationException invalid) {
            for (var result : invalid.getParameterValidationResults()) {
                if (result instanceof ParameterErrors errors) {
                    addFieldErrors(errors, violations);
                    continue;
                }
                var parameter = result.getMethodParameter();
                var query = parameter.getParameterAnnotation(RequestParam.class);
                String name = query != null && !query.name().isBlank()
                        ? query.name() : parameter.getParameterName();
                for (var error : result.getResolvableErrors()) {
                    violations.add(new Violation(name, error.getDefaultMessage()));
                }
            }
        }
        return violations;
    }

    private void addFieldErrors(Errors errors, List<Violation> violations) {
        for (var error : errors.getFieldErrors()) {
            String message = error.isBindingFailure() ? "Неверный формат значения." : error.getDefaultMessage();
            violations.add(new Violation(error.getField(), message));
        }
    }

    private record Violation(String field, String message) {
    }
}
