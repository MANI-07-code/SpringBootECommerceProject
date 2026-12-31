package com.springBoot.ecommerce.controller;

import com.springBoot.ecommerce.Repository.RoleRepository;
import com.springBoot.ecommerce.Repository.UserRepository;
import com.springBoot.ecommerce.enumPack.AppRole;
import com.springBoot.ecommerce.model.Role;
import com.springBoot.ecommerce.model.User;
import com.springBoot.ecommerce.security.JwtUtils;
import com.springBoot.ecommerce.security.request.LoginRequest;
import com.springBoot.ecommerce.security.request.SignupRequest;
import com.springBoot.ecommerce.security.response.MessageResponse;
import com.springBoot.ecommerce.security.response.UserInfoResponse;
import com.springBoot.ecommerce.security.service.UserDetailsImpl;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/auth")
@lombok.RequiredArgsConstructor
public class AuthController {
    private final com.springBoot.ecommerce.security.Sessions sessions;
    private final AuthenticationManager authenticationManager;
    private final PasswordEncoder encoder;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;

    private void limit(jakarta.servlet.http.HttpServletRequest request,String action) {
        if (!sessions.allow(request.getRemoteAddr(),action))
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
    }

    @GetMapping("/csrf")
    public Map<String,String> csrf(org.springframework.security.web.csrf.CsrfToken token) {
        return Map.of("token",token.getToken(),"header",token.getHeaderName());
    }

    @PostMapping("/signin")
    public ResponseEntity<?> authenticateUser(@Valid @RequestBody LoginRequest loginRequest, jakarta.servlet.http.HttpServletRequest request) {
        limit(request,"signin");
        Authentication authentication;
        try {
            authentication = authenticationManager
                    .authenticate(new UsernamePasswordAuthenticationToken(loginRequest.getUsername(), loginRequest.getPassword()));
        } catch (AuthenticationException exception) {
            Map<String, Object> map = new HashMap<>();
            map.put("message", "Bad credentials");
            map.put("status", false);
            return new ResponseEntity<Object>(map, HttpStatus.UNAUTHORIZED);
        }

        SecurityContextHolder.getContext().setAuthentication(authentication);

        UserDetailsImpl userDetails = (UserDetailsImpl) authentication.getPrincipal();

        var cookies = sessions.loginAuthenticated(userDetails.getUsername(),userDetails.getPassword());

        List<String> roles = userDetails.getAuthorities().stream()
                .map(item -> item.getAuthority())
                .collect(Collectors.toList());

        UserInfoResponse response = new UserInfoResponse(userDetails.getId(), userDetails.getUsername(), roles);

        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE,
                        cookies.access().toString(),cookies.refresh().toString())
                .body(response);
    }

    @PostMapping("/signup")
    public ResponseEntity<?> registerUser(@Valid @RequestBody SignupRequest signupRequest, jakarta.servlet.http.HttpServletRequest request) {
        limit(request,"signup");
        if (userRepository.existsByUserName(signupRequest.getUsername())) {
            return ResponseEntity
                    .badRequest()
                    .body(new MessageResponse("Error : the username already exists"));
        }
        if (userRepository.existsByEmail(signupRequest.getEmail())) {
            return ResponseEntity
                    .badRequest()
                    .body(new MessageResponse("Error : the email already exists"));
        }
        User user = new User(
                encoder.encode(signupRequest.getPassword()),
                signupRequest.getEmail(),
                signupRequest.getUsername()
        );
        Set<Role> roles = new HashSet<>();
        roles.add(roleRepository.findByRoleName(AppRole.ROLE_USER).orElseThrow());
        user.setRoles(roles);
        userRepository.save(user);

        return ResponseEntity.ok(new MessageResponse("User registered Successfully"));

    }

    @GetMapping("/username")
    public String getcurrentUser(Authentication authentication) {

        if (authentication != null)
            return authentication.getName();
        else
            return "";

    }
    @GetMapping("/user")
    public ResponseEntity<UserInfoResponse> getUserDetails(Authentication authentication){
        UserDetailsImpl userDetails = (UserDetailsImpl) authentication.getPrincipal();

        List<String> roles = userDetails.getAuthorities().stream()
                .map(item -> item.getAuthority())
                .collect(Collectors.toList());
        UserInfoResponse response = new UserInfoResponse(userDetails.getId(),userDetails.getUsername(),roles);
        return ResponseEntity.ok(response);

        }

    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(@CookieValue(name="shop_refresh",required=false) String raw,
                                     jakarta.servlet.http.HttpServletRequest request) {
        limit(request,"refresh");
        var pair = sessions.rotate(raw);
        if (pair.isEmpty()) return ResponseEntity.status(401).build();
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE,pair.get().access().toString(),
                pair.get().refresh().toString()).build();
    }

    @PostMapping("/signout")
    public ResponseEntity<?> signoutUser(@CookieValue(name="shop_refresh",required=false) String raw,
                                          jakarta.servlet.http.HttpServletRequest request) {
        var pair = sessions.logout(raw,(String)request.getAttribute("sessionId"));
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE,pair.access().toString(),pair.refresh().toString())
                .body(new MessageResponse("Signed out"));
    }
}
