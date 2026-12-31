package com.springBoot.ecommerce.controller;

import com.springBoot.ecommerce.Exceptions.APIException;
import com.springBoot.ecommerce.util.AuthUtil;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Transactional
public class FeedbackController {
    private final AuthUtil auth;
    private final JdbcTemplate db;
    public record Rating(@Min(1) @Max(5) int rating, @NotBlank @Size(max=1000) String comment) {}
    public record Review(long id, int rating, String comment) {}
    public record Reviews(BigDecimal average, List<Review> items) {}
    public record Saved(long productId, String productName, BigDecimal price) {}

    private void requireChange(int count) {
        if (count != 1) throw new APIException("Item unavailable");
    }

    private long lockOwner() {
        return db.queryForObject("select user_id from users where user_id=? for update",Long.class,auth.loggedInUserId());
    }

    @PostMapping("/wishlist/{product}")
    public void save(@PathVariable long product) {
        long owner = lockOwner();
        if (db.queryForObject("select count(*) from wishlist where user_id=? and product_id=?",Integer.class,owner,product)>0) return;
        requireChange(db.update("insert into wishlist(user_id,product_id) select ?,product_id from products where product_id=?",owner,product));
    }

    @DeleteMapping("/wishlist/{product}")
    public void remove(@PathVariable long product) {
        requireChange(db.update("delete from wishlist where user_id=? and product_id=?",auth.loggedInUserId(),product));
    }

    @GetMapping("/wishlist")
    public List<Saved> saved(@RequestParam(defaultValue="0") long after) {
        return db.query("""
                select p.product_id,p.product_name,p.special_price from wishlist w join products p on p.product_id=w.product_id
                where w.user_id=? and p.product_id>? order by p.product_id limit 50
                """,(r,n)->new Saved(r.getLong(1),r.getString(2),r.getBigDecimal(3)),auth.loggedInUserId(),after);
    }

    @PostMapping("/reviews/{product}")
    public void create(@PathVariable long product,@Valid @RequestBody Rating input) {
        long owner = lockOwner();
        if (db.queryForObject("""
                select count(*) from orders o join order_items i on i.order_id=o.order_id
                where o.email=? and i.product_id=? and o.order_status='DELIVERED'
                """,Integer.class,auth.loggedInEmail(),product)==0) throw new APIException("Delivered purchase required");
        if (db.queryForObject("select count(*) from product_review where user_id=? and product_id=?",Integer.class,owner,product)>0)
            throw new APIException("Already reviewed");
        db.update("insert into product_review(user_id,product_id,rating,comment_text) values(?,?,?,?)",owner,product,input.rating(),input.comment());
    }

    @PutMapping("/reviews/{id}")
    public void edit(@PathVariable long id,@Valid @RequestBody Rating input) {
        requireChange(db.update("update product_review set rating=?,comment_text=? where review_id=? and user_id=?",
                input.rating(),input.comment(),id,auth.loggedInUserId()));
    }

    @DeleteMapping("/reviews/{id}")
    public void delete(@PathVariable long id) {
        requireChange(db.update("delete from product_review where review_id=? and user_id=?",id,auth.loggedInUserId()));
    }

    @PutMapping("/admin/reviews/{id}")
    public void moderate(@PathVariable long id,@RequestParam boolean visible) {
        requireChange(db.update("update product_review set visible=? where review_id=?",visible,id));
    }

    @GetMapping("/public/products/{product}/reviews")
    public Reviews list(@PathVariable long product,@RequestParam(defaultValue="0") long after) {
        return new Reviews(db.queryForObject("select avg(cast(rating as decimal(6,2))) from product_review where product_id=? and visible=true",
                BigDecimal.class,product),db.query("""
                select review_id,rating,comment_text from product_review where product_id=? and visible=true
                and review_id>? order by review_id limit 50
                """,(r,n)->new Review(r.getLong(1),r.getInt(2),r.getString(3)),product,after));
    }
}
