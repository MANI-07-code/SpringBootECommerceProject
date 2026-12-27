package com.springBoot.ecommerce;

import com.springBoot.ecommerce.Repository.*;
import com.springBoot.ecommerce.enumPack.AppRole;
import com.springBoot.ecommerce.model.*;
import com.springBoot.ecommerce.payload.*;
import com.springBoot.ecommerce.service.*;
import com.springBoot.ecommerce.Exceptions.APIException;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
class ShopFlowTests {
    @Autowired WebApplicationContext context;
    @Autowired ProductRepository products;
    @Autowired UserRepository users;
    @Autowired OrderService orders;
    @MockitoBean PaymentLinks links;
    private final ObjectMapper json = new ObjectMapper();
    MockMvc mvc;
    String name;
    Long address;
    Long product;

    private org.springframework.test.web.servlet.request.RequestPostProcessor csrfHeader() throws Exception {
        var response = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn().getResponse();
        var token = json.readTree(response.getContentAsString());
        Cookie cookie = response.getCookie("XSRF-TOKEN");
        assertNotNull(cookie);
        return request -> {
            request.setCookies(cookie);
            request.addHeader(token.get("header").asString(),token.get("token").asString());
            return request;
        };
    }

    private JsonNode postAs(String actor,String path,String body,int code) throws Exception {
        String result = mvc.perform(post("/api"+path).with(user(actor).roles(actor.equals("admin")?"ADMIN":"USER"))
                .with(csrfHeader()).contentType("application/json").content(body))
                .andExpect(status().is(code)).andReturn().getResponse().getContentAsString();
        return json.readTree(result);
    }

    private Long customer(String actor) throws Exception {
        postAs(actor,"/auth/signup","{\"username\":\""+actor+"\",\"password\":\"samplePass13\",\"email\":\""
                +actor+"@example.org\",\"roles\":[\"admin\"]}",200);
        return postAs(actor,"/addresses","""
                {"street":"South Street","building":"Block A","city":"Trichy","state":"Tamil Nadu",
                 "country":"India","pincode":"620001"}
                """,201).get("addressId").asLong();
    }

    @BeforeEach void prepare() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        if (users.findByUserName("admin").isEmpty()) customer("admin");
        name = "u"+UUID.randomUUID().toString().substring(0,9);
        address = customer(name);
        long category = postAs("admin","/public/categories","{\"categoryName\":\""+name+"\"}",201)
                .get("categoryId").asLong();
        product = postAs("admin","/admin/categories/"+category+"/product","""
                {"productName":"Notebook","description":"Ruled pages","price":199.99,
                 "quantity":1,"discount":10,"specialPrice":1}
                """,201).get("productId").asLong();
    }

    void add(String actor) throws Exception {
        postAs(actor,"/carts/products/"+product+"/quantity/1","",201);
    }

    @Test void realCookieAndCsrf() throws Exception {
        assertEquals(AppRole.ROLE_USER, users.findByUserName(name).orElseThrow().getRoles().iterator().next().getRoleName());
        mvc.perform(post("/api/auth/signin")).andExpect(status().isForbidden());
        var csrfResponse = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn().getResponse();
        var token = json.readTree(csrfResponse.getContentAsString());
        var login = mvc.perform(post("/api/auth/signin").cookie(csrfResponse.getCookie("XSRF-TOKEN"))
                .header(token.get("header").asString(),token.get("token").asString())
                .contentType("application/json").content("{\"username\":\""+name+"\",\"password\":\"samplePass13\"}"))
                .andExpect(status().isOk()).andReturn().getResponse();
        Cookie jwt = login.getCookie("shop_session");
        assertTrue(jwt.isHttpOnly());
        mvc.perform(get("/api/auth/username").cookie(jwt)).andExpect(content().string(name));
        mvc.perform(get("/api/carts").cookie(jwt)).andExpect(status().isForbidden());
        mvc.perform(get("/api/orders")).andExpect(status().isUnauthorized());
    }

    @Test void ownAddressOnly() throws Exception {
        mvc.perform(get("/api/address/"+address).with(user("admin"))).andExpect(status().isNotFound());
        mvc.perform(get("/api/user/addresses").with(user(name))).andExpect(status().isOk());
        postAs(name,"/public/categories","{}",403);
    }

    @Test void cartAndCheckout() throws Exception {
        mvc.perform(get("/api/public/products")).andExpect(status().isOk());
        postAs(name,"/carts/products/"+product+"/quantity/0","",400);
        add(name);
        mvc.perform(put("/api/cart/products/"+product+"/quantity/add").with(user(name)).with(csrfHeader()))
                .andExpect(status().isBadRequest());
        for (int i=0;i<2;i++) {
            mvc.perform(post("/api/order/users/payments/COD").with(user(name)).with(csrfHeader())
                    .header("Idempotency-Key","first").contentType("application/json")
                    .content("{\"addressId\":"+address+",\"pgStatus\":\"PAID\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.payment.status").value("DUE"))
                    .andExpect(jsonPath("$.totalAmount").value(179.99));
        }
        assertEquals(0,stock());
        assertEquals(1,orders.history(email()).size());
        mvc.perform(get("/api/carts/users/cart").with(user(name))).andExpect(jsonPath("$.products").isEmpty());
    }

    int stock() { return products.findById(product).orElseThrow().getQuantity(); }
    String email() { return name+"@example.org"; }

    @Test void onlyOneCustomerGetsLastItem() throws Exception {
        String second = name+"x";
        Long other = customer(second);
        add(name);
        add(second);
        var barrier = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<Boolean>> results = new ArrayList<>();
            for (var entry : Map.of(name,address,second,other).entrySet()) {
                results.add(pool.submit(() -> {
                    barrier.await(5,TimeUnit.SECONDS);
                    try {
                        orders.placeOrder(entry.getKey()+"@example.org","COD",new OrderRequestDTO(entry.getValue()),"key");
                        return true;
                    } catch (APIException e) {
                        assertEquals("Insufficient stock",e.getMessage());
                        return false;
                    }
                }));
            }
            assertNotEquals(results.get(0).get(10,TimeUnit.SECONDS), results.get(1).get(10,TimeUnit.SECONDS));
            assertEquals(0,stock());
        } finally {
            pool.shutdownNow();
        }
    }

    PaymentLinks.Link link(String ref,String status,long paid) {
        return new PaymentLinks.Link("plink_"+product,"https://example.org/test",ref,"INR",17999,paid,status);
    }

    OrderDTO pending() throws Exception {
        add(name);
        when(links.create(anyString(),any())).thenAnswer(call -> link(call.getArgument(0),"created",0));
        return orders.placeOrder(email(),"RAZORPAY",new OrderRequestDTO(address),"key");
    }

    String reference() {
        var ref = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(links).create(ref.capture(),any());
        return ref.getValue();
    }

    @Test void paymentCheckedBeforeConfirmation() throws Exception {
        var order = pending();
        assertEquals("PAYMENT_PENDING",order.orderStatus());
        String ref = reference();
        when(links.fetch(anyString())).thenReturn(link("wrong","paid",17999),link(ref,"paid",17999));
        assertThrows(APIException.class,()->orders.refresh(email(),order.orderId()));
        orders.webhook(order.payment().linkId());
        assertEquals("PAID",orders.history(email()).get(0).payment().status());
    }

    @Test void expiryReleasesOnce() throws Exception {
        var order = pending();
        String ref = reference();
        when(links.fetch(anyString())).thenReturn(link(ref,"expired",0));
        for (int i=0;i<2;i++) orders.webhook(order.payment().linkId());
        assertEquals(1,stock());
        assertEquals("CANCELLED",orders.history(email()).get(0).orderStatus());
    }

    @Test void failedLinkRollsBack() throws Exception {
        add(name);
        when(links.create(anyString(),any())).thenThrow(new APIException("Offline"));
        assertThrows(APIException.class,()->orders.placeOrder(email(),"RAZORPAY",new OrderRequestDTO(address),"key"));
        assertEquals(1,stock());
        assertTrue(orders.history(email()).isEmpty());
        assertEquals("CONFIRMED",orders.placeOrder(email(),"COD",new OrderRequestDTO(address),"retry").orderStatus());
    }

    @Test void sellerCannotChangeAnotherCatalog() throws Exception {
        mvc.perform(delete("/api/admin/products/"+product).with(user(name).roles("SELLER")).with(csrfHeader()))
                .andExpect(status().isForbidden());
        assertEquals(1,stock());
    }

    @Test void removeLastUnitAndRejectForeignCart() throws Exception {
        add(name);
        String body = mvc.perform(get("/api/carts/users/cart").with(user(name)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long cartId = json.readTree(body).get("cartId").asLong();
        mvc.perform(delete("/api/carts/"+cartId+"/product/"+product).with(user("admin")).with(csrfHeader()))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/cart/products/"+product+"/quantity/delete").with(user(name)).with(csrfHeader()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.products").isEmpty());
        assertEquals(1,stock());
    }

    @Test void shopperCannotUseSomeoneElsesDeliveryAddress() throws Exception {
        add(name);
        Long other = customer(name+"y");
        assertThrows(APIException.class,()->orders.placeOrder(email(),"COD",new OrderRequestDTO(other),"key"));
        assertEquals(1,stock());
    }
}
