package com.example.service;

import com.example.common.enums.ResultCodeEnum;
import com.example.exception.CustomException;
import com.example.mapper.AccountUsernameMapper;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountUsernameService {

    @Resource
    private AccountUsernameMapper mapper;

    @Transactional(propagation = Propagation.MANDATORY)
    public void claim(String username, String accountType, Integer accountId) {
        try {
            mapper.insert(username, accountType, accountId);
        } catch (DuplicateKeyException e) {
            throw new CustomException(ResultCodeEnum.USER_EXIST_ERROR);
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void release(String accountType, Integer accountId) {
        mapper.deleteByAccount(accountType, accountId);
    }
}
