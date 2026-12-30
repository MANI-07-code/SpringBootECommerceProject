package com.springBoot.ecommerce;

import com.springBoot.ecommerce.service.CategoryService;
import com.springBoot.ecommerce.payload.CategoryDTO;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.beans.factory.annotation.Autowired;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties={"shop.redis=true","spring.data.redis.port=1","spring.data.redis.host=127.0.0.1"})
@ActiveProfiles("test")
class CacheOutageTests extends IsolatedDatabase {
    @Autowired CategoryService categories;
    @Test void readsFromSqlDuringOutage() {
        var category = new CategoryDTO();
        category.setCategoryName("outage"+System.nanoTime());
        categories.createCategory(category);
        assertFalse(categories.getAllCategories(0,10,"categoryId","asc").getContent().isEmpty());
    }
}
