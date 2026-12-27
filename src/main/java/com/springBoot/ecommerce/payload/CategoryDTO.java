package com.springBoot.ecommerce.payload;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CategoryDTO {
    private Long categoryId;
    @jakarta.validation.constraints.NotBlank
    @jakarta.validation.constraints.Size(min=5,max=255)
    private String categoryName;
}
