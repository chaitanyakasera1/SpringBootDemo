# Milestone 7: Role-Based Access Control (RBAC) & User Profile

## 1. Overview & Goal
Now that users can register, log in, and send valid JWTs, your application needs to answer two questions on protected endpoints:
1. **"Who is making this request?"** -> Build `GET /api/users/me` to return the logged-in user's profile.
2. **"Are they allowed to perform this action?"** -> Protect admin-only endpoints so normal users (`ROLE_USER`) are blocked while administrators (`ROLE_ADMIN`) are permitted.

---

## 2. Core Concepts: The Why, When, and How

### A. Authentication vs. Authorization
* **Authentication (`401 Unauthorized`):** Verifying *who* you are (checked via JWT in Milestone 5).
* **Authorization (`403 Forbidden`):** Verifying *what* you are allowed to do based on your role or permissions.

### B. How `@PreAuthorize` and `ROLE_` Prefix Work
* When you enable `@EnableMethodSecurity` in `SecurityConfig`, you can annotate any controller or service method with `@PreAuthorize("hasRole('ADMIN')")`.
* **Crucial Spring Security Convention:** `hasRole('ADMIN')` automatically prepends `ROLE_` and checks for the authority `ROLE_ADMIN`. Because our `Role` enum already defines `ROLE_USER` and `ROLE_ADMIN`, they match seamlessly!

### C. Reading the Logged-In User (`@AuthenticationPrincipal`)
Once `JwtAuthenticationFilter` stores the authenticated `UserDetails` inside `SecurityContextHolder`, any controller method can inject `@AuthenticationPrincipal UserDetails currentUser` directly as a parameter—no manual token parsing needed in your controllers!

---

## 3. Step-by-Step Implementation

### Step 1: Enable Method Security in `SecurityConfig`
Open `SecurityConfig.java` and add `@EnableMethodSecurity` above the class declaration:

```java
@Configuration
@EnableWebSecurity
@EnableMethodSecurity // Enables @PreAuthorize annotations
@RequiredArgsConstructor
public class SecurityConfig {
    // ... existing beans remain unchanged
}
```

---

### Step 2: Create `UserProfileResponse` DTO
Never return the `User` database entity directly from a controller (it contains the hashed `password` field). Create a dedicated response DTO inside `com.auth.service.auth_service.dto`:

#### File: `src/main/java/com/auth/service/auth_service/dto/UserProfileResponse.java`
```java
package com.auth.service.auth_service.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class UserProfileResponse {
    private Long id;
    private String username;
    private String email;
    private String role;
    private LocalDateTime createdAt;
}
```

---

### Step 3: Create `UserService`
Inside `com.auth.service.auth_service.service`, create `UserService.java` to fetch the user entity by email and map it to `UserProfileResponse`:

#### File: `src/main/java/com/auth/service/auth_service/service/UserService.java`
```java
package com.auth.service.auth_service.service;

import com.auth.service.auth_service.dto.UserProfileResponse;
import com.auth.service.auth_service.model.User;
import com.auth.service.auth_service.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;

    public UserProfileResponse getCurrentUserProfile(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        return UserProfileResponse.builder()
                .id(user.getId())
                .username(user.getUsername())
                .email(user.getEmail())
                .role(user.getRole().name())
                .createdAt(user.getCreatedAt())
                .build();
    }
}
```

---

### Step 4: Create `UserController` & `AdminController`

#### File: `src/main/java/com/auth/service/auth_service/controller/UserController.java`
```java
package com.auth.service.auth_service.controller;

import com.auth.service.auth_service.dto.UserProfileResponse;
import com.auth.service.auth_service.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping("/me")
    public ResponseEntity<UserProfileResponse> getMyProfile(
            @AuthenticationPrincipal UserDetails currentUser) {
        return ResponseEntity.ok(userService.getCurrentUserProfile(currentUser.getUsername()));
    }
}
```

#### File: `src/main/java/com/auth/service/auth_service/controller/AdminController.java`
```java
package com.auth.service.auth_service.controller;

import com.auth.service.auth_service.dto.MessageResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    @GetMapping("/dashboard")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<MessageResponse> getAdminDashboard() {
        return ResponseEntity.ok(new MessageResponse("Welcome to the Admin Dashboard! Sensitive metrics here."));
    }
}
```

---

## 4. Verification & Definition of Done
1. **Test User Profile:** Log in as your regular user (`ROLE_USER`), copy the JWT, and send `GET http://localhost:8080/api/users/me` with `Authorization: Bearer <token>`.
   * **Result:** `200 OK` returning `id`, `username`, `email`, `role`, and `createdAt` (and **no** `password` field!).
2. **Test Admin Block:** Using the same `ROLE_USER` token, send `GET http://localhost:8080/api/admin/dashboard`.
   * **Result:** `403 Forbidden` with `"You do not have permission to access this resource"`.
3. **Promote User & Retest:** In your database tool, run:
   ```sql
   UPDATE users SET role = 'ROLE_ADMIN' WHERE email = 'chaitanya@example.com';
   ```
   Call `GET http://localhost:8080/api/admin/dashboard` again.
   * **Result:** `200 OK` with `"Welcome to the Admin Dashboard! Sensitive metrics here."`