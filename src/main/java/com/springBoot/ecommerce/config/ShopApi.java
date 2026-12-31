package com.springBoot.ecommerce.config;

import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.*;
import java.util.*;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.*;

@Configuration
public class ShopApi {
    private static final Set<String> PUBLIC_AUTH=Set.of("signin","signup","csrf","refresh","signout",
            "forgot-password","request-verification","verify-email","reset-password");

    @Bean
    OpenApiCustomizer shopDocumentation() {
        return api->{
            api.setInfo(new Info().title("Shop API").version("4").description("""
                    Sign in with POST /api/auth/signin. The browser retains shop_session under /api.
                    Before each write fetch GET /api/auth/csrf, preserve cookies and send the returned token using its header.
                    The payment webhook instead requires the provider signature. Use the refresh cookie to renew a session.
                    Catalog pages start at pageNumber=0. Cursor lists accept the last identifier as after.
                    Example checkout body: {"addressId":1,"couponCode":"SAVE10"}. Set Idempotency-Key to a fresh value.
                    A COD order returns orderStatus CONFIRMED and payment.status DUE. A validation error can be {"rating":"must be less than or equal to 5"}.
                    """));
            api.getComponents().addSecuritySchemes("session",new SecurityScheme().type(SecurityScheme.Type.APIKEY)
                    .in(SecurityScheme.In.COOKIE).name("shop_session"));
            api.getPaths().forEach((path,item)->item.readOperationsMap().forEach((method,op)->{
                boolean get=method.name().equals("GET");
                String rule=access(path,get);
                op.setDescription(rule+(!get && !path.endsWith("/webhook")?" Requires CSRF cookie and header.":""));
                if (!rule.startsWith("Public") && !rule.startsWith("Provider")) {
                    op.addSecurityItem(new SecurityRequirement().addList("session"));
                    op.getResponses().putIfAbsent("401",new ApiResponse().description("Sign in or refresh the session"));
                }
                op.getResponses().putIfAbsent("403",new ApiResponse().description("Access denied or invalid CSRF proof"));
                op.getResponses().putIfAbsent("400",new ApiResponse().description("Field validation or business rule failure"));
                if (!get) op.getResponses().putIfAbsent("409",new ApiResponse().description("Duplicate or referenced record"));
            }));
        };
    }

    private String access(String path,boolean get) {
        if (path.endsWith("/webhook")) return "Provider signature required.";
        if ((get && path.startsWith("/api/public/")) || path.startsWith("/api/auth/") &&
                PUBLIC_AUTH.contains(path.substring(10))) return "Public entry point. Session renewal requires a valid refresh cookie.";
        if (path.contains("/status/")) return "Administrator or the verified seller for every order item.";
        if (path.endsWith("/invoice")) return "Order owner or administrator.";
        if (path.startsWith("/api/admin/products/") || path.endsWith("/product") && path.startsWith("/api/admin/")
                || path.endsWith("/image")) return "Administrator or product seller.";
        if (path.startsWith("/api/admin/") || path.startsWith("/api/public/") ||
                get && Set.of("/api/carts","/api/addresses").contains(path)) return "Administrator only.";
        return "Signed-in customer. Personal resources are restricted to their owner.";
    }
}
