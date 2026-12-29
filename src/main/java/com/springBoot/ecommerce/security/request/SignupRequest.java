package com.springBoot.ecommerce.security.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.Set;

@Getter
@Setter
public class SignupRequest {
    @NotBlank
    @Size(max=20)
    private String username;
    @NotBlank @Size(max=30) @Email
    private String email;
    @NotBlank
    @Size(min = 6 , max = 40)
    private String password;

    @jakarta.validation.constraints.AssertTrue(message = "Password exceeds 72 UTF-8 bytes")
    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isPasswordWithinLimit() {
        return password == null || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 72;
    }
    private Set<String> roles;
}
