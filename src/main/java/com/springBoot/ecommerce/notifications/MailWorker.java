package com.springBoot.ecommerce.notifications;

import com.springBoot.ecommerce.events.DeliveryQueue;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name="shop.mail",havingValue="true")
@RequiredArgsConstructor
public class MailWorker {
    private final DeliveryQueue queue;
    private final JdbcTemplate db;
    private final Brevo provider;

    @Scheduled(fixedDelay=1000)
    public void deliver() {
        queue.claim(DeliveryQueue.Queue.notification).ifPresent(job -> {
            String email = db.queryForObject("select email from orders where order_id=?",String.class,job.event().orderId());
            var result = provider.send(job.event(),email);
            queue.finish(job,result==Brevo.Result.ACCEPTED,result==Brevo.Result.REVIEW);
        });
    }
}
