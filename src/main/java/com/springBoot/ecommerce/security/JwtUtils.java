package com.springBoot.ecommerce.security;
import io.jsonwebtoken.*;
        import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

import javax.crypto.SecretKey;
import java.security.Key;
import java.util.Date;

@Component
public class JwtUtils {

    @Value("${spring.app.jwtSecret}")
    private String jwtSecret;

    @Value("${spring.app.jwtExpirationMs}")
    private int jwtExpirationMs;

    @Value("${spring.ecom.app.jwtCookieName}")
    private  String jwtCookie;
    @Value("${shop.secure}") private boolean secure;

    public String getJwtFromCookies(HttpServletRequest request){
        Cookie cookie = WebUtils.getCookie(request,jwtCookie);
        if(cookie!=null){
            return cookie.getValue();
        }
        else{
            return null;
        }
    }

    public ResponseCookie generateJwtCookie(String user,String sid){
        String jwt = generateTokenFromUsername(user,sid);
        ResponseCookie cookie = ResponseCookie.from(jwtCookie,jwt)
                .path("/api")
                .maxAge(jwtExpirationMs / 1000)
                .httpOnly(true).secure(secure).sameSite("Strict")
                .build();
        return cookie;
    }
    public  ResponseCookie cleanCookie(){
        ResponseCookie cookie = ResponseCookie.from(jwtCookie,"").maxAge(0).httpOnly(true).secure(secure).sameSite("Strict")
                .path("/api")
                .build();
        return cookie;
    }

    public String generateTokenFromUsername(String username,String sid) {
        //String username = userDetails.getUsername();
        return Jwts.builder()
                .subject(username).claim("sid",sid).id(java.util.UUID.randomUUID().toString())
                .issuedAt(new Date())
                .expiration(new Date((new Date()).getTime() + jwtExpirationMs))
                .signWith(key())
                .compact();
    }

    public Claims claims(String token) {
        return Jwts.parser()
                .verifyWith((SecretKey) key())
                .build().parseSignedClaims(token)
                .getPayload();
    }

    @jakarta.annotation.PostConstruct
    void checkSigningKey() { key(); }

    private Key key() {
        return Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtSecret));
    }

}
