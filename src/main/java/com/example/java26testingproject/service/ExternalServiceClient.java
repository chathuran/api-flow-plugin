package com.example.java26testingproject.service;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "external-service", url = "https://jsonplaceholder.typicode.com")
public interface ExternalServiceClient {

    @GetMapping("/posts/{id}")
    String getPostById(@PathVariable("id") Long id);
}
