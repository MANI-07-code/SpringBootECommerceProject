package com.springBoot.ecommerce.controller;

import com.springBoot.ecommerce.service.Coupons;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/coupons")
@RequiredArgsConstructor
public class CouponController {
    private final Coupons coupons;

    @PostMapping
    public void create(@Valid @RequestBody Coupons.Offer offer) { coupons.create(offer); }

    @GetMapping
    public List<Coupons.Listing> list(@RequestParam(defaultValue="") String after) { return coupons.list(after); }

    @PutMapping("/{code}")
    public void toggle(@PathVariable String code,@RequestParam boolean active) { coupons.toggle(code,active); }
}
