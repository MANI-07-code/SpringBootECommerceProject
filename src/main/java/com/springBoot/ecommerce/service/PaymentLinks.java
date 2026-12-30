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
                       long amount, long amount_paid, String status, List<Settlement> payments) {
        public Link(String id,String url,String ref,String currency,long amount,long paid,String status) {
            this(id,url,ref,currency,amount,paid,status,List.of());
        }
        public String paymentId() {
            if (payments==null || payments.size()!=1) return null;
            var item = payments.get(0);
            return item!=null && item.amount()==amount && "captured".equals(item.status()) ? item.payment_id() : null;
        }
    }
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown=true)
    public record Settlement(String payment_id,long amount,String status) {}
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final ObjectMapper json = new ObjectMapper();
    @Value("${RAZORPAY_KEY_ID:}") private String keyId;
    @Value("${RAZORPAY_KEY_SECRET:}") private String secret;
    @Value("${RAZORPAY_WEBHOOK_SECRET:}") private String webhookSecret;

    public Link create(String reference, BigDecimal total) {
        var body = Map.of("reference_id", reference, "amount", paise(total), "currency", "INR",
                "accept_partial", false, "expire_by", Instant.now().plusSeconds(3600).getEpochSecond());
        return request("payment_links",json.writeValueAsString(body),Link.class);
    }

    public Link fetch(String id) {
        if (id == null || !id.matches("plink_[A-Za-z0-9]+")) throw new APIException("Invalid link");
        return request("payment_links/"+id,null,Link.class);
    }

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown=true)
    public record Links(List<Link> payment_links) {}

    public Link find(String reference) {
        UUID.fromString(reference);
        var matches = request("payment_links?reference_id="+reference,null,Links.class).payment_links();
        if (matches==null || matches.size()!=1) throw new APIException("Link not yet resolved");
        return matches.get(0);
    }

    public Link cancel(String link) {
        if (!link.matches("plink_[A-Za-z0-9]+")) throw new APIException("Invalid link");
        return request("payment_links/"+link+"/cancel","{}",Link.class);
    }

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown=true)
    public record Refund(String id,String payment_id,String currency,long amount,String status,String receipt) {}
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown=true)
    public record Refunds(List<Refund> items) {}

    public Refund refund(String payment,String receipt,long amount,boolean first) {
        if (payment==null || !payment.matches("pay_[A-Za-z0-9]+")) throw new APIException("Missing payment");
        String path = "payments/"+payment+"/refund";
        if (first) return request(path,json.writeValueAsString(Map.of("amount",amount,"receipt",receipt)),Refund.class);
        var matches = request(path+"s",null,Refunds.class).items().stream()
                .filter(item -> receipt.equals(item.receipt())).toList();
        if (matches.size()!=1) throw new APIException("Refund unresolved");
        return matches.get(0);
    }

    public static long paise(BigDecimal total) {
        return total.movePointRight(2).longValueExact();
    }

    private <T> T request(String path, String body, Class<T> type) {
        if (!keyId.startsWith("rzp_test_") || secret.isBlank())
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Set Razorpay test keys");
        String credentials = Base64.getEncoder().encodeToString((keyId + ":" + secret).getBytes(StandardCharsets.UTF_8));
        var builder = HttpRequest.newBuilder(URI.create("https://api.razorpay.com/v1/" + path))
                .timeout(Duration.ofSeconds(6)).header("Authorization", "Basic " + credentials);
        if (body != null) builder.header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        try {
            var response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 == 2)
                return json.readValue(response.body(),type);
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
