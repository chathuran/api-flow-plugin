package com.example.java26testingproject.service;

import com.example.java26testingproject.model.User;
import com.example.java26testingproject.repository.UserRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    public UserService(UserRepository userRepository, ApplicationEventPublisher eventPublisher) {
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
    }

    // Flow: Controller -> Service -> Repository -> DB
    @Transactional(readOnly = true)
    public List<User> getAllUsers() {
        return userRepository.findAll();
    }

    // Flow: Controller -> Service -> Multiple Services (Helper) -> Repository
    @Transactional
    public User createUser(User user) {
        // Validate or modify user here using a utility if needed
        User savedUser = userRepository.save(user);
        
        // Event-Driven Flow: Service -> publishEvent()
        eventPublisher.publishEvent(new UserCreatedEvent(this, savedUser));
        
        return savedUser;
    }

    // Flow: Service -> Cache Hit/Miss
    @Cacheable(value = "users", key = "#id")
    public Optional<User> getUserById(Long id) {
        // Simulating slow DB call
        try { Thread.sleep(100); } catch (InterruptedException e) {}
        return userRepository.findById(id);
    }

    // Flow: Service -> Cache Evict
    @CacheEvict(value = "users", key = "#id")
    @Transactional
    public void deleteUser(Long id) {
        userRepository.deleteById(id);
    }
    
    // Flow: Nested Transactions
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void updateLastLogin(Long userId) {
        // Update user last login (simulated)
    }

    // Flow: Async & Parallel
    @Async
    public CompletableFuture<String> performHeavyTask() {
        try { Thread.sleep(1000); } catch (InterruptedException e) {}
        return CompletableFuture.completedFuture("Heavy Task Completed");
    }
}
