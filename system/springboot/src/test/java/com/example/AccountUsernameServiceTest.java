package com.example;

import com.example.common.enums.ResultCodeEnum;
import com.example.exception.CustomException;
import com.example.mapper.AccountUsernameMapper;
import com.example.service.AccountUsernameService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountUsernameServiceTest {

    @Mock
    AccountUsernameMapper mapper;

    @InjectMocks
    AccountUsernameService service;

    @Test
    void claimsUsernameForAccount() {
        when(mapper.insert("resident1", "COMMUNITY_USER", 12)).thenReturn(1);

        service.claim("resident1", "COMMUNITY_USER", 12);

        verify(mapper).insert("resident1", "COMMUNITY_USER", 12);
    }

    @Test
    void duplicateUsernameBecomesBusinessError() {
        when(mapper.insert("same-name", "STAFF", 3))
                .thenThrow(new DuplicateKeyException("uk_account_username"));

        CustomException error = assertThrows(CustomException.class,
                () -> service.claim("same-name", "STAFF", 3));

        assertEquals(ResultCodeEnum.USER_EXIST_ERROR.code, error.getCode());
        verify(mapper).insert("same-name", "STAFF", 3);
    }

    @Test
    void releasesUsernameWhenAccountIsDeleted() {
        when(mapper.deleteByAccount("ADMIN", 8)).thenReturn(1);

        service.release("ADMIN", 8);

        verify(mapper).deleteByAccount("ADMIN", 8);
    }
}
