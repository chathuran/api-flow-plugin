package com.example.java26testingproject.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/validate")
public class ValidationController {

    @PostMapping("/user")
    public ResponseEntity<String> validateUser(@Valid @RequestBody UserDto userDto) {
        // Controller -> @Valid -> Validator -> Service
        return ResponseEntity.ok("Valid User: " + userDto.getEmail());
    }

    @Data
    public static class UserDto {
        @NotNull
        private String name;
        @Email
        private String email;
    }
}
