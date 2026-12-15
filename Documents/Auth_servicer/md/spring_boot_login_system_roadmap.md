# Spring Boot Login System: Beginner-to-Pro Roadmap

This document is designed as a step-by-step roadmap to build a complete, secure **Login & Registration System** using **Spring Boot** from scratch. 

Because you want to tackle each milestone in a separate chat session, every milestone below includes:
1. **Goal:** What you will achieve.
2. **Core Concepts:** What you will learn.
3. **Actionable Tasks:** Step-by-step checklist.
4. **Definition of Done:** How to verify it works before moving on.
5. **Copy-Paste Prompt for Your Next Chat:** A pre-written prompt you can paste into a new chat to get exact code and guidance for that specific milestone without losing context.

---

## Tech Stack Overview
* **Language:** Java 17 or 21 (LTS)
* **Framework:** Spring Boot 3.x
* **Security:** Spring Security 6.x
* **Database:** MySQL or PostgreSQL (or H2 in-memory for quick testing)
* **ORM:** Spring Data JPA / Hibernate
* **Build Tool:** Maven
* **API Testing:** Postman or cURL (Optional: Thymeleaf/HTML for UI)

---

## Milestone 1: Project Setup & Hello World
**Goal:** Initialize the Spring Boot project, configure the directory structure, and verify the server runs properly.

### Core Concepts
* Spring Initializr
* Maven `pom.xml` & Dependencies
* Embedded Tomcat Server
* Basic `@RestController`

### Actionable Tasks
- [ ] Go to [start.spring.io](https://start.spring.io/).
- [ ] Configure project: **Maven**, **Java 17/21**, **Spring Boot 3.x**.
- [ ] Add initial dependencies: `Spring Web`, `Spring Boot DevTools`, `Lombok` (optional, reduces boilerplate).
- [ ] Download, extract, and open the project in your IDE (IntelliJ IDEA, Eclipse, or VS Code).
- [ ] Create a standard package structure: `controller`, `service`, `repository`, `model` (or `entity`), `dto`, `config`, `exception`.
- [ ] Create a `HealthCheckController` with a `GET /api/health` endpoint returning `"Server is up and running!"`.
- [ ] Run the application and test the endpoint in your browser or Postman.

### Definition of Done
* Application starts on `http://localhost:8080` with zero errors.
* Visiting `http://localhost:8080/api/health` returns HTTP `200 OK`.

### 📋 Copy-Paste Prompt for Chat 1:
> "I am a beginner building a Spring Boot 3 login system from scratch. I am currently on **Milestone 1: Project Setup & Hello World**. Please guide me step-by-step through setting up my project using Spring Initializr, organizing my package structure (`controller`, `service`, `repository`, `entity`, `dto`, `config`), and creating a basic health-check REST controller to verify everything runs."

---

## Milestone 2: Database Connection & User Entity
**Goal:** Connect Spring Boot to a relational database and design the `User` table.

### Core Concepts
* `application.properties` / `application.yml`
* Spring Data JPA & Hibernate
* `@Entity`, `@Table`, `@Id`, `@GeneratedValue`
* `JpaRepository`

### Actionable Tasks
- [ ] Add `Spring Data JPA` and your database driver (e.g., `MySQL Driver` or `PostgreSQL Driver`) to `pom.xml`.
- [ ] Create a new database schema locally (e.g., `login_system_db`).
- [ ] Configure database URL, username, password, and Hibernate DDL (`spring.jpa.hibernate.ddl-auto=update`) in `application.properties`.
- [ ] Create a `User` entity class with fields: `id`, `username`, `email`, `password`, `role` (e.g., `ROLE_USER`), and `createdAt`.
- [ ] Create a `UserRepository` interface extending `JpaRepository<User, Long>`.
- [ ] Add custom query methods in `UserRepository`: `Optional<User> findByEmail(String email)` and `Boolean existsByEmail(String email)`.
- [ ] Run the app and check your database tool to confirm the `users` table was automatically generated.

### Definition of Done
* Application connects to the database without connection/authentication errors.
* The `users` table appears in your database with all specified columns.

### 📋 Copy-Paste Prompt for Chat 2:
> "I am a beginner building a Spring Boot 3 login system. I have finished Milestone 1 (basic project running). Now I am on **Milestone 2: Database Connection & User Entity**. Help me configure MySQL (or PostgreSQL) in `application.properties`, add Spring Data JPA dependencies, create a `User` entity with ID, username, email, password, and role, and set up `UserRepository`."

---

## Milestone 3: User Registration (Sign-Up) & Password Hashing
**Goal:** Build a secure registration endpoint that validates input, checks for duplicate emails, and encrypts passwords before saving.

### Core Concepts
* Data Transfer Objects (DTOs) vs. Entities
* Password Hashing (`BCryptPasswordEncoder`)
* Service Layer Architecture (`@Service`)
* Input Validation (`@Valid`, `@NotBlank`, `@Email`)

### Actionable Tasks
- [ ] Add `Spring Security` and `Validation` (`spring-boot-starter-validation`) dependencies to `pom.xml`.
- [ ] Create a `SecurityConfig` class and define a `@Bean` for `PasswordEncoder` returning `new BCryptPasswordEncoder()`.
- [ ] Temporarily permit all requests in `SecurityFilterChain` so Spring Security doesn't block your testing yet.
- [ ] Create a `RegisterRequest` DTO (`username`, `email`, `password`) with validation annotations.
- [ ] Create an `AuthService` with a `registerUser(RegisterRequest request)` method:
  - Check if email already exists; if so, throw an exception.
  - Encode the raw password using `passwordEncoder.encode()`.
  - Map DTO to `User` entity and save via `UserRepository`.
- [ ] Create an `AuthController` with `POST /api/auth/register`.
- [ ] Test registering a user via Postman and verify the password is saved as a BCrypt hash in the database.

### Definition of Done
* `POST /api/auth/register` saves a new user to the database.
* Attempting to register with an existing email returns an error.
* Inspecting the database shows an encrypted string (e.g., `$2a$10$...`) instead of plain text in the `password` column.

### 📋 Copy-Paste Prompt for Chat 3:
> "I am a beginner building a Spring Boot 3 login system. I have my database and `User` entity ready (Milestone 2 complete). Now I am on **Milestone 3: User Registration & Password Hashing**. Please guide me through adding Spring Security & Validation, creating a `BCryptPasswordEncoder` bean, building a `RegisterRequest` DTO, and implementing the `POST /api/auth/register` endpoint."

---

## Milestone 4: User Authentication (Login) & Spring Security Configuration
**Goal:** Implement the login endpoint and configure Spring Security to authenticate users against your database.

### Core Concepts
* `UserDetails` and `UserDetailsService`
* `AuthenticationManager` & `UsernamePasswordAuthenticationToken`
* `SecurityFilterChain`
* Session-based vs. Stateless Authentication

### Actionable Tasks
- [ ] Implement a `CustomUserDetailsService` that implements Spring's `UserDetailsService` and overrides `loadUserByUsername(String email)`.
- [ ] Expose `AuthenticationManager` as a `@Bean` in `SecurityConfig`.
- [ ] Create a `LoginRequest` DTO (`email`, `password`).
- [ ] Implement `loginUser(LoginRequest request)` in `AuthService` using `authenticationManager.authenticate(...)`.
- [ ] Create `POST /api/auth/login` in `AuthController`.
- [ ] Update `SecurityFilterChain` in `SecurityConfig`:
  - Permit public access to `/api/auth/**`.
  - Require authentication (`.anyRequest().authenticated()`) for all other endpoints.
- [ ] Test valid and invalid login credentials in Postman.

### Definition of Done
* Valid credentials sent to `POST /api/auth/login` return `200 OK`.
* Invalid credentials return `401 Unauthorized` or `403 Forbidden`.
* Accessing protected endpoints (like `/api/health`) without logging in is blocked by Spring Security.

### 📋 Copy-Paste Prompt for Chat 4:
> "I am a beginner building a Spring Boot 3 login system. User registration with BCrypt is working (Milestone 3 complete). Now I am on **Milestone 4: User Authentication (Login) & Spring Security Configuration**. Help me implement `UserDetailsService`, configure `AuthenticationManager` and `SecurityFilterChain`, and build the `POST /api/auth/login` endpoint."

---

## Milestone 5: Token-Based Authentication with JWT (JSON Web Tokens)
**Goal:** Upgrade the login system to issue a JWT upon login and validate that token on subsequent requests to protected routes.

### Core Concepts
* Stateless REST APIs
* JWT Structure (Header, Payload, Signature)
* `OncePerRequestFilter`
* `SecurityContextHolder`

### Actionable Tasks
- [ ] Add `jjwt` (`jjwt-api`, `jjwt-impl`, `jjwt-jackson`) dependencies to `pom.xml`.
- [ ] Add a `jwt.secret` key and `jwt.expiration` time in `application.properties`.
- [ ] Create a `JwtUtil` / `JwtService` class with methods to:
  - Generate a token for an authenticated user.
  - Extract the username/email from a token.
  - Validate token signature and expiration.
- [ ] Update `POST /api/auth/login` to return a `JwtResponse` DTO containing the generated token.
- [ ] Create a `JwtAuthenticationFilter` extending `OncePerRequestFilter` to intercept incoming requests, check the `Authorization: Bearer <token>` header, and set authentication in `SecurityContextHolder`.
- [ ] Register `JwtAuthenticationFilter` before `UsernamePasswordAuthenticationFilter` in `SecurityConfig` and set session management to `STATELESS`.
- [ ] Test accessing a protected endpoint in Postman by passing the Bearer token.

### Definition of Done
* Logging in returns a valid JWT string.
* Accessing a protected endpoint *without* the token fails (`401`/`403`).
* Accessing the protected endpoint *with* `Authorization: Bearer <your_token>` succeeds (`200 OK`).

### 📋 Copy-Paste Prompt for Chat 5:
> "I am a beginner building a Spring Boot 3 login system. Basic login with Spring Security is working (Milestone 4 complete). Now I am on **Milestone 5: JWT Authentication**. Please walk me through adding JJWT dependencies, creating a `JwtService` to generate/validate tokens, creating a `JwtAuthenticationFilter`, and configuring stateless security."

---

## Milestone 6: Exception Handling & Clean API Responses
**Goal:** Replace ugly default Spring stack traces with clean, standardized JSON error messages for the frontend.

### Core Concepts
* `@RestControllerAdvice` & `@ExceptionHandler`
* Custom Exceptions (`UserAlreadyExistsException`, `InvalidCredentialsException`)
* `MethodArgumentNotValidException` (handling DTO validation errors)
* Standardized `ErrorResponse` DTO

### Actionable Tasks
- [ ] Create a standard `ErrorResponse` DTO (`timestamp`, `status`, `error`, `message`, `path`).
- [ ] Create custom runtime exceptions (e.g., `EmailAlreadyExistsException`).
- [ ] Create a `GlobalExceptionHandler` annotated with `@RestControllerAdvice`.
- [ ] Add handlers for:
  - `EmailAlreadyExistsException` -> returns `409 Conflict` or `400 Bad Request`.
  - `BadCredentialsException` -> returns `401 Unauthorized` with `"Invalid email or password"`.
  - `MethodArgumentNotValidException` -> returns `400 Bad Request` with a map of field validation errors.
  - Generic `Exception` -> returns `500 Internal Server Error`.
- [ ] Test triggering each error in Postman to verify clean JSON outputs.

### Definition of Done
* Sending an empty password or invalid email during registration returns a readable JSON message listing exactly which fields failed validation.
* Wrong login credentials return a clean `401` JSON object instead of an empty body or stack trace.

### 📋 Copy-Paste Prompt for Chat 6:
> "I am a beginner building a Spring Boot 3 login system. My JWT login and registration are working (Milestone 5 complete). Now I am on **Milestone 6: Global Exception Handling & Clean API Responses**. Help me create custom exceptions and a `@RestControllerAdvice` global exception handler so my API returns clean, structured JSON error responses."

---

## Milestone 7: Role-Based Access Control (RBAC) & User Profile Endpoint
**Goal:** Restrict certain endpoints based on user roles (`USER` vs. `ADMIN`) and allow logged-in users to fetch their own profile.

### Core Concepts
* Authorities / Roles in Spring Security (`SimpleGrantedAuthority`)
* `@EnableMethodSecurity` & `@PreAuthorize`
* Retrieving the currently logged-in user (`@AuthenticationPrincipal` or `SecurityContextHolder`)

### Actionable Tasks
- [ ] Ensure roles are properly mapped in `CustomUserDetailsService` (e.g., `ROLE_USER`, `ROLE_ADMIN`).
- [ ] Enable `@EnableMethodSecurity` in `SecurityConfig`.
- [ ] Create a `UserController` with:
  - `GET /api/users/me`: Returns the currently logged-in user's details (excluding password!) using `SecurityContextHolder`.
  - `GET /api/admin/dashboard`: Annotated with `@PreAuthorize("hasRole('ADMIN')")` so only admins can access it.
- [ ] Test both endpoints using a normal `ROLE_USER` token vs. a `ROLE_ADMIN` token.

### Definition of Done
* `GET /api/users/me` returns the profile of whoever owns the JWT sent in the header.
* A `ROLE_USER` attempting to hit `/api/admin/dashboard` receives `403 Forbidden`.
* A `ROLE_ADMIN` hitting `/api/admin/dashboard` receives `200 OK`.

### 📋 Copy-Paste Prompt for Chat 7:
> "I am a beginner building a Spring Boot 3 login system. I have finished Milestone 6 (Exception Handling). Now I am on **Milestone 7: Role-Based Access Control & User Profile**. Help me create a `GET /api/users/me` endpoint to fetch the currently authenticated user's profile, and set up `@PreAuthorize` role restrictions for admin-only endpoints."

---

## Milestone 8 (Bonus/Optional): Frontend Integration & CORS
**Goal:** Connect a simple HTML/JS frontend (or React/Angular app) to your Spring Boot backend without Cross-Origin Resource Sharing (CORS) errors.

### Core Concepts
* CORS (`CorsConfigurationSource`)
* Storing JWT in `localStorage` or `HttpOnly` Cookies
* `fetch()` API in JavaScript

### Actionable Tasks
- [ ] Configure a `CorsConfigurationSource` bean in `SecurityConfig` allowing requests from your frontend origin (e.g., `http://localhost:5500` or `http://localhost:3000`).
- [ ] Create a simple `login.html` and `register.html` (either inside `src/main/resources/static` or as a separate frontend folder).
- [ ] Write JavaScript `fetch` calls to hit `/api/auth/register` and `/api/auth/login`.
- [ ] Store the received JWT and use it to fetch and display `/api/users/me` on a `dashboard.html` page.

### Definition of Done
* You can register a user, log in via a web browser form, and view your profile page without any CORS errors in the browser console.

### 📋 Copy-Paste Prompt for Chat 8:
> "I am a beginner building a Spring Boot 3 login system. My backend API is complete (Milestone 7 done). Now I am on **Milestone 8: Frontend Integration & CORS**. Help me configure CORS in Spring Security and build simple HTML/JavaScript pages (`register.html`, `login.html`, `dashboard.html`) that interact with my JWT endpoints."