package com.example.java26testingproject.controller;

import com.example.java26testingproject.model.User;
import com.example.java26testingproject.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    // Controller -> Service -> Repository -> DB
    @GetMapping
    public List<User> getAllUsers() {
        return userService.getAllUsers();
    }

    // Controller -> Service -> Multiple Services -> Repository
    @PostMapping
    public User createUser(@RequestBody User user) {
        return userService.createUser(user);
    }

    // Controller -> Service -> Cache Hit/Miss
    @GetMapping("/{id}")
    public ResponseEntity<User> getUserById(@PathVariable Long id) {
        Optional<User> user = userService.getUserById(id);
        return user.map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    // Controller -> Service -> Cache Evict
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteUser(@PathVariable Long id) {
        userService.deleteUser(id);
        return ResponseEntity.noContent().build();
    }

    // Controller -> Service -> Async Method -> Background Task
    @PostMapping("/heavy")
    public CompletableFuture<String> performHeavyTask() {
        return userService.performHeavyTask();
    }

    // Controller -> Service -> Utility/Helper Classes (simulated)
    @GetMapping("/count")
    public long getUserCount() {
        return userService.getAllUsers().size();
    }
}
