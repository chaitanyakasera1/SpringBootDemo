# Milestone 5: Token-Based Authentication with JWT

## 1. Overview & Goal
Right now, `POST /api/auth/login` verifies a user's password and says `"Login successful"`, but the server immediately forgets who they are on the very next HTTP request. In **Milestone 5**, you will implement **JSON Web Tokens (JWT)** so your API issues a cryptographically signed token on login and validates that token on every protected request.

---

## 2. Core Concepts: The Why, When, and How

### A. Why Stateless JWT Over Server Sessions?
* **Stateful Sessions:** Traditional websites store a `JSESSIONID` in server memory. If you scale to 3 backend servers or build a mobile app (Android/iOS/Kotlin Multiplatform), managing sticky sessions across servers becomes complex.
* **Stateless JWT:** When a user logs in, the server creates a compact, digitally signed JSON string containing the user's email and expiration timestamp, signed with a secret key only the server knows.
  * The client stores this token and attaches it to future requests: `Authorization: Bearer <token>`.
  * The server verifies the cryptographic signature without hitting session memory. If anyone tampers with even one letter of the token, the signature check fails immediately.

### B. Anatomy of a JWT (`Header.Payload.Signature`)
A JWT consists of three Base64-encoded parts separated by dots:
1. **Header:** Token type (`JWT`) and signing algorithm (`HS256`).
2. **Payload (Claims):** User identity (`sub`: email), issued time (`iat`), and expiration (`exp`). *(Note: Payload is readable by anyone who decodes Base64—**never** put passwords or sensitive secrets inside a JWT!)*
3. **Signature:** `HMACSHA256(base64(header) + "." + base64(payload), SECRET_KEY)`. Guarantees authenticity.

### C. How `OncePerRequestFilter` Works
Every incoming HTTP request passes through a chain of Spring Security filters before reaching your `@RestController`. We will insert a custom **`JwtAuthenticationFilter`** right before Spring's default `UsernamePasswordAuthenticationFilter` to inspect the `Authorization` header, validate the token, and load the user into `SecurityContextHolder`.

---

## 3. Step-by-Step Implementation

### Step 1: Add JJWT Dependencies to `pom.xml`
Add the standard `io.jsonwebtoken` (JJWT `0.12.6`) libraries to `pom.xml` and reload Maven:

```xml
<!-- JJWT API, Implementation, and Jackson JSON Processor -->
<dependency>
    <groupId>io.jsonwebtoken</groupId>
    <artifactId>jjwt-api</artifactId>
    <version>0.12.6</version>
</dependency>
<dependency>
    <groupId>io.jsonwebtoken</groupId>
    <artifactId>jjwt-impl</artifactId>
    <version>0.12.6</version>
    <scope>runtime</scope>
</dependency>
<dependency>
    <groupId>io.jsonwebtoken</groupId>
    <artifactId>jjwt-jackson</artifactId>
    <version>0.12.6</version>
    <scope>runtime</scope>
</dependency>
```

---

### Step 2: Add JWT Secret & Expiration to `application.yml`
Add a `jwt` block to `src/main/resources/application.yml`.
*(Important: For `HS256`, the secret key must be at least **256 bits / 32 characters** long.)*

```yaml
jwt:
  secret: "404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970"
  expiration-ms: 86400000 # 24 hours in milliseconds (1000 * 60 * 60 * 24)
```

---

### Step 3: Create `JwtService`
Inside `com.auth.service.auth_service.security`, create `JwtService.java` to handle token generation, parsing, and validation:

#### File: `src/main/java/com/auth/service/auth_service/security/JwtService.java`
```java
package com.auth.service.auth_service.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

@Service
public class JwtService {

    @Value("${jwt.secret}")
    private String secretKey;

    @Value("${jwt.expiration-ms}")
    private long jwtExpirationMs;

    // Extract email (subject) from JWT
    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        final Claims claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }

    // Generate token for an authenticated user
    public String generateToken(UserDetails userDetails) {
        return generateToken(new HashMap<>(), userDetails);
    }

    public String generateToken(Map<String, Object> extraClaims, UserDetails userDetails) {
        return Jwts.builder()
                .claims(extraClaims)
                .subject(userDetails.getUsername())
                .issuedAt(new Date(System.currentTimeMillis()))
                .expiration(new Date(System.currentTimeMillis() + jwtExpirationMs))
                .signWith(getSignInKey())
                .compact();
    }

    // Validate token belongs to user and is not expired
    public boolean isTokenValid(String token, UserDetails userDetails) {
        final String username = extractUsername(token);
        return (username.equals(userDetails.getUsername())) && !isTokenExpired(token);
    }

    private boolean isTokenExpired(String token) {
        return extractExpiration(token).before(new Date());
    }

    private Date extractExpiration(String token) {
        return extractClaim(token, Claims::getExpiration);
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSignInKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private SecretKey getSignInKey() {
        byte[] keyBytes = Decoders.BASE64.decode(secretKey);
        return Keys.hmacShaKeyFor(keyBytes);
    }
}
```

---

### Step 4: Create `JwtAuthenticationFilter`
Inside `com.auth.service.auth_service.security`, create `JwtAuthenticationFilter.java`:

#### File: `src/main/java/com/auth/service/auth_service/security/JwtAuthenticationFilter.java`
```java
package com.auth.service.auth_service.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final CustomUserDetailsService userDetailsService;

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {

        final String authHeader = request.getHeader("Authorization");

        // 1. If no Bearer token is present, pass request along the filter chain
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        // 2. Extract raw token after "Bearer " (7 characters)
        final String jwt = authHeader.substring(7);
        final String userEmail = jwtService.extractUsername(jwt);

        // 3. If email extracted and user is not yet authenticated in this request's SecurityContext
        if (userEmail != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            UserDetails userDetails = this.userDetailsService.loadUserByUsername(userEmail);

            if (jwtService.isTokenValid(jwt, userDetails)) {
                UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                        userDetails,
                        null,
                        userDetails.getAuthorities()
                );
                authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

                // 4. Mark request as authenticated for Spring Security
                SecurityContextHolder.getContext().setAuthentication(authToken);
            }
        }

        filterChain.doFilter(request, response);
    }
}
```

---

### Step 5: Update `SecurityConfig` to Use Stateless Sessions & JWT Filter
Update `SecurityConfig.java` to register `JwtAuthenticationFilter` and disable HTTP sessions (`SessionCreationPolicy.STATELESS`):

#### File: `src/main/java/com/auth/service/auth_service/config/SecurityConfig.java`
```java
package com.auth.service.auth_service.config;

import com.auth.service.auth_service.security.JwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthFilter;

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
            .sessionManagement(session -> session
                .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/auth/**").permitAll()
                .anyRequest().authenticated()
            )
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
```

---

### Step 6: Create `AuthResponse` DTO and Update `AuthService` & `AuthController`

#### File: `src/main/java/com/auth/service/auth_service/dto/AuthResponse.java`
```java
package com.auth.service.auth_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@AllArgsConstructor
public class AuthResponse {
    private String token;
    private String type;
    private String email;
    private String role;
}
```

#### Update `AuthService.java` (`loginUser` method)
Inject `JwtService` into `AuthService` and return `AuthResponse`:
```java
// Add private final JwtService jwtService; to AuthService fields

public AuthResponse loginUser(LoginRequest request) {
    Authentication authentication = authenticationManager.authenticate(
            new UsernamePasswordAuthenticationToken(
                    request.getEmail().toLowerCase().trim(),
                    request.getPassword()
            )
    );

    UserDetails userDetails = (UserDetails) authentication.getPrincipal();
    String jwtToken = jwtService.generateToken(userDetails);
    String role = userDetails.getAuthorities().iterator().next().getAuthority();

    return AuthResponse.builder()
            .token(jwtToken)
            .type("Bearer")
            .email(userDetails.getUsername())
            .role(role)
            .build();
}
```

#### Update `AuthController.java` (`/login` endpoint)
```java
@PostMapping("/login")
public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
    return ResponseEntity.ok(authService.loginUser(request));
}
```

---

## 4. Verification & Definition of Done
1. Restart your Spring Boot application.
2. Call `POST http://localhost:8080/api/auth/login` with valid credentials.
3. Copy the `"token"` string from the JSON response.
4. Call `GET http://localhost:8080/api/health`:
   * **Without token:** Returns `403 Forbidden`.
   * **With Header `Authorization: Bearer <paste_your_token_here>`:** Returns `200 OK` with `"Server is up and running!"`.