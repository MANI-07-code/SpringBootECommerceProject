package com.springBoot.ecommerce.controller;

import com.springBoot.ecommerce.service.Returns;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class ReturnsController {
    private final Returns returns;

    @PostMapping("/api/orders/{id}/returns")
    public Returns.Case request(@PathVariable long id,@RequestHeader("Idempotency-Key") String key,
                                @RequestBody @Valid Returns.Request request) {
        return returns.request(id,key,request);
    }

    @GetMapping("/api/orders/{id}/returns")
    public List<Returns.Case> mine(@PathVariable long id) { return returns.list(id,false); }

    @GetMapping("/api/admin/orders/{id}/returns")
    public List<Returns.Case> review(@PathVariable long id) { return returns.list(id,true); }

    @PostMapping("/api/admin/orders/{id}/returns/{rid}/{target}")
    public Returns.Case decide(@PathVariable long id,@PathVariable long rid,@PathVariable String target,
                                @RequestParam(defaultValue="false") boolean restock) {
        return returns.decide(id,rid,target,restock);
    }
}
