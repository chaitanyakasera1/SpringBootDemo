# Milestone 6: Exception Handling & Clean API Responses

## 1. Overview & Goal
Currently, if a user registers with an already-used email, enters a 3-character password, or sends an expired JWT, Spring Boot either throws an unhandled exception (`500 Internal Server Error` with a massive stack trace) or returns a blank `403 Forbidden` body. In **Milestone 6**, you will centralize error handling with `@RestControllerAdvice` so every error returns a predictable, clean JSON object.

---

## 2. Core Concepts: The Why, When, and How

### A. Why Centralize Exception Handling?
* **Frontend & Mobile Friendly:** Your UI or mobile app needs consistent fields (`status`, `message`, `timestamp`, `errors`) to display helpful alerts like *"Email is already registered"* instead of generic *"Something went wrong"* crashes.
* **Security:** Exposing raw Java stack traces leaks internal class names, SQL queries, and framework versions to potential attackers.
* **Clean Controllers:** Using `@RestControllerAdvice` eliminates repetitive `try { ... } catch { ... }` blocks inside every controller method.

### B. Custom Exceptions vs. Framework Exceptions
* **Custom Exceptions (`UserAlreadyExistsException`):** Represent domain-specific business rule violations.
* **Framework Exceptions:**
  * `MethodArgumentNotValidException`: Thrown when `@Valid` fails on a DTO (e.g., invalid email format).
  * `BadCredentialsException`: Thrown by `AuthenticationManager` when login password/email is wrong.
  * `JwtException`: Thrown by JJWT when a token is malformed, tampered with, or expired.

---

## 3. Step-by-Step Implementation

### Step 1: Create Standardized `ErrorResponse` DTO
Inside `com.auth.service.auth_service.dto`, create `ErrorResponse.java`:

#### File: `src/main/java/com/auth/service/auth_service/dto/ErrorResponse.java`
```java
package com.auth.service.auth_service.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL) // Omit 'validationErrors' field when null
public class ErrorResponse {
    private LocalDateTime timestamp;
    private int status;
    private String error;
    private String message;
    private String path;
    private Map<String, String> validationErrors;
}
```

---

### Step 2: Create Custom Domain Exception
Inside `com.auth.service.auth_service.exception`, create `UserAlreadyExistsException.java`:

#### File: `src/main/java/com/auth/service/auth_service/exception/UserAlreadyExistsException.java`
```java
package com.auth.service.auth_service.exception;

public class UserAlreadyExistsException extends RuntimeException {
    public UserAlreadyExistsException(String message) {
        super(message);
    }
}
```
Update `AuthService.registerUser` to throw `UserAlreadyExistsException` instead of `IllegalArgumentException` when an email or username already exists.

---

### Step 3: Create `GlobalExceptionHandler`
Inside `com.auth.service.auth_service.exception`, create `GlobalExceptionHandler.java`:

#### File: `src/main/java/com/auth/service/auth_service/exception/GlobalExceptionHandler.java`
```java
package com.auth.service.auth_service.exception;

import com.auth.service.auth_service.dto.ErrorResponse;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    // 1. Handle duplicate email or username (409 Conflict)
    @ExceptionHandler(UserAlreadyExistsException.class)
    public ResponseEntity<ErrorResponse> handleUserAlreadyExists(
            UserAlreadyExistsException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(), null);
    }

    // 2. Handle DTO @Valid validation failures (400 Bad Request)
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationErrors(
            MethodArgumentNotValidException ex, HttpServletRequest request) {
        Map<String, String> errors = new HashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            errors.put(error.getField(), error.getDefaultMessage());
        }
        return buildResponse(HttpStatus.BAD_REQUEST, "Validation failed", request.getRequestURI(), errors);
    }

    // 3. Handle wrong email or password on login (401 Unauthorized)
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ErrorResponse> handleBadCredentials(
            BadCredentialsException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.UNAUTHORIZED, "Invalid email or password", request.getRequestURI(), null);
    }

    // 4. Handle invalid or expired JWT tokens (401 Unauthorized)
    @ExceptionHandler(JwtException.class)
    public ResponseEntity<ErrorResponse> handleJwtException(
            JwtException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.UNAUTHORIZED, "Invalid or expired JWT token", request.getRequestURI(), null);
    }

    // 5. Handle role permission denied (403 Forbidden)
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(
            AccessDeniedException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.FORBIDDEN, "You do not have permission to access this resource", request.getRequestURI(), null);
    }

    // 6. Fallback for any other unexpected server errors (500 Internal Server Error)
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGenericException(
            Exception ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred", request.getRequestURI(), null);
    }

    private ResponseEntity<ErrorResponse> buildResponse(
            HttpStatus status, String message, String path, Map<String, String> validationErrors) {
        ErrorResponse response = ErrorResponse.builder()
                .timestamp(LocalDateTime.now())
                .status(status.value())
                .error(status.getReasonPhrase())
                .message(message)
                .path(path)
                .validationErrors(validationErrors)
                .build();
        return ResponseEntity.status(status).body(response);
    }
}
```

---

### Step 4: Catch JWT Errors Inside `JwtAuthenticationFilter`
Because `JwtAuthenticationFilter` runs **before** controllers, exceptions thrown inside a filter bypass `@RestControllerAdvice` unless delegated to `HandlerExceptionResolver`. Update `JwtAuthenticationFilter` to forward JWT errors cleanly:

#### Update `JwtAuthenticationFilter.java`
Inject `@Qualifier("handlerExceptionResolver") private final HandlerExceptionResolver resolver;` and wrap the JWT extraction/validation block in a `try-catch`:

```java
// Inside JwtAuthenticationFilter:
// Add field:
// private final HandlerExceptionResolver handlerExceptionResolver;

try {
    final String jwt = authHeader.substring(7);
    final String userEmail = jwtService.extractUsername(jwt);

    if (userEmail != null && SecurityContextHolder.getContext().getAuthentication() == null) {
        UserDetails userDetails = this.userDetailsService.loadUserByUsername(userEmail);

        if (jwtService.isTokenValid(jwt, userDetails)) {
            UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                    userDetails, null, userDetails.getAuthorities()
            );
            authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authToken);
        }
    }
    filterChain.doFilter(request, response);
} catch (Exception ex) {
    // Delegates JwtException directly to GlobalExceptionHandler!
    handlerExceptionResolver.resolveException(request, response, null, ex);
}
```
*(Note: Lombok's `@RequiredArgsConstructor` works automatically if you name the field `handlerExceptionResolver`, because Spring Boot auto-configures a primary `HandlerExceptionResolver` bean.)*

---

## 4. Verification & Definition of Done
Test each failure scenario in Postman and confirm clean JSON responses:
1. **Duplicate Email (`POST /api/auth/register`):** Returns `409 Conflict` with `"message": "Email is already registered!"`.
2. **Invalid Input (`POST /api/auth/register` with `"password": "123"`):** Returns `400 Bad Request` with `"validationErrors": { "password": "Password must be at least 8 characters long" }`.
3. **Wrong Password (`POST /api/auth/login`):** Returns `401 Unauthorized` with `"message": "Invalid email or password"`.
4. **Tampered JWT (`GET /api/health` with modified token):** Returns `401 Unauthorized` with `"message": "Invalid or expired JWT token"`.