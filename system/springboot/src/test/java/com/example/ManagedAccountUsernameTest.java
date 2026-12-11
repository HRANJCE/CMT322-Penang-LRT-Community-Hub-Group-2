package com.example;

import com.example.entity.Admin;
import com.example.mapper.AdminMapper;
import com.example.mapper.StaffMapper;
import com.example.service.AccountUsernameService;
import com.example.service.AdminService;
import com.example.service.StaffService;
import com.example.utils.TokenUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ManagedAccountUsernameTest {

    @Mock
    AdminMapper adminMapper;

    @Mock
    StaffMapper staffMapper;

    @Mock
    AccountUsernameService accountUsernameService;

    @Mock
    TokenUtils tokenUtils;

    @InjectMocks
    AdminService adminService;

    @InjectMocks
    StaffService staffService;

    @Test
    void adminCreationRegistersGlobalUsername() {
        when(adminMapper.insert(any(Admin.class))).thenAnswer(invocation -> {
            Admin account = invocation.getArgument(0);
            account.setId(31);
            return 1;
        });

        adminService.addManaged(validAccount("admin31"), "ADMIN");

        verify(accountUsernameService).claim("admin31", "ADMIN", 31);
    }

    @Test
    void staffCreationRegistersGlobalUsername() {
        when(staffMapper.insert(any(Admin.class))).thenAnswer(invocation -> {
            Admin account = invocation.getArgument(0);
            account.setId(42);
            return 1;
        });

        staffService.addManaged(validAccount("staff42"), "STAFF");

        verify(accountUsernameService).claim("staff42", "STAFF", 42);
    }

    @Test
    void adminDeletionReleasesGlobalUsername() {
        when(adminMapper.deleteByIdAndRole(31, "ADMIN")).thenReturn(1);

        adminService.deleteManaged(31, "ADMIN");

        verify(accountUsernameService).release("ADMIN", 31);
    }

    @Test
    void staffDeletionReleasesGlobalUsername() {
        when(staffMapper.deleteByIdAndRole(42, "STAFF")).thenReturn(1);

        staffService.deleteManaged(42, "STAFF");

        verify(accountUsernameService).release("STAFF", 42);
    }

    private Admin validAccount(String username) {
        Admin account = new Admin();
        account.setUsername(username);
        account.setName("Account Owner");
        account.setEmail("owner@example.com");
        account.setPhone("60123456789");
        account.setPassword("valid-password");
        return account;
    }
}
