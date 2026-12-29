package com.springBoot.ecommerce;

import com.springBoot.ecommerce.service.PaymentLinks;
import java.net.http.*;
import static org.mockito.Mockito.*;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class PaymentLinksTests {
    @Test void verifyOriginalWebhookBytes() throws Exception {
        var provider = new PaymentLinks();
        String key = "local-test-fixture";
        ReflectionTestUtils.setField(provider,"webhookSecret",key);
        byte[] payload = """
                {"payload":{"payment_link":{"entity":{"id":"plink_12"}}}}
                """.getBytes(StandardCharsets.UTF_8);
        var mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
        String signature = HexFormat.of().formatHex(mac.doFinal(payload));
        assertEquals("plink_12",provider.verifiedLinkId(payload,signature));
        for (String invalid : java.util.List.of("{", "{}")) {
            byte[] bytes = invalid.getBytes(StandardCharsets.UTF_8);
            String valid = HexFormat.of().formatHex(mac.doFinal(bytes));
            var error = assertThrows(ResponseStatusException.class,()->provider.verifiedLinkId(bytes,valid));
            assertEquals(400,error.getStatusCode().value());
        }
        payload[0] = ' ';
        assertThrows(ResponseStatusException.class,()->provider.verifiedLinkId(payload,signature));
    }

    @Test void noLivePaymentKeys() {
        var provider = new PaymentLinks();
        ReflectionTestUtils.setField(provider,"keyId","rzp_live_disabled");
        assertThrows(ResponseStatusException.class,()->provider.create("test",java.math.BigDecimal.TEN));
    }

    @Test void offlineCreateAndFetchUseTestTransport() throws Exception {
        var client = mock(HttpClient.class);
        var response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200,200,502);
        when(response.body()).thenReturn("""
            {"id":"plink_123","short_url":"https://example.org/demo","reference_id":"ref",
             "amount":17999,"amount_paid":0,"currency":"INR","status":"created"}
            """);
        when(client.send(any(HttpRequest.class),any(HttpResponse.BodyHandler.class))).thenReturn(response);
        var provider = new PaymentLinks();
        ReflectionTestUtils.setField(provider,"client",client);
        ReflectionTestUtils.setField(provider,"keyId","rzp_test_fixture");
        ReflectionTestUtils.setField(provider,"secret",java.util.UUID.randomUUID().toString());
        var link = provider.create("ref",new java.math.BigDecimal("179.99"));
        assertEquals(link,provider.fetch(link.id()));
        assertThrows(ResponseStatusException.class,()->provider.fetch(link.id()));
        var captured = org.mockito.ArgumentCaptor.forClass(HttpRequest.class);
        verify(client,times(3)).send(captured.capture(),any(HttpResponse.BodyHandler.class));
        var post = captured.getAllValues().get(0);
        assertEquals("POST",post.method());
        assertEquals("https://api.razorpay.com/v1/payment_links",post.uri().toString());
        var subscriber = HttpResponse.BodySubscribers.ofString(StandardCharsets.UTF_8);
        post.bodyPublisher().orElseThrow().subscribe(new java.util.concurrent.Flow.Subscriber<java.nio.ByteBuffer>() {
            public void onSubscribe(java.util.concurrent.Flow.Subscription subscription) { subscriber.onSubscribe(subscription); }
            public void onNext(java.nio.ByteBuffer item) { subscriber.onNext(java.util.List.of(item)); }
            public void onError(Throwable failure) { subscriber.onError(failure); }
            public void onComplete() { subscriber.onComplete(); }
        });
        var body = new tools.jackson.databind.ObjectMapper().readTree(subscriber.getBody().toCompletableFuture().join());
        assertEquals(17999,body.get("amount").asLong());
        assertEquals("ref",body.get("reference_id").asString());
        assertEquals("INR",body.get("currency").asString());
        assertFalse(body.get("accept_partial").asBoolean());
        var get = captured.getAllValues().get(1);
        assertEquals("GET",get.method());
        assertEquals("/v1/payment_links/plink_123",get.uri().getPath());
    }
}
