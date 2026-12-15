# Milestone 2: Database Connection & User Entity

## 1. Overview & Goal
In Milestone 1, your application ran in memory without storing any data. When the server stopped, nothing was persisted. In **Milestone 2**, you will connect your Spring Boot application to a relational database (**PostgreSQL** or **MySQL**) and define your `User` table in Java code so that Spring automatically creates and manages the database schema for you.

---

## 2. Core Concepts: The Why, When, and How

### A. ORM & Spring Data JPA
* **What it is:** **JPA** (Jakarta Persistence API) is a specification for Object-Relational Mapping (ORM). **Hibernate** is the default implementation that translates Java classes into SQL tables and Java objects into table rows.
* **Why we use it:** Instead of writing repetitive boilerplate JDBC code (`Connection`, `PreparedStatement`, `ResultSet`) and manual SQL queries for every basic operation, Spring Data JPA generates SQL queries automatically at runtime from Java interfaces.
* **When to use it:** Whenever your application needs structured, relational data persistence with ACID guarantees (such as user accounts, roles, orders, and transactions).

### B. `application.yml` vs. Environment Variables
* **Why we use it:** Separating database credentials and environment settings from your compiled `.jar` file allows you to run the exact same code on your laptop, a staging server, and production without editing Java files.
* **How `ddl-auto` works:**
  * `update`: Compares your `@Entity` classes against the database and automatically creates missing tables/columns. **Great for local development.**
  * `validate`: Checks that the tables match your entities without modifying anything. **Recommended for production** (alongside migration tools like Flyway or Liquibase).
  * `create-drop`: Creates tables on startup and deletes everything on shutdown (used only for automated testing).

### C. Entities vs. Repositories
* **`@Entity` (`model/User.java`):** Represents a single row in a database table. Every field maps to a column.
* **`JpaRepository` (`repository/UserRepository.java`):** An interface that gives you ready-made CRUD methods (`save()`, `findById()`, `delete()`, `findAll()`) plus **Derived Query Methods** (e.g., naming a method `findByEmail` tells Spring to generate `SELECT * FROM users WHERE email = ?`).

---

## 3. Step-by-Step Implementation

### Step 1: Add Database & JPA Dependencies to `pom.xml`
Open your `pom.xml` and ensure you have `spring-boot-starter-data-jpa` and your database driver inside `<dependencies>`:

```xml
<!-- Spring Data JPA (Hibernate) -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-jpa</artifactId>
</dependency>

<!-- PostgreSQL Driver (Use this if using PostgreSQL) -->
<dependency>
    <groupId>org.postgresql</groupId>
    <artifactId>postgresql</artifactId>
    <scope>runtime</scope>
</dependency>

<!-- OR MySQL Driver (Uncomment if using MySQL instead of PostgreSQL) -->
<!--
<dependency>
    <groupId>com.mysql</groupId>
    <artifactId>mysql-connector-j</artifactId>
    <scope>runtime</scope>
</dependency>
-->
```
*(After editing `pom.xml`, click the **Load Maven Changes** icon—the small 'M' with a refresh symbol—in the top-right corner of IntelliJ.)*

---

### Step 2: Create the Local Database
Before starting Spring Boot, create an empty database in your local DB tool (pgAdmin, DBeaver, or terminal):
* **PostgreSQL:** `CREATE DATABASE auth_service_db;`
* **MySQL:** `CREATE DATABASE auth_service_db;`

---

### Step 3: Configure `src/main/resources/application.yml`
Rename `application.properties` to `application.yml` (if not already YAML) and add your database connection details:

#### Option A: PostgreSQL Configuration
```yaml
server:
  port: 8080

spring:
  application:
    name: auth_service
  datasource:
    url: jdbc:postgresql://localhost:5432/auth_service_db
    username: postgres
    password: your_local_password
    driver-class-name: org.postgresql.Driver
  jpa:
    hibernate:
      ddl-auto: update
    show-sql: true
    properties:
      hibernate:
        format_sql: true
        dialect: org.hibernate.dialect.PostgreSQLDialect
```

#### Option B: MySQL Configuration
```yaml
server:
  port: 8080

spring:
  application:
    name: auth_service
  datasource:
    url: jdbc:mysql://localhost:3306/auth_service_db?useSSL=false&serverTimezone=UTC
    username: root
    password: your_local_password
    driver-class-name: com.mysql.cj.jdbc.Driver
  jpa:
    hibernate:
      ddl-auto: update
    show-sql: true
    properties:
      hibernate:
        format_sql: true
```

---

### Step 4: Create the `Role` Enum & `User` Entity
Inside `com.auth.service.auth_service.model`, create an enum for roles and your `User` entity.

**Why `@Table(name = "users")`?** In SQL (especially PostgreSQL), `user` is a reserved keyword. Naming the table `users` prevents syntax errors during SQL generation.

#### File: `src/main/java/com/auth/service/auth_service/model/Role.java`
```java
package com.auth.service.auth_service.model;

public enum Role {
    ROLE_USER,
    ROLE_ADMIN
}
```

#### File: `src/main/java/com/auth/service/auth_service/model/User.java`
```java
package com.auth.service.auth_service.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "users", uniqueConstraints = {
        @UniqueConstraint(columnNames = "email"),
        @UniqueConstraint(columnNames = "username")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String username;

    @Column(nullable = false, length = 100)
    private String email;

    @Column(nullable = false)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
```
* **Why `@Enumerated(EnumType.STRING)`?** By default, JPA stores enums as integers (`0`, `1`). If you later reorder the enum, existing users' roles silently break. Storing as `STRING` saves `"ROLE_USER"` cleanly in the database.

---

### Step 5: Create `UserRepository`
Inside `com.auth.service.auth_service.repository`, create `UserRepository.java`:

#### File: `src/main/java/com/auth/service/auth_service/repository/UserRepository.java`
```java
package com.auth.service.auth_service.repository;

import com.auth.service.auth_service.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    // Used during login to fetch user details by email
    Optional<User> findByEmail(String email);

    // Used during registration to prevent duplicate accounts
    boolean existsByEmail(String email);

    boolean existsByUsername(String username);
}
```
* **Why `Optional<User>`?** A user searching for a non-existent email might return nothing. Returning `Optional` forces you to handle the "not found" case explicitly instead of crashing with a `NullPointerException`.

---

## 4. Verification & Definition of Done
1. Run `AuthServiceApplication` in IntelliJ.
2. Check the console output—because `show-sql: true` is enabled, you should see Hibernate print `create table users (...)`.
3. Open your database client (pgAdmin, DBeaver, or CLI) and inspect `auth_service_db`.
4. **Done when:** The `users` table exists with columns `id`, `username`, `email`, `password`, `role`, `created_at`, and `updated_at`, and unique constraints on `email` and `username`.

---

## 5. Common Pitfalls & Troubleshooting
* **`Connection refused`:** Your PostgreSQL/MySQL background service is not running, or the port (`5432` vs `3306`) is wrong.
* **`Database "auth_service_db" does not exist`:** Hibernate can create *tables*, but it cannot create the *database* itself. Create the database manually first.
* **Lombok annotations not generating getters/setters:** In IntelliJ, go to **Settings > Build, Execution, Deployment > Compiler > Annotation Processors** and check **Enable annotation processing**.