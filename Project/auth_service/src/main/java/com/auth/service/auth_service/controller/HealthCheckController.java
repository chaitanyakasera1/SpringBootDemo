package com.auth.service.auth_service.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class HealthCheckController {

    @GetMapping("/health")
    public String healthCheck() {
        return "I am a beginner building a Spring Boot 3 login system from scratch. I am currently on Milestone 1: Project Setup & Hello World. Please guide me step-by-step through setting up my project using Spring Initializr, organizing my package structure (controller, service, repository, entity, dto, config), and creating a basic health-check REST controller to verify everything runs";
    }
}
