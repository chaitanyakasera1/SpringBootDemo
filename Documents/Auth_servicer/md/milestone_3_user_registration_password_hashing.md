# Milestone 3: User Registration (Sign-Up) & Password Hashing

## 1. Overview & Goal
In **Milestone 3**, you will build the user registration pipeline (`POST /api/auth/register`). You will validate incoming user data, prevent duplicate registrations, securely hash passwords using **BCrypt**, and store the user in your database.

---

## 2. Core Concepts: The Why, When, and How

### A. Why Hash Passwords (and Why BCrypt)?
* **Never store plain-text passwords:** If your database is ever leaked, attackers immediately gain every user's password (which users often reuse on banking and email sites).
* **Hashing vs. Encryption:** Encryption is two-way (can be decrypted with a key). Hashing is **one-way**—you cannot reverse a hash back into the original password. During login, you hash the incoming password and compare hashes.
* **Why BCrypt?** Fast hashing algorithms like MD5 or SHA-256 can be brute-forced at billions of guesses per second on modern GPUs. **BCrypt** is deliberately slow and automatically includes a random **salt** (random characters added before hashing) so two users with the exact same password produce completely different hashes.

### B. Why Use DTOs (Data Transfer Objects) Instead of Entities?
* **Security (Mass Assignment Protection):** If your controller accepts a `User` entity directly, a malicious user could send `"role": "ROLE_ADMIN"` in the JSON body and grant themselves admin privileges!
* **Decoupling:** A `RegisterRequest` DTO defines *only* what the client is allowed to send (`username`, `email`, `password`), while an `AuthResponse` DTO ensures you never accidentally serialize and return the hashed `password` field in API responses.

### C. Layered Architecture (`Controller -> Service -> Repository`)
* **Controller (`AuthController`):** Handles HTTP details (URLs, status codes, JSON parsing, input validation). Contains zero business logic.
* **Service (`AuthService`):** Contains business rules (checking duplicate emails, hashing passwords, assigning default roles).
* **Repository (`UserRepository`):** Talks strictly to the database.

---

## 3. Step-by-Step Implementation

### Step 1: Add Spring Security & Validation Dependencies to `pom.xml`
Add these two starters to `pom.xml` and reload Maven:

```xml
<!-- Spring Security (Provides BCryptPasswordEncoder & Security Filters) -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-security</artifactId>
</dependency>

<!-- Jakarta Bean Validation (@NotBlank, @Email, @Size) -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-validation</artifactId>
</dependency>
```
*(Important: Adding `spring-boot-starter-security` immediately locks down all endpoints by default with a generated console password. In Step 2, we configure `SecurityConfig` to open `/api/auth/**`.)*

---

### Step 2: Create Initial `SecurityConfig`
Inside `com.auth.service.auth_service.config`, create `SecurityConfig.java`. For Milestone 3, we expose the `BCryptPasswordEncoder` bean and allow access to `/api/auth/**` so you can test registration.

#### File: `src/main/java/com/auth/service/auth_service/config/SecurityConfig.java`
```java
package com.auth.service.auth_service.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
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
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            // Disable CSRF because we are building a stateless REST API (not browser form sessions)
            .csrf(AbstractHttpConfigurer::disable)
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/auth/**", "/api/health").permitAll()
                .anyRequest().authenticated()
            );

        return http.build();
    }
}
```
* **Why disable CSRF?** Cross-Site Request Forgery (CSRF) exploits browser cookies sent automatically on cross-site requests. Since REST APIs authenticate via explicit `Authorization` headers (implemented in Milestone 5), CSRF protection is unnecessary and would block `POST` requests from Postman/mobile clients.

---

### Step 3: Create Request and Response DTOs
Inside `com.auth.service.auth_service.dto`, create `RegisterRequest.java` and `MessageResponse.java`:

#### File: `src/main/java/com/auth/service/auth_service/dto/RegisterRequest.java`
```java
package com.auth.service.auth_service.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RegisterRequest {

    @NotBlank(message = "Username is required")
    @Size(min = 3, max = 50, message = "Username must be between 3 and 50 characters")
    private String username;

    @NotBlank(message = "Email is required")
    @Email(message = "Please provide a valid email address")
    private String email;

    @NotBlank(message = "Password is required")
    @Size(min = 8, max = 100, message = "Password must be at least 8 characters long")
    private String password;
}
```

#### File: `src/main/java/com/auth/service/auth_service/dto/MessageResponse.java`
```java
package com.auth.service.auth_service.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class MessageResponse {
    private String message;
}
```

---

### Step 4: Create `AuthService`
Inside `com.auth.service.auth_service.service`, create `AuthService.java`:

#### File: `src/main/java/com/auth/service/auth_service/service/AuthService.java`
```java
package com.auth.service.auth_service.service;

import com.auth.service.auth_service.dto.MessageResponse;
import com.auth.service.auth_service.dto.RegisterRequest;
import com.auth.service.auth_service.model.Role;
import com.auth.service.auth_service.model.User;
import com.auth.service.auth_service.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public MessageResponse registerUser(RegisterRequest request) {
        // 1. Check if email is already taken
        if (userRepository.existsByEmail(request.getEmail().toLowerCase().trim())) {
            throw new IllegalArgumentException("Email is already registered!");
        }

        // 2. Check if username is already taken
        if (userRepository.existsByUsername(request.getUsername().trim())) {
            throw new IllegalArgumentException("Username is already taken!");
        }

        // 3. Build new User entity with hashed password and default ROLE_USER
        User user = User.builder()
                .username(request.getUsername().trim())
                .email(request.getEmail().toLowerCase().trim())
                .password(passwordEncoder.encode(request.getPassword()))
                .role(Role.ROLE_USER)
                .build();

        // 4. Persist to database
        userRepository.save(user);

        return new MessageResponse("User registered successfully!");
    }
}
```
* **Why `.toLowerCase().trim()` on email?** Users frequently type `User@Email.com` on mobile keyboards with auto-capitalization. Normalizing emails prevents duplicate accounts with different casing.

---

### Step 5: Create `AuthController`
Inside `com.auth.service.auth_service.controller`, create `AuthController.java`:

#### File: `src/main/java/com/auth/service/auth_service/controller/AuthController.java`
```java
package com.auth.service.auth_service.controller;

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
        MessageResponse response = authService.registerUser(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
```
* **Why `@Valid`?** Without `@Valid`, Spring ignores `@NotBlank`, `@Email`, and `@Size` annotations on `RegisterRequest`. Adding `@Valid` triggers validation automatically before your method body runs.

---

## 4. Verification & Definition of Done
1. Restart your Spring Boot server.
2. Open **Postman** (or run `curl`) and send a `POST` request to `http://localhost:8080/api/auth/register`:
   * **Headers:** `Content-Type: application/json`
   * **Body (raw JSON):**
     ```json
     {
       "username": "chaitanya",
       "email": "chaitanya@example.com",
       "password": "StrongPassword123"
     }
     ```
3. **Expected Results:**
   * Status code: `201 Created` with `{"message": "User registered successfully!"}`.
   * Sending the same request again fails (we will format this error cleanly in Milestone 6).
   * Querying `SELECT * FROM users;` in your database shows the password stored as a 60-character BCrypt hash starting with `$2a$10$...`.