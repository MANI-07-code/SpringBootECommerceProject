package com.springBoot.ecommerce.security;

import java.security.*;
import java.util.*;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.ResponseCookie;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.scheduling.annotation.Scheduled;

@Service
@RequiredArgsConstructor
public class Sessions {
    private final JdbcTemplate db;
    private final JwtUtils jwt;
    private final StringRedisTemplate redis;
    private final SecureRandom random = new SecureRandom();
    @Value("${shop.secure}") private boolean secure;
    @Value("${shop.redis}") private boolean cache;
    private static final long LIFETIME = Duration.ofDays(14).toMillis();

    public record Cookies(ResponseCookie access,ResponseCookie refresh) {}
    private record Family(String user,long expires,boolean revoked) {}

    private String digest(String raw) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    private ResponseCookie cookie(String value,long seconds) {
        return ResponseCookie.from("shop_refresh",value).path("/api/auth").httpOnly(true)
                .secure(secure).sameSite("Strict").maxAge(seconds).build();
    }

    private Cookies issue(String user,String sid,long expires) {
        byte[] secret = new byte[32];
        random.nextBytes(secret);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
        db.update("insert into refresh_token(digest,sid,consumed) values(?,?,false)",digest(raw),sid);
        return new Cookies(jwt.generateJwtCookie(user,sid),cookie(raw,(expires-System.currentTimeMillis())/1000));
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public Cookies loginAuthenticated(String user,String authenticatedHash) {
        // Serialize session creation with a concurrent password reset.
        String current=db.queryForObject("select password from users where user_name=? for update",String.class,user);
        if (current==null || !current.equals(authenticatedHash))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED);
        return login(user);
    }

    @Transactional
    public Cookies login(String user) {
        String sid = UUID.randomUUID().toString();
        long expires = System.currentTimeMillis()+LIFETIME;
        db.update("insert into auth_session(sid,username,expires,revoked) values(?,?,?,false)",sid,user,expires);
        return issue(user,sid,expires);
    }

    private String family(String raw) {
        if (raw == null || raw.length()!=43) return null;
        return db.queryForList("select sid from refresh_token where digest=?",String.class,digest(raw))
                .stream().findFirst().orElse(null);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public Optional<Cookies> rotate(String raw) {
        String sid = family(raw);
        if (sid == null) return Optional.empty();
        var f = db.queryForObject("select * from auth_session where sid=? for update",
                (rs,i)->new Family(rs.getString("username"),rs.getLong("expires"),rs.getBoolean("revoked")),sid);
        if (f.revoked() || f.expires()<=System.currentTimeMillis()) return Optional.empty();
        if (db.update("update refresh_token set consumed=true where digest=? and consumed=false",digest(raw))!=1) {
            revoke(sid);
            return Optional.empty(); // commit reuse detection before the controller returns 401
        }
        return Optional.of(issue(f.user(),sid,f.expires()));
    }

    private void revoke(String sid) {
        if (sid==null) return;
        db.update("update auth_session set revoked=true where sid=?",sid);
        if (cache) try {
            redis.opsForValue().set("shop:revoked:"+sid,"1",Duration.ofMinutes(15));
        } catch (org.springframework.dao.DataAccessException unavailable) { /* SQL remains authoritative */ }
    }

    @Transactional
    public Cookies logout(String raw,String sid) {
        revoke(sid);
        String refreshSid = family(raw);
        if (!Objects.equals(sid,refreshSid)) revoke(refreshSid);
        return new Cookies(jwt.cleanCookie(),cookie("",0));
    }

    public boolean active(String user,String sid) {
        if (sid==null) return false;
        if (cache) try {
            if (Boolean.TRUE.equals(redis.hasKey("shop:revoked:"+sid))) return false;
        } catch (org.springframework.dao.DataAccessException unavailable) { /* consult SQL */ }
        return db.queryForObject("select count(*) from auth_session where sid=? and username=? and revoked=false and expires>?",
                Integer.class,sid,user,System.currentTimeMillis())==1;
    }

    public boolean allow(String ip,String action) {
        long minute = System.currentTimeMillis()/60000;
        String bucket = action+":"+ip+":"+minute;
        try {
            db.update("insert into auth_limit(bucket,hits,expires) values(?,1,?)",bucket,(minute+2)*60000);
            return true;
        } catch (org.springframework.dao.DuplicateKeyException existing) {
            return db.update("update auth_limit set hits=hits+1 where bucket=? and hits<?",bucket,
                    action.equals("signin") || action.equals("account") ? 10 : 60)==1;
        }
    }

    @Scheduled(fixedDelay=3600000)
    public void cleanup() {
        db.update("delete from account_action where expires<?",System.currentTimeMillis());
        db.update("delete from auth_limit where expires<?",System.currentTimeMillis());
        db.update("delete from auth_session where expires<?",System.currentTimeMillis());
    }
}
