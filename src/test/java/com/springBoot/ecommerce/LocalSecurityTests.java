package com.springBoot.ecommerce;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.*;
import com.springBoot.ecommerce.security.JwtUtils;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;

class LocalSecurityTests {
    private static String key(int length) {
        byte[] bytes = new byte[length];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    private static JwtUtils jwt(String secret) {
        return new JwtUtils(secret,3600000,"shop_session",true);
    }

    @Test void startupRejectsBadKeysWithoutEchoingInput() {
        for (String value : new String[]{"", key(31), key(32)+"!"}) {
            try (var context = new AnnotationConfigApplicationContext()) {
                context.setEnvironment(new MockEnvironment().withProperty("spring.app.jwtSecret", value)
                        .withProperty("spring.app.jwtExpirationMs","3600000")
                        .withProperty("spring.ecom.app.jwtCookieName","shop_session")
                        .withProperty("shop.secure","true"));
                context.register(JwtUtils.class);
                var failure = assertThrows(org.springframework.beans.BeansException.class, context::refresh);
                assertTrue(failure.getMostSpecificCause() instanceof IllegalArgumentException);
                if (!value.isEmpty()) assertFalse(failure.toString().contains(value));
            }
        }
    }

    @Test void startupRequiresDatabaseFields() {
        for (String missing : new String[]{"url","username","password"}) {
            var env = new MockEnvironment();
            for (String field : new String[]{"url","username","password"}) {
                if (!field.equals(missing)) env.setProperty("spring.datasource."+field,key(16));
            }
            var check = ECommerceApplication.requireDatabaseSettings(env);
            assertThrows(IllegalStateException.class, () -> check.postProcessBeanFactory(null));
        }
    }

    @Test void previousKeyFailsAndNewKeyWorks() throws Exception {
        for (int length : new int[]{32,48,64}) {
            var current = jwt(key(length));
            var previous = jwt(key(length)).generateTokenFromUsername("buyer","session");
            assertThrows(IllegalArgumentException.class, () -> current.claims(previous));
            String token = current.generateTokenFromUsername("buyer","session");
            assertEquals("HS"+length*8,SignedJWT.parse(token).getHeader().getAlgorithm().getName());
            assertEquals("buyer",current.claims(token).username());
        }
    }

    @Test void rejectExpiredMissingExpiryAndWrongAlgorithm() throws Exception {
        String secret = key(64);
        var current = jwt(secret);
        for (Date expiry : new Date[]{new Date(0), null, new Date(System.currentTimeMillis()+60000)}) {
            var alg = expiry != null && expiry.after(new Date()) ? JWSAlgorithm.HS256 : JWSAlgorithm.HS512;
            var token = new SignedJWT(new JWSHeader(alg), new JWTClaimsSet.Builder()
                    .subject("buyer").claim("sid","session").expirationTime(expiry).build());
            token.sign(new MACSigner(Base64.getDecoder().decode(secret)));
            assertThrows(IllegalArgumentException.class, () -> current.claims(token.serialize()));
        }
    }
}
