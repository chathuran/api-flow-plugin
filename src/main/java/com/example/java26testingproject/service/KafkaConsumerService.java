package com.example.java26testingproject.service;

import com.example.java26testingproject.repository.UserRepository;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Service
public class KafkaConsumerService {

    private final UserRepository userRepository;

    public KafkaConsumerService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @KafkaListener(topics = "user-topic", groupId = "group_id")
    public void listen(String message) {
        // Service -> Queue -> Consumer -> Service -> DB (simulated)
        System.out.println("Received Message in group_id: " + message);
    }
}
