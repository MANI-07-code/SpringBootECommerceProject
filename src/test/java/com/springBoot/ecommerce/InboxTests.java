package com.springBoot.ecommerce;

import com.springBoot.ecommerce.events.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class InboxTests extends IsolatedDatabase {
    @Autowired Inbox inbox;
    @Autowired JdbcTemplate db;

    @Test void failedNotificationInsertRollsBackDeduplication() {
        var event = new OrderEvent(1,UUID.randomUUID(),987654321,OrderEvent.Kind.OrderConfirmed,1);
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->inbox.accept(event));
        assertEquals(0,db.queryForObject("select count(*) from processed_event where event_id=?",Integer.class,event.eventId().toString()));
    }
}
