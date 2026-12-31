package com.springBoot.ecommerce.controller;

import com.springBoot.ecommerce.Exceptions.APIException;
import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class AnalyticsController {
    private final JdbcTemplate db;

    @GetMapping("/api/admin/analytics")
    @Transactional(readOnly=true)
    public Map<String,Object> report(@RequestParam LocalDate from,@RequestParam LocalDate to,
                                     @RequestParam(defaultValue="5") int lowStock) {
        if (from.isAfter(to) || lowStock<0 || to.toEpochDay()-from.toEpochDay()>365)
            throw new APIException("Choose up to 366 days and a nonnegative threshold");
        Object[] range={from,to};
        var result=new LinkedHashMap<String,Object>();
        result.put("customers",countRole("ROLE_USER"));
        result.put("sellers",countRole("ROLE_SELLER"));
        result.put("products",db.queryForObject("select count(*) from products",Long.class));
        result.put("orders",db.queryForObject("select count(*) from orders where order_date between ? and ?",Long.class,range));
        result.put("cancellations",db.queryForObject("select count(*) from orders where order_status='CANCELLED' and order_date between ? and ?",Long.class,range));
        result.put("statuses",db.queryForList("""
                select order_status,count(*) as orders_count from orders where order_date between ? and ?
                group by order_status order by order_status
                """,range));
        result.put("lowStock",db.queryForList("""
                select product_id,product_name,quantity from products where quantity<=? order by quantity,product_id limit 100
                """,lowStock));
        result.put("bestSellers",db.queryForList("""
                select i.product_id,sum(i.quantity) as units from order_items i join orders o on o.order_id=i.order_id
                where o.order_date between ? and ? and o.order_status='DELIVERED'
                group by i.product_id order by units desc,i.product_id limit 10
                """,range));
        result.put("daily",db.queryForList("""
                select o.order_date,count(*) as order_count,
                  sum(case when o.order_status='DELIVERED' then o.total_amount else 0 end) as delivered_sales,
                  sum(case when p.pg_status in ('PAID','REFUNDED','REFUND_REVIEW','REFUND_PENDING','REFUND_FAILED')
                    then o.total_amount else 0 end)
                  - sum(case when f.state='COMPLETED' then f.amount else 0 end)
                  - sum(coalesce(rr.refunded,0)) as net_collected
                from orders o join payments p on p.payment_id=o.payment_id
                left join refund_request f on f.order_id=o.order_id
                left join (select r.order_id,sum(t.amount) as refunded from merchandise_return r
                    join return_refund t on t.return_id=r.return_id where t.state='COMPLETED' group by r.order_id) rr
                    on rr.order_id=o.order_id
                where o.order_date between ? and ? group by o.order_date order by o.order_date
                """,range));
        result.put("returns",db.queryForList("""
                select r.state,count(*) as requests,sum(r.units) as units from merchandise_return r
                join orders o on o.order_id=r.order_id where o.order_date between ? and ? group by r.state
                """,range));
        result.put("refunds",db.queryForList("""
                select x.state,count(*) as requests,sum(x.amount) as amount from (
                    select order_id,state,amount from refund_request union all
                    select r.order_id,f.state,f.amount from merchandise_return r join return_refund f on f.return_id=r.return_id
                ) x join orders o on o.order_id=x.order_id where o.order_date between ? and ? group by x.state
                """,range));
        return result;
    }

    private long countRole(String role) {
        return db.queryForObject("select count(*) from user_role u join roles r on u.role_id=r.role_id where r.role_name=?",Long.class,role);
    }
}
