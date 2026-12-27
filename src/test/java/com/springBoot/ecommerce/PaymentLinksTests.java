package com.springBoot.ecommerce;

import com.springBoot.ecommerce.service.PaymentLinks;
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
        payload[0] = ' ';
        assertThrows(ResponseStatusException.class,()->provider.verifiedLinkId(payload,signature));
    }

    @Test void noLivePaymentKeys() {
        var provider = new PaymentLinks();
        ReflectionTestUtils.setField(provider,"keyId","rzp_live_disabled");
        assertThrows(ResponseStatusException.class,()->provider.create("test",java.math.BigDecimal.TEN));
    }
}
