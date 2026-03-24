package com.example.java26testingproject.service;

import com.example.java26testingproject.model.User;
import com.example.java26testingproject.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CoreApplicationFlows {

    private final UserRepository userRepository;

    public CoreApplicationFlows(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    // Controller -> Service -> Multiple Services -> Repository (simulated)
    @Transactional
    public User processUser(User user) {
        // Assume calling another service here
        // anotherService.process(user);
        return userRepository.save(user);
    }

    // Controller -> Service -> Multiple Repositories (simulated)
    @Transactional
    public void multiRepoOperation() {
        // userRepository.save(...);
        // anotherRepository.save(...);
    }
}
