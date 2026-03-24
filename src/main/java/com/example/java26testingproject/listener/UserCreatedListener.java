package com.example.java26testingproject.listener;

import com.example.java26testingproject.service.UserCreatedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class UserCreatedListener {

    @EventListener
    public void handleUserCreatedEvent(UserCreatedEvent event) {
        System.out.println("User created event received: " + event.getUser().getName());
    }
}
