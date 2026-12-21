package com.oastudio.api.service;

import com.oastudio.api.dto.request.AdminRequest;
import com.oastudio.api.exception.LoginLockedException;
import com.oastudio.api.repository.AdminRepository;
import com.oastudio.api.security.LoginAttemptService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.JwtEncoder;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthenticationServiceImplTest {

    @Mock AuthenticationManager authenticationManager;
    @Mock JwtEncoder jwtEncoder;
    @Mock LoginAttemptService loginAttemptService;
    @Mock AdminRepository adminRepository;
    @InjectMocks AuthenticationServiceImpl authenticationService;

    @Test
    void lockedUserIsRejectedBeforePasswordCheck() {
        doThrow(new LoginLockedException()).when(loginAttemptService).acquire("1.1.1.1", "alice");

        assertThatThrownBy(() -> authenticationService.login(new AdminRequest("alice", "pw"), "1.1.1.1"))
                .isInstanceOf(LoginLockedException.class);
        verifyNoInteractions(authenticationManager);
    }

    @Test
    void wrongPasswordStaysCountedAsFailure() {
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("bad"));

        assertThatThrownBy(() -> authenticationService.login(new AdminRequest("alice", "pw"), "1.1.1.1"))
                .isInstanceOf(BadCredentialsException.class);
        verify(loginAttemptService).acquire("1.1.1.1", "alice");
        verify(loginAttemptService, never()).recordSuccess(any(), any());
    }
}
