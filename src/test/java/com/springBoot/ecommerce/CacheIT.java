package com.springBoot.ecommerce;

import com.springBoot.ecommerce.Repository.*;
import com.springBoot.ecommerce.service.*;
import com.springBoot.ecommerce.payload.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(properties={"shop.redis=true","spring.data.redis.port=${SHOP_REDIS_PORT:16391}","spring.data.redis.database=12","spring.data.redis.host=127.0.0.1"})
@ActiveProfiles("test")
class CacheIT extends IsolatedDatabase {
    @Autowired CategoryService categories;
    @MockitoSpyBean CategoryRepository repository;
    @Autowired org.springframework.data.redis.core.StringRedisTemplate redis;

    @Test void hitAndEviction() {
        var input = new CategoryDTO();
        input.setCategoryName("before"+System.nanoTime());
        var saved = categories.createCategory(input);
        categories.getAllCategories(0,10,"categoryId","asc");
        categories.getAllCategories(0,10,"categoryId","asc");
        verify(repository,times(1)).findAll(any(org.springframework.data.domain.Pageable.class));
        assertFalse(redis.keys("shop:v1:getAllCategories*").isEmpty());
        input.setCategoryName("after"+System.nanoTime());
        categories.updateCategory(input,saved.getCategoryId());
        org.awaitility.Awaitility.await().atMost(java.time.Duration.ofSeconds(3))
                .until(() -> redis.keys("shop:v1:getAllCategories*").isEmpty());
        categories.getAllCategories(0,10,"categoryId","asc");
        verify(repository,times(2)).findAll(any(org.springframework.data.domain.Pageable.class));
    }

    @Autowired com.springBoot.ecommerce.security.Sessions sessions;
    @Autowired com.springBoot.ecommerce.security.JwtUtils jwt;
    @Autowired org.springframework.transaction.PlatformTransactionManager manager;

    @Test void revocationUsesRedisAndSurvivesEviction() {
        var cookies = sessions.login("cached");
        String sid = jwt.claims(cookies.access().getValue()).sessionId();
        assertTrue(sessions.active("cached",sid));
        sessions.logout(cookies.refresh().getValue(),sid);
        String key = "shop:revoked:"+sid;
        assertTrue(redis.hasKey(key));
        assertTrue(redis.getExpire(key)>0);
        redis.delete(key);
        assertFalse(sessions.active("cached",sid));
    }

    @Test void rolledBackEditKeepsPreviousCache() {
        var category = new CategoryDTO();
        category.setCategoryName("keep"+System.nanoTime());
        var saved = categories.createCategory(category);
        categories.getAllCategories(0,10,"categoryId","asc");
        new org.springframework.transaction.support.TransactionTemplate(manager).executeWithoutResult(tx -> {
            category.setCategoryName("rollback"+System.nanoTime());
            categories.updateCategory(category,saved.getCategoryId());
            tx.setRollbackOnly();
        });
        assertFalse(redis.keys("shop:v1:getAllCategories*").isEmpty());
        categories.getAllCategories(0,10,"categoryId","asc");
        verify(repository,times(1)).findAll(any(org.springframework.data.domain.Pageable.class));
    }

}
