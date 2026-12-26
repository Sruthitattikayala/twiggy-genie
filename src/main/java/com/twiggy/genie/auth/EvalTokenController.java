package com.twiggy.genie.auth;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/eval")
public class EvalTokenController {

    private final AuthService authService;

    public EvalTokenController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/token")
    public EvalTokenResponse issueEvalToken(@Valid @RequestBody EvalTokenRequest request) {
        return authService.createEvalToken(request);
    }
}
