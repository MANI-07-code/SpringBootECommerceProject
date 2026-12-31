package com.springBoot.ecommerce.events;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DeliveryQueue {
    public enum Queue { outbox, notification }
    public record Job(Queue queue,OrderEvent event,int attempt,String lease) {}
    private final JdbcTemplate db;

    // The only interpolated identifiers are internal enum constants.
    // Avoid gap locks on outbox_ready while a fulfilment transaction inserts the next event.
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Optional<Job> claim(Queue q) {
        long now = System.currentTimeMillis();
        db.update("update "+q+" set state='MANUAL' where state='SENDING' and due<=? and attempts>=6",now);
        String query = q == Queue.outbox ? """
                select * from outbox x where state in ('READY','SENDING') and due<=?
                and not exists (select 1 from outbox y where y.order_id=x.order_id
                and y.seq<x.seq and y.state<>'DONE') order by seq limit 1 for update skip locked
                """ : """
                select n.*,n.due as occurred from notification n where state in ('READY','SENDING')
                and due<=? order by due limit 1 for update skip locked
                """;
        var jobs = db.query(query,(rs,i) -> new Job(q,new OrderEvent(1,UUID.fromString(rs.getString("event_id")),
                rs.getLong("order_id"),OrderEvent.Kind.valueOf(rs.getString("event_type")),rs.getLong("occurred")),
                rs.getInt("attempts")+1,UUID.randomUUID().toString()),now);
        if (jobs.isEmpty()) return Optional.empty();
        Job job = jobs.get(0);
        db.update("update "+q+" set state='SENDING',lease=?,attempts=?,due=? where event_id=?",
                job.lease(),job.attempt(),now+60000,job.event().eventId().toString());
        return Optional.of(job);
    }

    public static long retryAt(int attempt) {
        return System.currentTimeMillis() + (1000L << Math.min(attempt,10)) + ThreadLocalRandom.current().nextLong(1000);
    }

    public void finish(Job job,boolean success,boolean permanent) {
        String next = success ? "DONE" : permanent || job.attempt() >= 6 ? "MANUAL" : "READY";
        db.update("update "+job.queue()+" set state=?,due=?,lease=null where event_id=? and lease=?",
                next,retryAt(job.attempt()),job.event().eventId().toString(),job.lease());
    }

    @Transactional
    public void cleanup() {
        long day = 86400000L, now = System.currentTimeMillis();
        db.update("delete from outbox where state='DONE' and due<?",now-14*day);
        db.update("delete from notification where state='DONE' and due<?",now-30*day);
        db.update("delete from processed_event where processed<? and not exists "
                +"(select 1 from notification n where n.event_id=processed_event.event_id)",now-90*day);
    }
}
