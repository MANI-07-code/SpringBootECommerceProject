package com.springBoot.ecommerce;

import com.springBoot.ecommerce.events.*;
import com.springBoot.ecommerce.notifications.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class MailTests {
    @Test void outcomesAndTemplates() {
        var queue = mock(DeliveryQueue.class);
        var db = mock(JdbcTemplate.class);
        var provider = mock(Brevo.class);
        var worker = new MailWorker(queue,db,provider);
        for (var kind : List.of(OrderEvent.Kind.OrderConfirmed,OrderEvent.Kind.OrderCancelled,
                OrderEvent.Kind.OrderShipped,OrderEvent.Kind.PaymentCompleted,OrderEvent.Kind.RefundCompleted)) {
            assertFalse(Brevo.title(kind).isBlank());
            var event = new OrderEvent(1,UUID.randomUUID(),42,kind,1);
            var job = new DeliveryQueue.Job(DeliveryQueue.Queue.notification,event,1,"lease");
            when(queue.claim(job.queue())).thenReturn(Optional.of(job));
            when(provider.send(eq(event),any())).thenReturn(Brevo.Result.RETRY,Brevo.Result.REVIEW,Brevo.Result.ACCEPTED);
            worker.deliver();
            worker.deliver();
            worker.deliver();
            verify(queue).finish(job,false,false);
            verify(queue).finish(job,false,true);
            verify(queue).finish(job,true,false);
        }
    }
}
