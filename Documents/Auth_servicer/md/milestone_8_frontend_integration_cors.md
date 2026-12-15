# Milestone 8: Frontend Integration & CORS

## 1. Overview & Goal
So far, you have tested your API using Postman. In **Milestone 8**, you will configure **CORS (Cross-Origin Resource Sharing)** in Spring Security and build a clean, working HTML/CSS/JavaScript frontend (`index.html`) that registers users, logs them in, stores the JWT, and fetches their profile from `GET /api/users/me`.

---

## 2. Core Concepts: The Why, When, and How

### A. What is CORS and Why Does It Happen?
* **The Browser Same-Origin Policy:** For security, web browsers block JavaScript running on one origin (e.g., `http://localhost:5500` or `http://localhost:3000`) from reading responses sent by a different origin (`http://localhost:8080`) unless the server explicitly permits it.
* **Note:** Mobile apps (Android/iOS) and Postman do *not* enforce CORS—only web browsers do.
* **Preflight `OPTIONS` Requests:** Before a browser sends a `POST` request with `Content-Type: application/json` or an `Authorization` header, it automatically sends an HTTP `OPTIONS` request to ask Spring Boot which origins, methods, and headers are allowed. If Spring Security doesn't enable `.cors()`, the browser blocks the request before it even reaches your controller.

### B. Serving Static Files vs. Separate Frontend
* **Option 1 (Zero-CORS Setup):** Place `index.html` inside `src/main/resources/static/`. Spring Boot serves it directly at `http://localhost:8080/index.html` (same origin!).
* **Option 2 (Real-World Decoupled Setup):** Run your frontend on a separate port (e.g., VS Code Live Server on `http://localhost:5500` or React/Vite on `http://localhost:5173`) and configure `CorsConfigurationSource` in Spring Security. Below, we set up **both** so your backend is ready for any frontend!

---

## 3. Step-by-Step Implementation

### Step 1: Configure CORS in `SecurityConfig`
Update `SecurityConfig.java` to add a `CorsConfigurationSource` bean and enable `.cors(Customizer.withDefaults())`:

#### File: `src/main/java/com/auth/service/auth_service/config/SecurityConfig.java`
```java
package com.auth.service.auth_service.config;

import com.auth.service.auth_service.security.JwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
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
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        // Allow local frontend dev servers (Live Server, React/Vite, Angular)
        config.setAllowedOrigins(List.of(
                "http://localhost:3000",
                "http://localhost:5173",
                "http://localhost:5500",
                "http://127.0.0.1:5500"
        ));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .cors(Customizer.withDefaults())
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(session -> session
                .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )
            .authorizeHttpRequests(auth -> auth
                // Permit auth endpoints and static frontend files
                .requestMatchers("/api/auth/**", "/", "/index.html", "/css/**", "/js/**").permitAll()
                .anyRequest().authenticated()
            )
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
```

---

### Step 2: Create a Complete Test UI (`index.html`)
Create `src/main/resources/static/index.html`. This single-page test client lets you test Register, Login, Profile Fetching, Admin Access, and Logout directly in your browser.

#### File: `src/main/resources/static/index.html`
```html
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0" />
    <title>Spring Boot Auth System</title>
    <style>
        body { font-family: system-ui, -apple-system, sans-serif; max-width: 460px; margin: 40px auto; padding: 0 16px; background: #f8fafc; color: #0f172a; }
        .card { background: white; padding: 24px; border-radius: 10px; box-shadow: 0 2px 10px rgba(0,0,0,0.06); margin-bottom: 20px; }
        h2 { margin-top: 0; font-size: 1.25rem; }
        input { width: 100%; padding: 10px; margin: 8px 0 14px; border: 1px solid #cbd5e1; border-radius: 6px; box-sizing: border-box; }
        button { width: 100%; padding: 10px; background: #2563eb; color: white; border: none; border-radius: 6px; font-weight: 600; cursor: pointer; margin-bottom: 8px; }
        button:hover { background: #1d4ed8; }
        button.secondary { background: #475569; }
        button.danger { background: #dc2626; }
        pre { background: #1e293b; color: #e2e8f0; padding: 12px; border-radius: 6px; overflow-x: auto; font-size: 0.85rem; }
        .hidden { display: none; }
    </style>
</head>
<body>

    <div id="auth-section">
        <div class="card">
            <h2>Create Account</h2>
            <input type="text" id="reg-username" placeholder="Username" />
            <input type="email" id="reg-email" placeholder="Email" />
            <input type="password" id="reg-password" placeholder="Password (min 8 chars)" />
            <button onclick="register()">Register</button>
        </div>

        <div class="card">
            <h2>Sign In</h2>
            <input type="email" id="login-email" placeholder="Email" />
            <input type="password" id="login-password" placeholder="Password" />
            <button onclick="login()">Login</button>
        </div>
    </div>

    <div id="dashboard-section" class="card hidden">
        <h2>Authenticated Dashboard</h2>
        <button onclick="fetchProfile()">Get My Profile (/api/users/me)</button>
        <button class="secondary" onclick="testAdmin()">Test Admin Route (/api/admin/dashboard)</button>
        <button class="danger" onclick="logout()">Logout</button>
    </div>

    <div class="card">
        <h2>API Response</h2>
        <pre id="output">Waiting for action...</pre>
    </div>

    <script>
        const API_BASE = "http://localhost:8080/api";

        function updateUI() {
            const token = localStorage.getItem("jwt_token");
            document.getElementById("auth-section").classList.toggle("hidden", !!token);
            document.getElementById("dashboard-section").classList.toggle("hidden", !token);
        }

        function showOutput(data) {
            document.getElementById("output").textContent = JSON.stringify(data, null, 2);
        }

        async function register() {
            const res = await fetch(`${API_BASE}/auth/register`, {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({
                    username: document.getElementById("reg-username").value,
                    email: document.getElementById("reg-email").value,
                    password: document.getElementById("reg-password").value
                })
            });
            showOutput(await res.json());
        }

        async function login() {
            const res = await fetch(`${API_BASE}/auth/login`, {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({
                    email: document.getElementById("login-email").value,
                    password: document.getElementById("login-password").value
                })
            });
            const data = await res.json();
            if (res.ok && data.token) {
                localStorage.setItem("jwt_token", data.token);
                updateUI();
            }
            showOutput(data);
        }

        async function fetchProfile() {
            const res = await fetch(`${API_BASE}/users/me`, {
                headers: { "Authorization": `Bearer ${localStorage.getItem("jwt_token")}` }
            });
            showOutput(await res.json());
        }

        async function testAdmin() {
            const res = await fetch(`${API_BASE}/admin/dashboard`, {
                headers: { "Authorization": `Bearer ${localStorage.getItem("jwt_token")}` }
            });
            showOutput(await res.json());
        }

        function logout() {
            localStorage.removeItem("jwt_token");
            updateUI();
            showOutput({ message: "Logged out locally (JWT cleared)" });
        }

        updateUI();
    </script>
</body>
</html>
```

---

## 4. Verification & Final Project Checklist
1. Restart your Spring Boot application.
2. Open `http://localhost:8080/index.html` in your browser (or serve `index.html` via VS Code Live Server on port `5500` to test cross-origin requests).
3. Register a new account, log in, click **Get My Profile**, and verify your user data displays with zero CORS errors in the browser Developer Tools console.

### Congratulations! You have built a complete Spring Boot Authentication System:
* **Milestone 1:** Project scaffolding & health check.
* **Milestone 2:** PostgreSQL/MySQL persistence with Spring Data JPA.
* **Milestone 3:** Input validation & BCrypt password hashing.
* **Milestone 4:** `UserDetailsService` & Spring Security authentication pipeline.
* **Milestone 5:** Stateless JWT generation & `OncePerRequestFilter` validation.
* **Milestone 6:** Global `@RestControllerAdvice` JSON error handling.
* **Milestone 7:** Role-Based Access Control (`ROLE_USER` vs `ROLE_ADMIN`).
* **Milestone 8:** CORS configuration & browser frontend integration.