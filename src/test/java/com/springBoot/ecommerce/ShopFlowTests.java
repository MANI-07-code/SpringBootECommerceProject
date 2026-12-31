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
class ShopFlowTests extends IsolatedDatabase {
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

    @Test void documentationAndMetricsAreAdminOnly() throws Exception {
        context.getBean(com.springBoot.ecommerce.config.ShopMetrics.class).collect();
        mvc.perform(get("/actuator/prometheus").header("Authorization","Bearer offline-test-only-metrics-scrape-fixture"))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("shop_outbox_pending")));
        for (String path : List.of("/api/admin/swagger-ui/index.html","/api/admin/openapi","/actuator/prometheus")) {
            mvc.perform(get(path).with(user(name))).andExpect(status().isForbidden());
            String body = mvc.perform(get(path).with(user("admin").roles("ADMIN")))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertTrue(body.contains(switch(path) {
                case "/api/admin/openapi" -> "/api/orders";
                case "/actuator/prometheus" -> "jvm_memory_used_bytes";
                default -> "Swagger UI";
            }));
        }
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor csrfHeader() throws Exception {
        var response = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn().getResponse();
        var token = json.readTree(response.getContentAsString());
        Cookie cookie = response.getCookie("XSRF-TOKEN");
        assertNotNull(cookie);
        return request -> {
            var cookies = new ArrayList<Cookie>();
            if (request.getCookies()!=null) Collections.addAll(cookies,request.getCookies());
            cookies.add(cookie);
            request.setCookies(cookies.toArray(Cookie[]::new));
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

    @Autowired Coupons coupons;

    @Test void concurrentCouponRedemption() throws Exception {
        String code=name.toUpperCase(Locale.ROOT);
        coupons.create(new Coupons.Offer(code,"PERCENT",BigDecimal.TEN,BigDecimal.ONE,
                BigDecimal.TEN,java.time.Instant.now().plusSeconds(300),1,1));
        String other=name+"x";
        long second=customer(other);
        db.update("update products set quantity=2 where product_id=?",product);
        add(name);
        add(other);
        var pool=Executors.newFixedThreadPool(2);
        var start=new CyclicBarrier(2);
        try {
            var results=new ArrayList<Future<OrderDTO>>();
            for (var actor:Map.of(name,address,other,second).entrySet()) results.add(pool.submit(()->{
                start.await(10,TimeUnit.SECONDS);
                String email=actor.getKey()+"@example.org";
                var request=new OrderRequestDTO(actor.getValue(),code);
                OrderDTO placed;
                try { placed=orders.placeOrder(email,"COD",request,"promo"); }
                catch (APIException rejected) {
                    assertEquals("Coupon unavailable",rejected.getMessage());
                    return null;
                }
                assertEquals(placed.orderId(),orders.placeOrder(email,"COD",request,"promo").orderId());
                assertThrows(APIException.class,()->orders.placeOrder(email,"COD",new OrderRequestDTO(actor.getValue()),"promo"));
                return placed;
            }));
            int winners=0;
            for (var future:results) {
                OrderDTO order=future.get(20,TimeUnit.SECONDS);
                if (order==null) continue;
                winners++;
                assertEquals(new BigDecimal("169.99"),order.totalAmount());
                assertEquals(new BigDecimal("10.00"),order.couponDiscount());
            }
            assertEquals(1,winners);
            assertEquals(1,stock());
        } finally { pool.shutdownNow(); }
    }

    @Test void workspaceReadsRespectSellerSnapshots() throws Exception {
        add(name);
        long id=orders.placeOrder(email(),"COD",new OrderRequestDTO(address),"workspace").orderId();
        mvc.perform(get("/api/workspace/products").with(user(name))).andExpect(status().isForbidden());
        mvc.perform(get("/api/workspace/products?after="+(product-1)).with(user(name).roles("SELLER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/workspace/orders").with(user(name).roles("SELLER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.id=="+id+")]").isEmpty());
        mvc.perform(get("/api/workspace/orders").with(user("admin").roles("SELLER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].items[0].units").value(1));
        mvc.perform(get("/api/admin/reviews").with(user(name))).andExpect(status().isForbidden());
        mvc.perform(get("/api/reviews/mine").with(user(name))).andExpect(status().isOk());
        mvc.perform(get("/api/public/images/default.png")).andExpect(status().isNotFound());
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

    @Test void wrongPasswordAndRevokingLogout() throws Exception {
        mvc.perform(post("/api/auth/signin").with(csrfHeader()).contentType("application/json")
                .content(json.writeValueAsString(Map.of("username", name, "password", UUID.randomUUID().toString()))))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value("Bad credentials"))
                .andExpect(cookie().doesNotExist("shop_session"));
        var token = sessions.login(name).access().getValue();
        var session = new Cookie("shop_session",token);
        mvc.perform(post("/api/auth/signout").with(csrfHeader()).cookie(session))
                .andExpect(status().isOk()).andExpect(cookie().maxAge("shop_session",0))
                .andExpect(cookie().httpOnly("shop_session",true)).andExpect(cookie().path("shop_session","/api"));
        mvc.perform(get("/api/auth/username")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/username").cookie(session)).andExpect(status().isUnauthorized());
    }

    @Test void adminCanManageAnUnreferencedCatalog() throws Exception {
        String label = "edit"+name;
        long category = postAs("admin","/public/categories",json.writeValueAsString(Map.of("categoryName",label)),201)
                .get("categoryId").asLong();
        mvc.perform(put("/api/public/categories/"+category).with(user("admin").roles("ADMIN")).with(csrfHeader())
                .contentType("application/json").content(json.writeValueAsString(Map.of("categoryName",label+"2"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.categoryName").value(label+"2"));
        var item = new HashMap<String,Object>(Map.of("productName",label,"description","Desk lamp",
                "quantity",3,"price",250,"discount",10));
        long id = postAs("admin","/admin/categories/"+category+"/product",json.writeValueAsString(item),201)
                .get("productId").asLong();
        item.put("price",200);
        mvc.perform(put("/api/admin/products/"+id).with(user("admin").roles("ADMIN")).with(csrfHeader())
                .contentType("application/json").content(json.writeValueAsString(item)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.specialPrice").value(180.0));
        mvc.perform(get("/api/public/categories/"+category+"/products"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].productId").value(id));
        for (String path : List.of("products/"+id,"categories/"+category)) {
            mvc.perform(delete("/api/admin/"+path).with(user("admin").roles("ADMIN")).with(csrfHeader()))
                    .andExpect(status().isOk());
        }
        assertFalse(products.existsById(id));
    }

    @Test void catalogAndOwnedOrderDetails() throws Exception {
        for (String url : List.of("/api/public/products","/api/public/categories"))
            mvc.perform(get(url).param("sortOrder","invalid")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/public/products/keyword/Notebook").param("pageSize","1")
                .param("sortBy","price").param("sortOrder","asc"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1));
        add(name);
        var placed = orders.placeOrder(email(),"COD",new OrderRequestDTO(address),"details");
        var url = "/api/orders/"+placed.orderId();
        mvc.perform(get(url).with(user(name))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value(179.99));
        mvc.perform(get(url).with(user("admin"))).andExpect(status().isBadRequest());
    }

    @Test void rejectTruncatedImageAndStripTrailingData(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        var service = new FileServiceImpl();
        var output = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(4,4,1),"png",output);
        byte[] png = output.toByteArray();
        var bad = new org.springframework.mock.web.MockMultipartFile("image","bad.png","image/png",Arrays.copyOf(png,12));
        assertThrows(APIException.class, () -> service.uploadImage(dir.toString(),bad));
        output.write(new byte[500]);
        var good = new org.springframework.mock.web.MockMultipartFile("image","good.png","image/png",output.toByteArray());
        var stored = dir.resolve(service.uploadImage(dir.toString(),good));
        assertTrue(java.nio.file.Files.size(stored) < output.size());
        assertEquals(4,javax.imageio.ImageIO.read(stored.toFile()).getWidth());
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

    @Test void rejectOversizeBcryptInputsAndInvalidCookie() throws Exception {
        String oversized = "\u20ac".repeat(25);
        for (String action : List.of("signup","signin")) {
            postAs(name,"/auth/"+action,"{\"username\":\"test\",\"email\":\"test@example.org\","
                    +"\"password\":\""+oversized+"\"}",400);
        }
        mvc.perform(get("/api/orders").cookie(new Cookie("shop_session","invalid.jwt.token")))
                .andExpect(status().isUnauthorized());
        var stored = users.findByUserName(name).orElseThrow();
        assertTrue(context.getBean(org.springframework.security.crypto.password.PasswordEncoder.class)
                .matches("samplePass13",stored.getPassword()));
    }

    @Test void duplicateCheckoutIsSerialized() throws Exception {
        add(name);
        var barrier = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Long> checkout = () -> {
                barrier.await(15,TimeUnit.SECONDS);
                return orders.placeOrder(email(),"COD",new OrderRequestDTO(address),"same").orderId();
            };
            var a = pool.submit(checkout);
            var b = pool.submit(checkout);
            assertEquals(a.get(30,TimeUnit.SECONDS),b.get(30,TimeUnit.SECONDS));
            assertEquals(0,stock());
            assertEquals(1,orders.history(email()).size());
            assertThrows(APIException.class, () ->
                    orders.placeOrder(email(),"RAZORPAY",new OrderRequestDTO(address),"same"));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test void failedAttemptKeepsReservationUntilCancellation() throws Exception {
        var order = pending();
        String ref = reference();
        when(links.fetch(anyString())).thenReturn(link(ref,"created",0),link(ref,"cancelled",0));
        assertThrows(APIException.class,()->orders.refresh("other@example.org",order.orderId()));
        assertEquals("PAYMENT_PENDING",orders.refresh(email(),order.orderId()).orderStatus());
        assertEquals(0,stock());
        orders.webhook(order.payment().linkId());
        orders.webhook(order.payment().linkId());
        assertEquals(1,stock());
        verify(links,times(2)).fetch(order.payment().linkId());
        mvc.perform(get("/api/orders").with(user(name)))
                .andExpect(jsonPath("$[0].payment.status").value("CANCELLED"));
    }

    @Test void malformedCreationRollsBack() throws Exception {
        add(name);
        when(links.create(anyString(),any())).thenAnswer(call -> new PaymentLinks.Link(
                "plink_123","javascript:bad",call.getArgument(0),"INR",17999,0,"created"));
        assertThrows(APIException.class,()->orders.placeOrder(email(),"RAZORPAY",new OrderRequestDTO(address),"link"));
        assertEquals(1,stock());
        assertTrue(orders.history(email()).isEmpty());
    }

    @Test void schemaRelationshipsAndUniqueKeys() throws Exception {
        try (var connection = context.getBean(javax.sql.DataSource.class).getConnection()) {
            var meta = connection.getMetaData();
            boolean upper = meta.storesUpperCaseIdentifiers();
            var foreignKeys = new TreeSet<String>();
            var uniqueKeys = new TreeSet<String>();
            for (String table : List.of("user_role","users","roles","addresses","products","category",
                    "carts","cart_items","orders","order_items","payments","wishlist","product_review","coupon")) {
                String physical = upper ? table.toUpperCase(Locale.ROOT) : table;
                try (var keys = meta.getImportedKeys(connection.getCatalog(),connection.getSchema(),physical)) {
                    while (keys.next()) {
                        foreignKeys.add(table+"."+keys.getString("FKCOLUMN_NAME").toLowerCase(Locale.ROOT)
                                +"->"+keys.getString("PKTABLE_NAME").toLowerCase(Locale.ROOT));
                    }
                }
                Map<String,Set<String>> indexes = new HashMap<>();
                try (var keys = meta.getIndexInfo(connection.getCatalog(),connection.getSchema(),physical,true,false)) {
                    while (keys.next()) {
                        String column = keys.getString("COLUMN_NAME");
                        if (column != null) indexes.computeIfAbsent(keys.getString("INDEX_NAME"), k -> new TreeSet<>())
                                .add(column.toLowerCase(Locale.ROOT));
                    }
                }
                indexes.values().forEach(cols -> uniqueKeys.add(table+"."+String.join(",",cols)));
            }
            assertEquals(Set.of("user_role.user_id->users","user_role.role_id->roles","addresses.user_id->users",
                    "products.category_id->category","products.seller_id->users","carts.user_id->users",
                    "cart_items.cart_id->carts","cart_items.product_id->products","orders.payment_id->payments",
                    "wishlist.user_id->users","wishlist.product_id->products","orders.coupon_code->coupon",
                    "product_review.user_id->users","product_review.product_id->products",
                    "order_items.order_id->orders","order_items.product_id->products"),foreignKeys);
            for (String index : List.of("users.email","users.user_name","roles.role_name","category.category_name",
                    "payments.link_id","orders.email,request_key","orders.payment_id","carts.user_id",
                    "wishlist.product_id,user_id","product_review.product_id,user_id","coupon.code",
                    "cart_items.cart_id,product_id","user_role.role_id,user_id")) {
                assertTrue(uniqueKeys.contains(index), () -> index+" missing from "+uniqueKeys);
            }
        }
    }

    @Test void databaseEnforcesCartAndOrderReferences() throws Exception {
        var jdbc = new org.springframework.jdbc.core.JdbcTemplate(context.getBean(javax.sql.DataSource.class));
        try (var connection = jdbc.getDataSource().getConnection()) {
            assertEquals(System.getenv("SHOP_TEST_PORT") == null ? "H2" : "MySQL",
                    connection.getMetaData().getDatabaseProductName());
        }
        add(name);
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () ->
                jdbc.update("insert into cart_items(cart_id, product_id, quantity) "
                        +"select cart_id, product_id, quantity from cart_items where product_id=?",product));
        var order = orders.placeOrder(email(),"COD",new OrderRequestDTO(address),"database");
        assertEquals(0,new BigDecimal("179.99").compareTo(order.totalAmount()));
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () ->
                jdbc.update("delete from products where product_id=?",product));
        assertEquals(1,orders.history(email()).get(0).orderItems().size());
    }

    @Autowired com.springBoot.ecommerce.security.Sessions sessions;

    @Test void replayInvalidatesNewCookieAndLogoutRevokes() throws Exception {
        var pair = sessions.login(name);
        var rotated = sessions.rotate(pair.refresh().getValue()).orElseThrow();
        Cookie access = new Cookie("shop_session",rotated.access().getValue());
        mvc.perform(get("/api/orders").cookie(access)).andExpect(status().isOk());
        mvc.perform(post("/api/auth/refresh").cookie(new Cookie("shop_refresh",rotated.refresh().getValue())))
                .andExpect(status().isForbidden());
        assertTrue(sessions.rotate(pair.refresh().getValue()).isEmpty());
        assertTrue(sessions.rotate(rotated.refresh().getValue()).isEmpty());
        mvc.perform(get("/api/orders").cookie(access)).andExpect(status().isUnauthorized());

        var fresh = sessions.login(name);
        Cookie cookie = new Cookie("shop_session",fresh.access().getValue());
        mvc.perform(post("/api/auth/signout").with(csrfHeader()).cookie(cookie)).andExpect(status().isOk());
        mvc.perform(get("/api/orders").cookie(cookie)).andExpect(status().isUnauthorized());
        assertTrue(sessions.rotate(fresh.refresh().getValue()).isEmpty());
    }

    @Test void fixedWindowRejectsEleventhLogin() {
        for (int i=0;i<10;i++) assertTrue(sessions.allow(name,"signin"));
        assertFalse(sessions.allow(name,"signin"));
    }


    @Autowired org.springframework.jdbc.core.JdbcTemplate db;
    @Autowired OrderServiceImpl coordinator;

    @Test void lostCreationResponseIsResolvedByReference() throws Exception {
        add(name);
        when(links.create(anyString(),any())).thenAnswer(call -> {
            assertFalse(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
            assertEquals(1,db.queryForObject("select count(*) from payment_intent where reference_id=?",
                    Integer.class,(String)call.getArgument(0)));
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_GATEWAY);
        });
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->orders.placeOrder(email(),"RAZORPAY",
                new OrderRequestDTO(address),"ambiguous"));
        String ref = reference();
        var pending = orders.placeOrder(email(),"RAZORPAY",new OrderRequestDTO(address),"ambiguous");
        verify(links,times(1)).create(anyString(),any());
        assertEquals(0,stock());
        when(links.find(ref)).thenReturn(link(ref,"paid",17999));
        db.update("update payment_intent set due=0 where order_id=?",pending.orderId());
        coordinator.reconcileDue();
        assertEquals("CONFIRMED",orders.history(email()).get(0).orderStatus());
        assertEquals("CLOSED",db.queryForObject("select state from payment_intent where order_id=?",String.class,pending.orderId()));
    }


    @Autowired RefundWorker refunds;

    @Test void cashEvidenceRequiresDeliveryAndExactReceipts() throws Exception {
        add(name);
        long id=orders.placeOrder(email(),"COD",new OrderRequestDTO(address),"cash").orderId();
        String url="/admin/orders/"+id+"/cash";
        String proof="{\"reference\":\"CASH-TEST-"+id+"\",\"amount\":179.99}";
        postAs("admin",url,proof,400);
        for (String state:List.of("PROCESSING","SHIPPED","DELIVERED"))
            mvc.perform(post("/api/orders/"+id+"/status/"+state).with(user("admin").roles("ADMIN")).with(csrfHeader()))
                    .andExpect(status().isOk()).andExpect(content().string(state));
        postAs(name,url,proof,403);
        String queue="/api/admin/reconciliation?after="+(id-1);
        mvc.perform(get(queue).with(user("admin").roles("ADMIN"))).andExpect(jsonPath("$[0].cashDue").value(true));
        postAs("admin",url,proof.replace("179.99","180"),400);
        postAs("admin",url,proof,200);
        postAs("admin",url,proof,400);
        var result=mvc.perform(post("/api/orders/"+id+"/returns").with(user(name)).with(csrfHeader())
                .header("Idempotency-Key","cash-return").contentType("application/json")
                .content("{\"productId\":"+product+",\"units\":1,\"reason\":\"Defective\"}")).andExpect(status().isOk()).andReturn();
        long rid=json.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        String path="/admin/orders/"+id+"/returns/"+rid+"/";
        String refund=url+"/refunds/"+rid;
        postAs("admin",refund,proof,400);
        postAs("admin",path+"APPROVED","",200);
        postAs("admin",path+"RECEIVED","",200);
        String second=proof.replace("CASH","RETURN");
        mvc.perform(get(queue).with(user("admin").roles("ADMIN"))).andExpect(jsonPath("$[0].returnReviews").value(1));
        db.update("update return_refund set amount=100 where return_id=?",rid);
        postAs("admin",refund,second.replace("179.99","100"),400);
        db.update("update return_refund set amount=179.99 where return_id=?",rid);
        postAs(name,refund,second,403);
        postAs("admin",refund,second.replace("179.99","180"),400);
        postAs("admin",refund,proof,409);
        postAs("admin",refund,second,200);
        postAs("admin",refund,second,400);
        mvc.perform(get("/api"+url).with(user("admin").roles("ADMIN"))).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get(queue).with(user("admin").roles("ADMIN"))).andExpect(jsonPath("$.length()").value(0));
    }

    @Test void invoiceUsesOrderSnapshots() throws Exception {
        db.update("update products set product_name=? where product_id=?","Notebook Αθήνα Москва café",product);
        add(name);
        var order=orders.placeOrder(email(),"COD",new OrderRequestDTO(address),"invoice");
        db.update("update products set product_name='Changed' where product_id=?",product);
        String path="/api/orders/"+order.orderId()+"/invoice";
        mvc.perform(get(path).with(user("admin").roles("USER"))).andExpect(status().isNotFound());
        mvc.perform(get(path).with(user("admin").roles("ADMIN"))).andExpect(status().isOk());
        byte[] bytes=mvc.perform(get(path).with(user(name))).andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf")).andReturn().getResponse().getContentAsByteArray();
        try (var pdf=org.apache.pdfbox.Loader.loadPDF(bytes)) {
            var text=new org.apache.pdfbox.text.PDFTextStripper().getText(pdf);
            assertTrue(text.contains("Notebook") && text.contains("179.99") && text.contains("South Street"));
            assertFalse(text.contains("Changed"));
            assertTrue(text.contains("Αθήνα Москва café"));
            if (Boolean.getBoolean("shop.preview")) {
                var image=new org.apache.pdfbox.rendering.PDFRenderer(pdf).renderImage(0);
                javax.imageio.ImageIO.write(image,"PNG",new java.io.File("target/phase3/invoice-preview.png"));
            }
        }
    }

    @Test void internalShipmentTracksDelivery() throws Exception {
        add(name);
        String base="/api/orders/"+orders.placeOrder(email(),"COD",new OrderRequestDTO(address),"ship").orderId();
        for (String state : List.of("PROCESSING","SHIPPED","OUT_FOR_DELIVERY","DELIVERED")) {
            mvc.perform(post(base+"/status/"+state).with(user("admin").roles("ADMIN")).with(csrfHeader()))
                    .andExpect(status().isOk());
            if (!"PROCESSING".equals(state))
                mvc.perform(get(base+"/shipment").with(user(name))).andExpect(status().isOk())
                        .andExpect(jsonPath("$.status").value(state))
                        .andExpect(jsonPath("$.trackingReference").value(org.hamcrest.Matchers.startsWith("INTERNAL-")));
        }
        mvc.perform(get(base+"/shipment").with(user("admin"))).andExpect(status().isBadRequest());
    }

    @Test void enforceFulfilmentAndOwnership() throws Exception {
        add(name);
        var order = orders.placeOrder(email(),"COD",new OrderRequestDTO(address),"state");
        String base = "/api/orders/"+order.orderId();
        mvc.perform(post(base+"/status/PROCESSING").with(user(name).roles("SELLER")).with(csrfHeader()))
                .andExpect(status().isForbidden());
        postAs("admin","/orders/"+order.orderId()+"/status/SHIPPED","",400);
        for (String state : List.of("PROCESSING","SHIPPED","DELIVERED")) {
            mvc.perform(post(base+"/status/"+state).with(user("admin").roles("ADMIN")).with(csrfHeader()))
                    .andExpect(status().isOk());
        }
        postAs(name,"/orders/"+order.orderId()+"/cancel","",400);
        mvc.perform(get(base+"/history").with(user(name))).andExpect(jsonPath("$.length()").value(4));
        assertEquals(0,stock());
    }

    @Test void wishlistAndVerifiedRating() throws Exception {
        String saved="/api/wishlist/"+product;
        for (int i=0;i<2;i++) mvc.perform(post(saved).with(user(name)).with(csrfHeader())).andExpect(status().isOk());
        mvc.perform(get("/api/wishlist").with(user(name))).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/wishlist").with(user("admin"))).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(delete(saved).with(user("admin")).with(csrfHeader())).andExpect(status().isBadRequest());
        mvc.perform(delete(saved).with(user(name)).with(csrfHeader())).andExpect(status().isOk());
        String path="/api/reviews/"+product;
        String body="{\"rating\":4,\"comment\":\"Good\"}";
        mvc.perform(post(path).with(user(name)).with(csrfHeader()).contentType("application/json").content(body))
                .andExpect(status().isBadRequest());
        add(name);
        var order=orders.placeOrder(email(),"COD",new OrderRequestDTO(address),"review");
        for (String state : List.of("PROCESSING","SHIPPED","DELIVERED"))
            mvc.perform(post("/api/orders/"+order.orderId()+"/status/"+state).with(user("admin").roles("ADMIN"))
                    .with(csrfHeader())).andExpect(status().isOk());
        for (int code : List.of(200,400))
            mvc.perform(post(path).with(user(name)).with(csrfHeader()).contentType("application/json").content(body))
                    .andExpect(status().is(code));
        String list="/api/public/products/"+product+"/reviews";
        var result=mvc.perform(get(list)).andExpect(jsonPath("$.average").value(4.0)).andReturn();
        long id=json.readTree(result.getResponse().getContentAsString()).get("items").get(0).get("id").asLong();
        mvc.perform(put("/api/admin/reviews/"+id+"?visible=false").with(user("admin").roles("ADMIN")).with(csrfHeader()))
                .andExpect(status().isOk());
        mvc.perform(get(list)).andExpect(jsonPath("$.items.length()").value(0));
        mvc.perform(delete("/api/reviews/"+id).with(user(name)).with(csrfHeader())).andExpect(status().isOk());
    }

    @Test void ownerCancelsCodOnce() throws Exception {
        add(name);
        var order = orders.placeOrder(email(),"COD",new OrderRequestDTO(address),"cod");
        String path = "/orders/"+order.orderId()+"/cancel";
        postAs("admin",path,"",400);
        for (int i=0;i<2;i++) postAs(name,path,"",200);
        assertEquals(1,stock());
        assertEquals("VOID",orders.history(email()).get(0).payment().status());
    }

    @Test void paidCancellationReconcilesLostRefundResponse() throws Exception {
        var order = pending();
        var paid = new PaymentLinks.Link(order.payment().linkId(),"https://example.org",reference(),"INR",
                17999,17999,"paid",List.of(new PaymentLinks.Settlement("pay_Test"+product,17999,"captured")));
        when(links.fetch(anyString())).thenReturn(paid);
        orders.webhook(order.payment().linkId());
        for (int i=0;i<2;i++) postAs(name,"/orders/"+order.orderId()+"/cancel","",200);
        assertEquals(1,stock());
        String receipt = db.queryForObject("select receipt from refund_request where order_id=?",String.class,order.orderId());
        when(links.refund("pay_Test"+product,receipt,17999,true)).thenThrow(new APIException("Timeout"));
        when(links.refund("pay_Test"+product,receipt,17999,false)).thenReturn(
                new PaymentLinks.Refund("rfnd_test"+product,"pay_Test"+product,"INR",17999,"processed",receipt));
        refunds.process();
        db.update("update refund_request set due=0 where order_id=?",order.orderId());
        refunds.process();
        refunds.process();
        verify(links,times(1)).refund("pay_Test"+product,receipt,17999,true);
        assertEquals("REFUNDED",orders.history(email()).get(0).payment().status());
        assertEquals(1,db.queryForObject("select count(*) from outbox where order_id=? and event_type='RefundCompleted'",
                Integer.class,order.orderId()));
    }


    @Autowired com.springBoot.ecommerce.security.AccountActions actions;

    @Test void accountActionsAreSingleUseAndRevokeSessions() throws Exception {
        var mail=mock(com.springBoot.ecommerce.notifications.Brevo.class);
        when(mail.account(anyString(),any())).thenReturn(com.springBoot.ecommerce.notifications.Brevo.Result.ACCEPTED);
        var consumer=new com.springBoot.ecommerce.events.AccountMail(db,null,actions,mail);
        sessions.login(name);
        String previousHash=db.queryForObject("select password from users where user_name=?",String.class,name);
        for (String email:List.of("absent@example.org",email()))
            mvc.perform(post("/api/auth/forgot-password").with(csrfHeader()).contentType("application/json")
                    .content("{\"email\":\""+email+"\"}")).andExpect(status().isAccepted());
        String event=db.queryForObject("select event_id from account_action where user_id=(select user_id from users where user_name=?)",String.class,name);
        db.update("update account_action set state='QUEUED' where event_id=?",event);
        consumer.receive(event);
        consumer.receive(event);
        var message=org.mockito.ArgumentCaptor.forClass(com.springBoot.ecommerce.security.AccountActions.Message.class);
        verify(mail,times(1)).account(eq(event),message.capture());
        String token=message.getValue().token();
        assertNotEquals(token,db.queryForObject("select digest from account_action where event_id=?",String.class,event));
        assertThrows(APIException.class,()->actions.confirm(token,null));
        for (int code:List.of(200,400))
            mvc.perform(post("/api/auth/reset-password").with(csrfHeader()).contentType("application/json")
                    .content("{\"token\":\""+token+"\",\"password\":\"Replacement123\"}")).andExpect(status().is(code));
        assertEquals(0,db.queryForObject("select count(*) from auth_session where username=? and revoked=false",Integer.class,name));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->sessions.loginAuthenticated(name,previousHash));
        actions.request(email(),"VERIFY");
        String verifyId=db.queryForObject("select event_id from account_action where user_id=(select user_id from users where user_name=?) and purpose='VERIFY'",String.class,name);
        db.update("update account_action set state='QUEUED' where event_id=?",verifyId);
        var proof=actions.issue(verifyId).orElseThrow();
        db.update("update account_action set expires=0 where event_id=?",verifyId);
        assertThrows(APIException.class,()->actions.confirm(proof.token(),null));
        actions.request(email(),"VERIFY");
        String latest=db.queryForObject("select event_id from account_action where user_id=(select user_id from users where user_name=?) and state='READY'",String.class,name);
        db.update("update account_action set state='QUEUED' where event_id=?",latest);
        actions.confirm(actions.issue(latest).orElseThrow().token(),null);
        assertTrue(db.queryForObject("select email_verified from users where user_name=?",Boolean.class,name));
    }

    @Test void analyticsUsesOrderDateAndPaidAmounts() throws Exception {
        String path="/api/admin/analytics?from=2001-01-01&to=2001-01-01";
        mvc.perform(get(path).with(user(name))).andExpect(status().isForbidden());
        long id=confirmedRazorpay(true);
        db.update("update orders set order_date='2001-01-01' where order_id=?",id);
        var result=mvc.perform(get(path).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.orders").value(1)).andReturn();
        var day=json.readTree(result.getResponse().getContentAsString().toLowerCase(Locale.ROOT)).get("daily").get(0);
        assertEquals(179.99,day.get("net_collected").asDouble(),0.001);
        assertEquals(0,day.get("delivered_sales").asDouble(),0.001);
    }

    @Autowired ReturnRefundWorker returnWorker;

    @Test void oneReturnOneRefund() throws Exception {
        long id=confirmedRazorpay(true);
        String path="/api/orders/"+id;
        for (String state : List.of("PROCESSING","SHIPPED","DELIVERED"))
            mvc.perform(post(path+"/status/"+state).with(user("admin").roles("ADMIN")).with(csrfHeader()))
                    .andExpect(status().isOk());
        String body="{\"productId\":"+product+",\"units\":1,\"reason\":\"Does not fit\"}";
        mvc.perform(post(path+"/returns").with(user("admin")).with(csrfHeader()).header("Idempotency-Key","other")
                .contentType("application/json").content(body)).andExpect(status().isBadRequest());
        var pool=Executors.newFixedThreadPool(2);
        var gate=new CyclicBarrier(2);
        var keys=List.of("first","second");
        try {
            var requests=new ArrayList<Future<Integer>>();
            for (String key:keys) requests.add(pool.submit(()->{
                var csrf=csrfHeader();
                gate.await(10,TimeUnit.SECONDS);
                return mvc.perform(post(path+"/returns").with(user(name)).with(csrf).header("Idempotency-Key",key)
                        .contentType("application/json").content(body)).andReturn().getResponse().getStatus();
            }));
            assertEquals(Set.of(200,400),new HashSet<>(List.of(requests.get(0).get(20,TimeUnit.SECONDS),requests.get(1).get(20,TimeUnit.SECONDS))));
        } finally { pool.shutdownNow(); }
        long rid=db.queryForObject("select return_id from merchandise_return where order_id=?",Long.class,id);
        String admin="/admin/orders/"+id+"/returns/"+rid+"/";
        postAs(name,admin+"APPROVED","",403);
        postAs("admin",admin+"APPROVED","",200);
        for (int i=0;i<2;i++) postAs("admin",admin+"RECEIVED?restock=true","",200);
        assertEquals(1,stock());
        String receipt=db.queryForObject("select receipt from return_refund where return_id=?",String.class,rid);
        String payment="pay_A"+product;
        when(links.refund(payment,receipt,17999,true)).thenReturn(
                new PaymentLinks.Refund("rfnd_R"+product,payment,"INR",17999,"processed",receipt));
        returnWorker.process();
        returnWorker.process();
        verify(links,times(1)).refund(payment,receipt,17999,true);
        mvc.perform(get(path+"/returns").with(user(name))).andExpect(jsonPath("$[0].refund").value("COMPLETED"));
    }

    private long confirmedRazorpay(boolean captured) throws Exception {
        var order = pending();
        var settlements = captured ? List.of(new PaymentLinks.Settlement("pay_A"+product,17999,"captured"))
                : List.<PaymentLinks.Settlement>of();
        String ref = reference();
        when(links.fetch(order.payment().linkId())).thenReturn(new PaymentLinks.Link(order.payment().linkId(),
                "https://example.org",ref,"INR",17999,17999,"paid",settlements));
        orders.webhook(order.payment().linkId());
        return order.orderId();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"missingIntent","missingCapture","incompleteReference","amount","method","mismatchedCapture"})
    void unsafePaymentRequiresReview(String fault) throws Exception {
        long id = confirmedRazorpay(!fault.equals("missingCapture"));
        String updatePayment = " where payment_id=(select payment_id from orders where order_id=?)";
        switch (fault) {
            case "missingIntent" -> db.update("delete from payment_intent where order_id=?",id);
            case "incompleteReference" -> db.update("update payments set reference_id=null"+updatePayment,id);
            case "amount" -> db.update("update payment_intent set amount=1 where order_id=?",id);
            case "method" -> db.update("update payments set payment_method='COD'"+updatePayment,id);
            case "mismatchedCapture" -> db.update("update payment_intent set provider_payment='pay_other' where order_id=?",id);
        }
        for (int i=0;i<2;i++) postAs(name,"/orders/"+id+"/cancel","",200);
        refunds.process();
        assertEquals(1,stock());
        assertEquals("MANUAL",db.queryForObject("select state from refund_request where order_id=?",String.class,id));
        assertEquals("UNVERIFIED_PAYMENT",db.queryForObject("select action_code from reconciliation_audit where order_id=? order by seq desc limit 1",String.class,id));
        verify(links,never()).refund(any(),any(),anyLong(),anyBoolean());
    }

    @Test void missingIntentAfterClaimSchedulingDoesNotStrandRefund() throws Exception {
        long id = confirmedRazorpay(true);
        postAs(name,"/orders/"+id+"/cancel","",200);
        db.update("delete from payment_intent where order_id=?",id);
        refunds.process();
        assertEquals("REFUND_REVIEW",db.queryForObject("select pg_status from payments where payment_id=(select payment_id from orders where order_id=?)",String.class,id));
        assertEquals("MANUAL",db.queryForObject("select state from refund_request where order_id=?",String.class,id));
        verify(links,never()).refund(any(),any(),anyLong(),anyBoolean());
    }

    @Test void previousRefundOrDispatchCannotStartAnotherTransfer() throws Exception {
        long id = confirmedRazorpay(true);
        postAs(name,"/orders/"+id+"/cancel","",200);
        db.update("update capture_evidence set dispatched=true where order_id=?",id);
        refunds.process();
        assertEquals("MANUAL",db.queryForObject("select state from refund_request where order_id=?",String.class,id));
        db.update("update refund_request set state='COMPLETED' where order_id=?",id);
        db.update("update payments set pg_status='REFUNDED' where payment_id=(select payment_id from orders where order_id=?)",id);
        postAs(name,"/orders/"+id+"/cancel","",200);
        refunds.process();
        verify(links,never()).refund(any(),any(),anyLong(),anyBoolean());
        assertEquals("COMPLETED",db.queryForObject("select state from refund_request where order_id=?",String.class,id));
        assertEquals(1,stock());
    }

    @Test void onlyCheckoutSellerRetainsFulfilmentAfterTransfer() throws Exception {
        add(name);
        long id = orders.placeOrder(email(),"COD",new OrderRequestDTO(address),"transfer").orderId();
        db.update("update products set seller_id=? where product_id=?",users.findByUserName(name).orElseThrow().getUserId(),product);
        String path = "/api/orders/"+id+"/status/PROCESSING";
        mvc.perform(post(path).with(user(name).roles("SELLER")).with(csrfHeader())).andExpect(status().isForbidden());
        mvc.perform(post(path).with(user("admin").roles("SELLER")).with(csrfHeader())).andExpect(status().isOk());
    }

    @Test void legacyLineNeedsAdminEvenWhenSnapshotMatches() throws Exception {
        add(name);
        long id = orders.placeOrder(email(),"COD",new OrderRequestDTO(address),"legacy").orderId();
        db.update("update order_items set seller_verified=false where order_id=?",id);
        String path = "/api/orders/"+id+"/status/PROCESSING";
        mvc.perform(post(path).with(user("admin").roles("SELLER")).with(csrfHeader())).andExpect(status().isForbidden());
        String list = "/api/admin/reconciliation?after="+(id-1);
        mvc.perform(get(list).with(user(name).roles("SELLER"))).andExpect(status().isForbidden());
        mvc.perform(get(list).with(user(name))).andExpect(status().isForbidden());
        mvc.perform(get(list).with(user("admin").roles("ADMIN"))).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].orderId").value(id)).andExpect(jsonPath("$[0].sellerReview").value(true));
        mvc.perform(post(path).with(user("admin").roles("ADMIN")).with(csrfHeader())).andExpect(status().isOk());
    }

    @Test void mixedSellersRequireAdmin() throws Exception {
        add(name);
        long category = postAs("admin","/public/categories","{\"categoryName\":\"more"+name+"\"}",201)
                .get("categoryId").asLong();
        long second = postAs("admin","/admin/categories/"+category+"/product","""
                {"productName":"Pencil","description":"Pencil HB","price":4,"quantity":3,"discount":0}
                """,201).get("productId").asLong();
        db.update("update products set seller_id=? where product_id=?",users.findByUserName(name).orElseThrow().getUserId(),second);
        postAs(name,"/carts/products/"+second+"/quantity/1","",201);
        var order = orders.placeOrder(email(),"COD",new OrderRequestDTO(address),"mixed");
        String path = "/api/orders/"+order.orderId()+"/status/PROCESSING";
        for (String seller : List.of(name,"admin")) {
            mvc.perform(post(path).with(user(seller).roles("SELLER")).with(csrfHeader())).andExpect(status().isForbidden());
        }
        mvc.perform(post(path).with(user("admin").roles("ADMIN")).with(csrfHeader())).andExpect(status().isOk());
    }

    @Test void expiredFamilyCannotRotate() {
        var pair = sessions.login(name);
        db.update("update auth_session set expires=1 where username=?",name);
        assertTrue(sessions.rotate(pair.refresh().getValue()).isEmpty());
    }

    @Test void rollbackDoesNotPublish() throws Exception {
        int before = db.queryForObject("select count(*) from outbox",Integer.class);
        var template = new org.springframework.transaction.support.TransactionTemplate(
                context.getBean(org.springframework.transaction.PlatformTransactionManager.class));
        add(name);
        template.executeWithoutResult(tx -> {
            orders.placeOrder(email(),"COD",new OrderRequestDTO(address),"rollback");
            tx.setRollbackOnly();
        });
        assertEquals(before,db.queryForObject("select count(*) from outbox",Integer.class));
        assertEquals(1,stock());
    }


    @Test void exhaustedPaymentPollsRequireReviewWithoutRestocking() throws Exception {
        var order = pending();
        String linkId = order.payment().linkId();
        when(links.fetch(linkId)).thenThrow(new APIException("Unavailable"));
        for (int i=0;i<7;i++) {
            db.update("update payment_intent set due=0 where order_id=?",order.orderId());
            coordinator.reconcileDue();
        }
        verify(links,times(6)).fetch(linkId);
        assertEquals("MANUAL",db.queryForObject("select state from payment_intent where order_id=?",String.class,order.orderId()));
        mvc.perform(get("/api/admin/reconciliation?after="+(order.orderId()-1)).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].orderId").value(order.orderId()))
                .andExpect(jsonPath("$[0].intentState").value("MANUAL"));
        assertEquals(0,stock());
    }

    @Test void customerCancelsOnlyAfterProviderAcknowledgement() throws Exception {
        var order = pending();
        String ref = reference();
        String path = "/orders/"+order.orderId()+"/cancel";
        when(links.cancel(order.payment().linkId())).thenReturn(link("different","cancelled",0),link(ref,"cancelled",0));
        postAs(name,path,"",400);
        assertEquals(0,stock());
        postAs(name,path,"",200);
        orders.webhook(order.payment().linkId());
        assertEquals(1,stock());
    }

    @Test void failedRefundRemainsRecordedAndCannotBeResubmitted() throws Exception {
        var order = pending();
        String payment = "pay_fail"+product;
        var paid = new PaymentLinks.Link(order.payment().linkId(),"https://example.org",reference(),"INR",
                17999,17999,"paid",List.of(new PaymentLinks.Settlement(payment,17999,"captured")));
        when(links.fetch(order.payment().linkId())).thenReturn(paid);
        orders.webhook(order.payment().linkId());
        String path = "/orders/"+order.orderId()+"/cancel";
        postAs(name,path,"",200);
        String receipt = db.queryForObject("select receipt from refund_request where order_id=?",String.class,order.orderId());
        when(links.refund(payment,receipt,17999,true)).thenReturn(
                new PaymentLinks.Refund("rfnd_fail"+product,payment,"INR",17999,"failed",receipt));
        refunds.process();
        postAs(name,path,"",200);
        refunds.process();
        verify(links,times(1)).refund(payment,receipt,17999,true);
        assertEquals("REFUND_FAILED",orders.history(email()).get(0).payment().status());
        assertEquals(1,stock());
    }

}
