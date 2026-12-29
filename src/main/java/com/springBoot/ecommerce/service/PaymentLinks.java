package com.springBoot.ecommerce.service;

import com.springBoot.ecommerce.Exceptions.APIException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.*;

@Component
public class PaymentLinks {
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown=true)
    public record Link(String id, String short_url, String reference_id, String currency,
                       long amount, long amount_paid, String status) {}
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final ObjectMapper json = new ObjectMapper();
    @Value("${RAZORPAY_KEY_ID:}") private String keyId;
    @Value("${RAZORPAY_KEY_SECRET:}") private String secret;
    @Value("${RAZORPAY_WEBHOOK_SECRET:}") private String webhookSecret;

    public Link create(String reference, BigDecimal total) {
        var body = Map.of("reference_id", reference, "amount", paise(total), "currency", "INR",
                "accept_partial", false, "expire_by", Instant.now().plusSeconds(3600).getEpochSecond());
        return request("", json.writeValueAsString(body));
    }

    public Link fetch(String id) {
        if (id == null || !id.matches("plink_[A-Za-z0-9]+")) throw new APIException("Invalid link");
        return request("/" + id, null);
    }

    public static long paise(BigDecimal total) {
        return total.movePointRight(2).longValueExact();
    }

    private Link request(String path, String body) {
        if (!keyId.startsWith("rzp_test_") || secret.isBlank())
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Set Razorpay test keys");
        String credentials = Base64.getEncoder().encodeToString((keyId + ":" + secret).getBytes(StandardCharsets.UTF_8));
        var builder = HttpRequest.newBuilder(URI.create("https://api.razorpay.com/v1/payment_links" + path))
                .timeout(Duration.ofSeconds(6)).header("Authorization", "Basic " + credentials);
        if (body != null) builder.header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        try {
            var response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 == 2)
                return json.readValue(response.body(), Link.class);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.io.IOException | tools.jackson.core.JacksonException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Payment provider unavailable");
        }
        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Payment link request failed");
    }

    public String verifiedLinkId(byte[] raw, String signature) {
        if (webhookSecret.isBlank() || signature == null || !signature.matches("[a-fA-F0-9]{64}"))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
            if (!MessageDigest.isEqual(mac.doFinal(raw), HexFormat.of().parseHex(signature)))
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
        try {
            String id = json.readTree(raw).at("/payload/payment_link/entity/id").asString("");
            if (id.matches("plink_[A-Za-z0-9]+")) return id;
        } catch (tools.jackson.core.JacksonException invalid) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid webhook JSON");
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing payment link");
    }
}
