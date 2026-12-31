package com.springBoot.ecommerce.events;

import com.springBoot.ecommerce.notifications.Brevo;
import com.springBoot.ecommerce.security.AccountActions;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration(proxyBeanMethods=false)
@ConditionalOnExpression("${shop.kafka:false} and ${shop.mail:false} and ${shop.workers:false}")
@RequiredArgsConstructor
public class AccountMail {
    private final JdbcTemplate db;
    private final KafkaTemplate<String,String> kafka;
    private final AccountActions actions;
    private final Brevo mail;
    @Bean NewTopic accountTopic() { return TopicBuilder.name("shop.account.v1").partitions(1).replicas(1).build(); }

    @Scheduled(fixedDelay=5000)
    public void publish() {
        long now=System.currentTimeMillis();
        for (var id:db.queryForList("""
                select event_id from account_action where state in ('READY','QUEUED')
                and due<=? and expires>? order by due limit 20
                """,String.class,now,now)) {
            if (db.update("update account_action set state='QUEUED',due=? where event_id=? and state in ('READY','QUEUED') and due<=?",
                    now+30000,id,now)==1) kafka.send("shop.account.v1",id,id);
        }
    }

    @KafkaListener(topics="shop.account.v1",groupId="shop-account-mail-v1")
    public void receive(String event) {
        actions.issue(event).ifPresent(message->{
            if (mail.account(event,message)!=Brevo.Result.ACCEPTED)
                db.update("update account_action set state='REVIEW',digest=null where event_id=? and state='ISSUED'",event);
        });
    }
}
