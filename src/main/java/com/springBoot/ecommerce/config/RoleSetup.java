package com.springBoot.ecommerce.config;

import com.springBoot.ecommerce.Repository.RoleRepository;
import com.springBoot.ecommerce.enumPack.AppRole;
import com.springBoot.ecommerce.model.Role;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.*;

@Configuration
public class RoleSetup {
    @Bean
    ApplicationRunner initializeRoles(RoleRepository roles) {
        return args -> {
            for (AppRole name : AppRole.values()) {
                if (roles.findByRoleName(name).isEmpty()) roles.save(new Role(name));
            }
        };
    }
}
