package com.springBoot.ecommerce.controller;

import com.springBoot.ecommerce.security.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/auth")
public class AccountController {
    private final AccountActions actions;
    private final Sessions sessions;
    public record EmailInput(@Email @NotBlank @Size(max=30) String email) {}
    public record Code(@NotBlank @Size(min=43,max=43) String token) {}
    public record Reset(@NotBlank @Size(min=43,max=43) String token,@NotBlank @Size(min=12,max=40) String password) {}

    private void limit(HttpServletRequest request) {
        if (!sessions.allow(request.getRemoteAddr(),"account")) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
    }

    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void forgot(@Valid @RequestBody EmailInput input,HttpServletRequest request) {
        limit(request);
        actions.request(input.email(),"RESET");
    }
    @PostMapping("/request-verification")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void verify(@Valid @RequestBody EmailInput input,HttpServletRequest request) {
        limit(request);
        actions.request(input.email(),"VERIFY");
    }
    @PostMapping("/verify-email")
    public void confirm(@Valid @RequestBody Code code,HttpServletRequest request) {
        limit(request);
        actions.confirm(code.token(),null);
    }
    @PostMapping("/reset-password")
    public void reset(@Valid @RequestBody Reset reset,HttpServletRequest request) {
        limit(request);
        actions.confirm(reset.token(),reset.password());
    }
}
