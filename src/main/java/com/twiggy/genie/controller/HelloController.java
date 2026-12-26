package com.twiggy.genie.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HelloController {

    @GetMapping("/api/hello")
    public String sayHello() {
        return "Welcome to Twiggy Genie! Your food ordering assistant is ready.";
    }
}
