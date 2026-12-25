package com.example.exception;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.BadSqlGrammarException;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void distinguishesInvalidSessionAndPermissionFailure() {
        assertEquals("401", handler.error(new CustomException("401", "Invalid or expired session")).getCode());
        assertEquals("403", handler.error(new CustomException("403", "Administrator permission required")).getCode());
    }

    @Test
    void distinguishesDatabaseFailuresAndDoesNotExposeSensitiveDetails() {
        var connection = handler.databaseUnavailable(new DataAccessResourceFailureException("secret connection detail"));
        assertEquals("503", connection.getCode());
        assertEquals("Database connection unavailable", connection.getMsg());
        assertNotNull(connection.getErrorId());

        var schema = handler.databaseSchema(new BadSqlGrammarException("private task", "secret SQL", new SQLException("secret")));
        assertEquals("500", schema.getCode());
        assertEquals("Database query or schema error", schema.getMsg());
        assertNotNull(schema.getErrorId());

        assertEquals("504", handler.databaseTimeout(new QueryTimeoutException("secret query")).getCode());
        assertEquals("409", handler.duplicateKey(new DuplicateKeyException("secret key")).getCode());
    }

    @Test
    void unexpectedExceptionReturnsReferenceNotRawMessage() {
        var result = handler.error(new NullPointerException("private data"));
        assertEquals("500", result.getCode());
        assertNotNull(result.getErrorId());
        assertFalse(result.getMsg().contains("private"));
    }
}
