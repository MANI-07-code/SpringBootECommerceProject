package com.springBoot.ecommerce;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.*;
import com.springBoot.ecommerce.security.JwtUtils;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AccessTokenTests {
    private final byte[] key = new java.security.SecureRandom().generateSeed(64);
    private final JwtUtils jwt = new JwtUtils(Base64.getEncoder().encodeToString(key),600000,"shop_session",true);

    private String signed(JWSAlgorithm algorithm, Date expires) throws Exception {
        var claims = new JWTClaimsSet.Builder().subject("test").claim("sid","example").expirationTime(expires).build();
        var token = new SignedJWT(new JWSHeader(algorithm),claims);
        token.sign(new MACSigner(key));
        return token.serialize();
    }

    @Test void requireExpirationAndExpectedAlgorithm() throws Exception {
        var future = new Date(System.currentTimeMillis()+60000);
        for (String token : List.of(signed(JWSAlgorithm.HS512,null),signed(JWSAlgorithm.HS512,new Date(1)),
                signed(JWSAlgorithm.HS256,future),"a.b.c.d.e","a".repeat(4097))) {
            assertThrows(IllegalArgumentException.class,()->jwt.claims(token));
        }
    }

    @Test void cookieRetainsSessionAndRejectsAnotherSigner() {
        var cookie = jwt.generateJwtCookie("shopper","family");
        assertTrue(cookie.isSecure() && cookie.isHttpOnly());
        assertEquals("Strict",cookie.getSameSite());
        assertEquals(new JwtUtils.Access("shopper","family"),jwt.claims(cookie.getValue()));
        var other = new JwtUtils(Base64.getEncoder().encodeToString(new java.security.SecureRandom().generateSeed(64)),
                600000,"shop_session",true);
        assertThrows(IllegalArgumentException.class,()->other.claims(cookie.getValue()));
    }
}
