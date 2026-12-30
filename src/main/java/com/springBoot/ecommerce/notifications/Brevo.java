package com.springBoot.ecommerce.notifications;

import com.springBoot.ecommerce.events.OrderEvent;
import java.util.*;
import org.springframework.web.client.*;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;

@Component
public class Brevo {
    public enum Result { ACCEPTED, RETRY, REVIEW }
    private final RestClient http;
    private final String key;
    private final String sender;

    public Brevo(@Value("${BREVO_API_KEY:}") String key, @Value("${BREVO_SENDER:}") String sender) {
        this.key = key;
        this.sender = sender;
        var factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(5000);
        this.http = RestClient.builder().requestFactory(factory).baseUrl("https://api.brevo.com").build();
    }

    public static String title(OrderEvent.Kind type) {
        return switch (type) {
            case OrderConfirmed -> "Order confirmed";
            case PaymentCompleted -> "Payment received";
            case OrderCancelled -> "Order cancelled";
            case OrderShipped -> "Order shipped";
            case RefundCompleted -> "Refund completed";
            default -> throw new IllegalArgumentException("No notification");
        };
    }

    public Result send(OrderEvent event,String email) {
        if (key.isBlank() || sender.isBlank()) return Result.REVIEW;
        String subject = title(event.type())+" - order #"+event.orderId();
        var request = Map.of("sender",Map.of("email",sender),"subject",subject,
                "textContent",subject+". Open your order history for details.",
                "headers",Map.of("idempotencyKey",event.eventId().toString()),
                "messageVersions",List.of(Map.of("to",List.of(Map.of("email",email)))));
        try {
            http.post().uri("/v3/smtp/email").header("api-key",key).body(request).retrieve().toBodilessEntity();
            return Result.ACCEPTED;
        } catch (RestClientResponseException ex) {
            int code = ex.getStatusCode().value();
            return code==429 || code>=500 ? Result.RETRY : Result.REVIEW;
        } catch (RestClientException ambiguous) {
            return Result.REVIEW;
        }
    }
}
