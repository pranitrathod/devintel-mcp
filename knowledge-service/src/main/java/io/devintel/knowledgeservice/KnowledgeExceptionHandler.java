package io.devintel.knowledgeservice;

import org.springframework.dao.DataAccessException;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
class KnowledgeExceptionHandler extends ResponseEntityExceptionHandler {
    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail invalid() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
            "Provide nonblank fields. Limits are 200 characters for title, 50000 for body and 2000 for query.");
    }

    @ExceptionHandler({DataAccessException.class, RestClientException.class})
    ProblemDetail unavailable(RuntimeException ex) {
        logger.error("Knowledge dependency unavailable", ex);
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, "Knowledge service temporarily unavailable.");
    }
}
