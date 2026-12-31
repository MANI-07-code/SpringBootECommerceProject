package com.springBoot.ecommerce.security;

import com.springBoot.ecommerce.Exceptions.APIException;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@RequiredArgsConstructor
@Transactional(isolation=Isolation.READ_COMMITTED)
public class AccountActions {
    private final JdbcTemplate db;
    private final PasswordEncoder encoder;
    private final SecureRandom random=new SecureRandom();

    private String digest(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    public void request(String email,String purpose) {
        long now=System.currentTimeMillis();
        var ids=db.queryForList("select user_id from users where email=? for update",Long.class,email);
        if (ids.isEmpty()) return;
        long id=ids.get(0);
        if (db.queryForObject("select count(*) from account_action where user_id=? and purpose=? and expires>?",
                Integer.class,id,purpose,now+840000)>0) return;
        db.update("insert into account_action(event_id,user_id,purpose,expires,state,due) values(?,?,?,?,'READY',?)",
                UUID.randomUUID().toString(),id,purpose,now+900000,now);
    }

    public record Message(String email,String purpose,String token) {
        @Override public String toString() { return "Account message [redacted]"; }
    }

    // Issue only when a worker claims the message. No plaintext in the outbox or broker.
    public Optional<Message> issue(String event) {
        var secret=new byte[32];
        random.nextBytes(secret);
        String token=Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
        if (db.update("""
                update account_action set digest=?,state='ISSUED' where event_id=? and digest is null
                and state='QUEUED' and expires>?
                """,digest(token),event,System.currentTimeMillis())!=1) return Optional.empty();
        return Optional.ofNullable(db.queryForObject("""
                select u.email,a.purpose from account_action a join users u on u.user_id=a.user_id where a.event_id=?
                """,(r,n)->new Message(r.getString(1),r.getString(2),token),event));
    }

    public void confirm(String token,String password) {
        String purpose=password==null?"VERIFY":"RESET";
        String hash=digest(token);
        var ids=db.queryForList("select user_id from account_action where digest=? and purpose=?",Long.class,hash,purpose);
        if (ids.isEmpty()) throw new APIException("Invalid or expired code");
        long id=ids.get(0);
        String username=db.queryForObject("select user_name from users where user_id=? for update",String.class,id);
        if (db.update("""
                update account_action set state='USED',digest=null where user_id=? and digest=? and purpose=?
                and state='ISSUED' and expires>?
                """,id,hash,purpose,System.currentTimeMillis())!=1) throw new APIException("Invalid or expired code");
        db.update("update account_action set state='VOID',digest=null where user_id=? and purpose=? and state in ('READY','QUEUED','ISSUED')",id,purpose);
        if (password==null) db.update("update users set email_verified=true where user_id=?",id);
        else {
            if (password.getBytes(StandardCharsets.UTF_8).length>72) throw new APIException("Password too long");
            db.update("update users set password=? where user_id=?",encoder.encode(password),id);
            db.update("update auth_session set revoked=true where username=?",username);
        }
    }
}
