package com.example.exception;

import com.example.common.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.UUID;

@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // Preserve the existing Result/code contract; older pages still check code rather than HTTP status.
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    @ResponseBody
    public Result uploadTooLarge(MaxUploadSizeExceededException e) {
        return Result.error("413", "Image must be under 5 MB");
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            ServletRequestBindingException.class, MissingServletRequestPartException.class})
    @ResponseBody
    public Result invalidRequest(Exception e) {
        return Result.error("400", "Invalid request parameters or body");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    @ResponseBody
    public Result methodNotAllowed(HttpRequestMethodNotSupportedException e) {
        return Result.error("405", "Request method not allowed");
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    @ResponseBody
    public Result unsupportedMedia(HttpMediaTypeNotSupportedException e) {
        return Result.error("415", "Unsupported request format");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    @ResponseBody
    public Result notFound(NoResourceFoundException e) {
        return Result.error("404", "API endpoint not found");
    }

    @ExceptionHandler(DuplicateKeyException.class)
    @ResponseBody
    public Result duplicateKey(DuplicateKeyException e) {
        // Username collisions are already translated by AccountUsernameService.
        return Result.error("409", "Duplicate record");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    @ResponseBody
    public Result integrity(DataIntegrityViolationException e) {
        return failure("409", "Database constraint conflict", e);
    }

    @ExceptionHandler({DataAccessResourceFailureException.class, CannotCreateTransactionException.class})
    @ResponseBody
    public Result databaseUnavailable(Exception e) {
        return failure("503", "Database connection unavailable", e);
    }

    @ExceptionHandler(QueryTimeoutException.class)
    @ResponseBody
    public Result databaseTimeout(QueryTimeoutException e) {
        return failure("504", "Database query timed out", e);
    }

    @ExceptionHandler(TransientDataAccessException.class)
    @ResponseBody
    public Result temporaryDatabaseError(TransientDataAccessException e) {
        return failure("503", "Database temporarily busy", e);
    }

    @ExceptionHandler(BadSqlGrammarException.class)
    @ResponseBody
    public Result databaseSchema(BadSqlGrammarException e) {
        return failure("500", "Database query or schema error", e);
    }

    @ExceptionHandler(DataAccessException.class)
    @ResponseBody
    public Result databaseError(DataAccessException e) {
        return failure("500", "Database operation failed", e);
    }

    @ExceptionHandler(CustomException.class)
    @ResponseBody
    public Result error(CustomException e) {
        if (e.getCode() != null && e.getCode().matches("5[0-9]{2}"))
            return failure(e.getCode(), e.getMsg(), e);
        return Result.error(e.getCode(), e.getMsg());
    }

    @ExceptionHandler(Exception.class)
    @ResponseBody
    public Result error(Exception e) {
        return failure("500", "Server error", e);
    }

    private Result failure(String code, String message, Exception e) {
        String errorId = UUID.randomUUID().toString();
        // Log class and source positions only. SQL parameter values, personal data and tokens
        // must not be included in the response or in the diagnostic log.
        log.error("LRT error {} code={} type={}", errorId, code, e.getClass().getName());
        Throwable cause = e;
        for (int level = 0; cause != null && level < 4; level++, cause = cause.getCause()) {
            log.error("LRT error {} cause={}", errorId, cause.getClass().getName());
            for (StackTraceElement frame : cause.getStackTrace()) {
                if (frame.getClassName().startsWith("com.example."))
                    log.error("LRT error {} at {}", errorId, frame);
            }
        }

        Result result = Result.error(code, message);
        result.setErrorId(errorId);
        return result;
    }
}
