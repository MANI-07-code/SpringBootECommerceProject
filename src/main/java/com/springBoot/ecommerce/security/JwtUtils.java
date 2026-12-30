package com.springBoot.ecommerce.security;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import jakarta.servlet.http.HttpServletRequest;
import java.text.ParseException;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

@Component
public class JwtUtils {
    private final byte[] key;
    private final JWSAlgorithm algorithm;
    private final int lifetime;
    private final String cookieName;
    private final boolean secure;

    public JwtUtils(@Value("${spring.app.jwtSecret}") String secret,
                    @Value("${spring.app.jwtExpirationMs}") int lifetime,
                    @Value("${spring.ecom.app.jwtCookieName}") String cookieName,
                    @Value("${shop.secure}") boolean secure) {
        try {
            key = Base64.getDecoder().decode(secret);
        } catch (IllegalArgumentException malformed) {
            throw new IllegalArgumentException("JWT_SECRET must be Base64");
        }
        if (key.length < 32 || lifetime <= 0) throw new IllegalArgumentException("Invalid JWT configuration");
        // Preserve the previous key-size selection, independent of the incoming header.
        algorithm = key.length >= 64 ? JWSAlgorithm.HS512 : key.length >= 48 ? JWSAlgorithm.HS384 : JWSAlgorithm.HS256;
        this.lifetime = lifetime;
        this.cookieName = cookieName;
        this.secure = secure;
    }

    public String getJwtFromCookies(HttpServletRequest request) {
        var cookie = WebUtils.getCookie(request,cookieName);
        return cookie == null ? null : cookie.getValue();
    }

    private ResponseCookie cookie(String value,long seconds) {
        return ResponseCookie.from(cookieName,value).path("/api").maxAge(seconds)
                .httpOnly(true).secure(secure).sameSite("Strict").build();
    }

    public ResponseCookie generateJwtCookie(String user,String sid) {
        return cookie(generateTokenFromUsername(user,sid),lifetime/1000);
    }

    public ResponseCookie cleanCookie() { return cookie("",0); }

    public String generateTokenFromUsername(String user,String sid) {
        long now = System.currentTimeMillis();
        var claims = new JWTClaimsSet.Builder().subject(user).claim("sid",sid)
                .jwtID(UUID.randomUUID().toString()).issueTime(new Date(now))
                .expirationTime(new Date(now+lifetime)).build();
        try {
            var jwt = new SignedJWT(new JWSHeader(algorithm),claims);
            jwt.sign(new MACSigner(key));
            return jwt.serialize();
        } catch (JOSEException failure) {
            throw new IllegalStateException("Access token signing unavailable");
        }
    }

    public record Access(String username,String sessionId) {}

    public Access claims(String token) {
        if (token == null || token.length()>4096) throw invalid();
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            if (!algorithm.equals(jwt.getHeader().getAlgorithm()) || !jwt.verify(new MACVerifier(key)))
                throw invalid();
            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            Date now = new Date();
            if (claims.getExpirationTime()==null || !claims.getExpirationTime().after(now)
                    || (claims.getNotBeforeTime()!=null && claims.getNotBeforeTime().after(now))) throw invalid();
            String user = claims.getSubject();
            String sid = claims.getStringClaim("sid");
            if (user==null || user.isBlank() || sid==null || sid.isBlank()) throw invalid();
            return new Access(user,sid);
        } catch (ParseException | JOSEException | IllegalArgumentException malformed) {
            throw invalid();
        }
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Invalid access token");
    }
}
