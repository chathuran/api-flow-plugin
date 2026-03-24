package com.example.java26testingproject.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController("/test")
public class TestController {

    @PostMapping()
    public String testEndpoint() {
        return "Test Endpoint";
    }
}
