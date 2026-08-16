package com.example.fineract.web;

import com.example.fineract.client.FineractApiException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Surfaces Fineract's own error body to the caller instead of a generic 500,
 * which makes validation problems (bad enum codes, dates, etc.) far easier to debug.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(FineractApiException.class)
    public ProblemDetail handleFineract(FineractApiException ex) {
        HttpStatus status = HttpStatus.resolve(ex.getStatusCode());
        ProblemDetail problem = ProblemDetail.forStatus(
                status != null ? status : HttpStatus.BAD_GATEWAY);
        problem.setTitle("Fineract API error");
        problem.setDetail(ex.getBody());
        return problem;
    }
}
