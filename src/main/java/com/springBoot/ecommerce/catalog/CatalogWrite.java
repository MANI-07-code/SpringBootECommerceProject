package com.springBoot.ecommerce.catalog;

import java.lang.annotation.*;
import org.springframework.cache.annotation.CacheEvict;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@CacheEvict(cacheNames={"product","getAllProducts","getProductsByCategory","getProductsByKeyword","getAllCategories"}, allEntries=true)
public @interface CatalogWrite {}
