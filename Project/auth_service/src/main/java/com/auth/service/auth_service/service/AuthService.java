package com.auth.service.auth_service.service;

import com.auth.service.auth_service.model.Role;
import com.auth.service.auth_service.model.User;
import com.auth.service.auth_service.repository.UserRepository;
import com.auth.service.auth_service.dto.MessageResponse;
import com.auth.service.auth_service.dto.RegisterRequest;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public MessageResponse registerUser(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail().toLowerCase(Locale.ROOT).trim())) {
            throw new IllegalArgumentException("Email is already registered!");
        }

        if(userRepository.existsByUsername(request.getUsername().trim())){
            throw new IllegalArgumentException("Username is already taken!");
        }

        User user = User.builder()
                .username(request.getUsername().trim())
                .email(request.getEmail().toLowerCase(Locale.ROOT).trim())
                .password(passwordEncoder.encode(request.getPassword()))
                .role(Role.ROLE_USER)
                .build();
        userRepository.save(user);
        return new MessageResponse("User registered successfully!");
    }
}
