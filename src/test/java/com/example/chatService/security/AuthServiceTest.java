package com.example.chatService.security;

import com.example.chatService.dto.RegisterRequest;
import com.example.chatService.entity.AuthProvider;
import com.example.chatService.entity.Role;
import com.example.chatService.entity.User;
import com.example.chatService.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {
    @Mock AuthenticationManager authenticationManager;
    @Mock JwtTokenProvider tokens;
    @Mock UserRepository users;
    @Mock PasswordEncoder passwordEncoder;
    @Mock RedisTemplate<String, String> redis;
    @Mock CookieUtil cookies;
    @InjectMocks AuthService service;

    @Test
    void registersLocalUserWithEncodedPasswordAndDefaultRole() {
        when(passwordEncoder.encode("test-password")).thenReturn("encoded-password");

        service.register(new RegisterRequest("Alice", "test-password", "alice@example.com"));

        ArgumentCaptor<User> user = ArgumentCaptor.forClass(User.class);
        verify(users).save(user.capture());
        assertThat(user.getValue())
                .extracting(User::getUsername, User::getEmail, User::getPassword,
                        User::getProvider, User::getRole)
                .containsExactly("Alice", "alice@example.com", "encoded-password",
                        AuthProvider.LOCAL, Role.USER);
    }

    @Test
    void rejectsDuplicateEmailWithoutEncodingOrSaving() {
        when(users.existsByEmail("alice@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.register(
                new RegisterRequest("Alice", "test-password", "alice@example.com")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("이미 존재하는 이메일입니다");

        verify(users, never()).save(any());
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void rejectsRefreshWithoutCookieBeforeTokenOrRedisLookup() {
        assertThatThrownBy(() -> service.refresh(
                new MockHttpServletRequest(), new MockHttpServletResponse()))
                .hasMessage("Refresh Token missing");

        verifyNoInteractions(tokens, redis, users);
    }

    @Test
    void logoutResolvesCookieUserAndClearsStoredTokenAndCookie() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        when(cookies.tryResolveUserFromRefreshCookie(request)).thenReturn("alice");

        service.logout(response, null, request);

        verify(redis).delete("RT:current:alice");
        verify(cookies).clearRefreshTokenCookie(response);
    }
}
