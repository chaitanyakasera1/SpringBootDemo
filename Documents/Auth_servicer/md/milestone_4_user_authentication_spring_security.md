# Milestone 4: User Authentication (Login) & Spring Security

## 1. Overview & Goal
In **Milestone 4**, you will wire Spring Security's internal authentication engine to your database so users can log in with their email and password (`POST /api/auth/login`).

---

## 2. Core Concepts: How Spring Security Authenticates Under the Hood

Many beginners find Spring Security confusing because it handles authentication behind the scenes. Here is the exact flow:

1. **You receive credentials** in `AuthController` (`email` + `password`).
2. **You pass an unauthenticated token** (`UsernamePasswordAuthenticationToken`) to `AuthenticationManager.authenticate(...)`.
3. **`AuthenticationManager`** delegates to **`DaoAuthenticationProvider`**.
4. **`DaoAuthenticationProvider`** calls your **`CustomUserDetailsService.loadUserByUsername(email)`** to fetch the user's record (including their hashed password and roles) from PostgreSQL/MySQL.
5. **`DaoAuthenticationProvider`** uses your **`PasswordEncoder` (`BCrypt`)** to check if the raw password matches the stored hash.
   * **If it fails:** Throws `BadCredentialsException`.
   * **If it succeeds:** Returns a fully populated, authenticated `Authentication` object.

### Why Implement `UserDetailsService`?
Spring Security knows nothing about your custom `User` entity (`model/User.java`). `UserDetailsService` is the bridge interface that teaches Spring Security how to load a user from your specific database table and translate it into Spring's `UserDetails` format.

---

## 3. Step-by-Step Implementation

### Step 1: Create `CustomUserDetailsService`
Create a `security` package inside `com.auth.service.auth_service` (`src/main/java/com/auth/service/auth_service/security/`) and add `CustomUserDetailsService.java`:

#### File: `src/main/java/com/auth/service/auth_service/security/CustomUserDetailsService.java`
```java
package com.auth.service.auth_service.security;

import com.auth.service.auth_service.model.User;
import com.auth.service.auth_service.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Collections;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        // Fetch user from database using email as the login identifier
        User user = userRepository.findByEmail(email.toLowerCase().trim())
                .orElseThrow(() -> new UsernameNotFoundException("User not found with email: " + email));

        // Convert our User entity into Spring Security's UserDetails object
        return new org.springframework.security.core.userdetails.User(
                user.getEmail(),
                user.getPassword(),
                Collections.singletonList(new SimpleGrantedAuthority(user.getRole().name()))
        );
    }
}
```
* **Note on Method Naming:** Spring's interface method is named `loadUserByUsername(String username)`, even when you use an **email** to log in. Whatever identifier you pass into `UsernamePasswordAuthenticationToken` gets passed into this parameter.

---

### Step 2: Expose `AuthenticationManager` in `SecurityConfig`
Update `SecurityConfig.java` to expose `AuthenticationManager` as a Spring `@Bean` so `AuthService` can inject and use it.

#### File: `src/main/java/com/auth/service/auth_service/config/SecurityConfig.java`
```java
package com.auth.service.auth_service.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/auth/**").permitAll()
                .anyRequest().authenticated() // /api/health is now protected!
            );

        return http.build();
    }
}
```
*Notice that `/api/health` was removed from `.permitAll()`. This lets us verify that protected endpoints are locked down.*

---

### Step 3: Create `LoginRequest` DTO
Inside `com.auth.service.auth_service.dto`, create `LoginRequest.java`:

#### File: `src/main/java/com/auth/service/auth_service/dto/LoginRequest.java`
```java
package com.auth.service.auth_service.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class LoginRequest {

    @NotBlank(message = "Email is required")
    @Email(message = "Invalid email format")
    private String email;

    @NotBlank(message = "Password is required")
    private String password;
}
```

---

### Step 4: Add `loginUser` to `AuthService` and `AuthController`

#### Update `src/main/java/com/auth/service/auth_service/service/AuthService.java`
```java
package com.auth.service.auth_service.service;

import com.auth.service.auth_service.dto.LoginRequest;
import com.auth.service.auth_service.dto.MessageResponse;
import com.auth.service.auth_service.dto.RegisterRequest;
import com.auth.service.auth_service.model.Role;
import com.auth.service.auth_service.model.User;
import com.auth.service.auth_service.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;

    @Transactional
    public MessageResponse registerUser(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail().toLowerCase().trim())) {
            throw new IllegalArgumentException("Email is already registered!");
        }
        if (userRepository.existsByUsername(request.getUsername().trim())) {
            throw new IllegalArgumentException("Username is already taken!");
        }

        User user = User.builder()
                .username(request.getUsername().trim())
                .email(request.getEmail().toLowerCase().trim())
                .password(passwordEncoder.encode(request.getPassword()))
                .role(Role.ROLE_USER)
                .build();

        userRepository.save(user);
        return new MessageResponse("User registered successfully!");
    }

    public MessageResponse loginUser(LoginRequest request) {
        // Spring Security automatically validates email & BCrypt password hash
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        request.getEmail().toLowerCase().trim(),
                        request.getPassword()
                )
        );

        // If no exception was thrown, authentication succeeded!
        return new MessageResponse("Login successful for: " + authentication.getName());
    }
}
```

#### Update `src/main/java/com/auth/service/auth_service/controller/AuthController.java`
```java
package com.auth.service.auth_service.controller;

import com.auth.service.auth_service.dto.LoginRequest;
import com.auth.service.auth_service.dto.MessageResponse;
import com.auth.service.auth_service.dto.RegisterRequest;
import com.auth.service.auth_service.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    public ResponseEntity<MessageResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.registerUser(request));
    }

    @PostMapping("/login")
    public ResponseEntity<MessageResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.loginUser(request));
    }
}
```

---

## 4. Verification & Definition of Done
1. Restart your Spring Boot application.
2. **Test Protected Route:** Send `GET http://localhost:8080/api/health` in Postman. You should receive `403 Forbidden` because you are not authenticated.
3. **Test Valid Login:** Send `POST http://localhost:8080/api/auth/login` with your registered email and password:
   ```json
   {
     "email": "chaitanya@example.com",
     "password": "StrongPassword123"
   }
   ```
   You should receive `200 OK` with `{"message": "Login successful for: chaitanya@example.com"}`.
4. **Test Invalid Login:** Change one character in the password and send again. Spring Security blocks it with `403 Forbidden` / `401 Unauthorized`.