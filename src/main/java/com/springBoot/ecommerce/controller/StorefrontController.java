package com.springBoot.ecommerce.controller;

import com.springBoot.ecommerce.util.AuthUtil;
import java.math.BigDecimal;
import java.nio.file.*;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class StorefrontController {
    private final JdbcTemplate db;
    private final AuthUtil auth;
    @Value("${project.image}") private String directory;

    @GetMapping("/public/images/{name}")
    public ResponseEntity<byte[]> image(@PathVariable String name) throws java.io.IOException {
        if (!name.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.(png|jpg)")
                || db.queryForObject("select count(*) from products where image=?",Integer.class,name)==0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Path path=Path.of(directory,name);
        if (!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok().contentType(name.endsWith(".png")?MediaType.IMAGE_PNG:MediaType.IMAGE_JPEG)
                .body(Files.readAllBytes(path));
    }

    private boolean admin(Authentication actor) {
        var roles=actor.getAuthorities().stream().map(a->a.getAuthority()).toList();
        if (roles.contains("ROLE_ADMIN")) return true;
        if (!roles.contains("ROLE_SELLER")) throw new AccessDeniedException("Staff only");
        return false;
    }

    public record Listing(long productId,String productName,String description,String image,int quantity,
                          BigDecimal price,BigDecimal discount,BigDecimal specialPrice) {}
    @GetMapping("/workspace/products")
    public List<Listing> products(Authentication actor,@RequestParam(defaultValue="0") long after) {
        boolean all=admin(actor);
        return db.query("""
                select product_id,product_name,description,image,quantity,price,discount,special_price
                from products where product_id>? and (?=true or seller_id=?) order by product_id limit 50
                """,(r,n)->new Listing(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getInt(5),
                r.getBigDecimal(6),r.getBigDecimal(7),r.getBigDecimal(8)),after,all,auth.loggedInUserId());
    }

    public record Line(String name,int units) {}
    public record Dispatch(long id,String status,String payment,String method,BigDecimal total,String address,List<Line> items) {}
    @GetMapping("/workspace/orders")
    public List<Dispatch> orders(Authentication actor,@RequestParam(defaultValue="0") long before) {
        boolean all=admin(actor);
        var page=db.query("""
                select o.order_id,o.order_status,p.pg_status,p.payment_method,o.total_amount,o.delivery_address
                from orders o join payments p on p.payment_id=o.payment_id
                where (?=0 or o.order_id<?) and (?=true or (
                  o.order_status in ('CONFIRMED','PROCESSING','SHIPPED','OUT_FOR_DELIVERY','DELIVERED')
                  and exists(select 1 from order_items i where i.order_id=o.order_id)
                  and not exists(select 1 from order_items i where i.order_id=o.order_id and
                    (i.seller_verified is not true or i.seller_snapshot is null or i.seller_snapshot<>?))))
                order by o.order_id desc limit 50
                """,(r,n)->new Dispatch(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),
                r.getBigDecimal(5),all||!"DELIVERED".equals(r.getString(2))?r.getString(6):null,new java.util.ArrayList<Line>()),
                before,before,all,auth.loggedInUserId());
        if (!page.isEmpty()) {
            var authorized=page.stream().collect(java.util.stream.Collectors.toMap(Dispatch::id,Dispatch::items));
            var params=String.join(",",java.util.Collections.nCopies(page.size(),"?"));
            db.query("select order_id,product_name,quantity from order_items where order_id in ("+params+") order by order_item_id",
                    (org.springframework.jdbc.core.RowCallbackHandler) row -> {
                        authorized.get(row.getLong(1)).add(new Line(row.getString(2),row.getInt(3)));
                    },authorized.keySet().toArray());
        }
        return page;
    }

    public record Comment(long id,long productId,String name,int rating,String comment,boolean visible) {}
    @GetMapping("/admin/reviews")
    public List<Comment> moderation(@RequestParam(defaultValue="0") long after) { return reviews(true,after); }
    @GetMapping("/reviews/mine")
    public List<Comment> mine(@RequestParam(defaultValue="0") long after) { return reviews(false,after); }
    private List<Comment> reviews(boolean all,long after) {
        return db.query("""
                select r.review_id,p.product_id,p.product_name,r.rating,r.comment_text,r.visible
                from product_review r join products p on p.product_id=r.product_id
                where r.review_id>? and (?=true or r.user_id=?) order by r.review_id limit 50
                """,(r,n)->new Comment(r.getLong(1),r.getLong(2),r.getString(3),r.getInt(4),r.getString(5),
                r.getBoolean(6)),after,all,auth.loggedInUserId());
    }
}
