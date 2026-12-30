package com.springBoot.ecommerce.service;

import com.springBoot.ecommerce.Exceptions.APIException;
import com.springBoot.ecommerce.Exceptions.ResourceNotFoundException;
import com.springBoot.ecommerce.Repository.CategoryRepository;
import com.springBoot.ecommerce.model.Category;
import com.springBoot.ecommerce.payload.CategoryDTO;
import com.springBoot.ecommerce.payload.CategoryResponse;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@org.springframework.transaction.annotation.Transactional
public class CategoryServiceImple implements CategoryService{

    private CategoryRepository categoryRepository;
    CategoryServiceImple(CategoryRepository categoryRepository){
        this.categoryRepository = categoryRepository;
    }
    @Autowired
    private ModelMapper modelMapper;

    @Override
    @org.springframework.cache.annotation.Cacheable("getAllCategories")
    public CategoryResponse getAllCategories(Integer pageNumber , Integer pageSize,String sortBy,String sortOrder){
        if (pageNumber < 0 || pageSize < 1 || pageSize > 100 || (long)pageNumber * pageSize > Integer.MAX_VALUE
                || !(sortOrder.equalsIgnoreCase("asc") || sortOrder.equalsIgnoreCase("desc")) || !java.util.Set.of("categoryId","categoryName").contains(sortBy))
            throw new APIException("Invalid pagination or sort field");
        Sort sortByAndOrder = sortOrder.equalsIgnoreCase("asc")
                ? Sort.by(sortBy).ascending()
                : Sort.by(sortBy).descending();
        Pageable pageDetails = PageRequest.of(pageNumber,pageSize,sortByAndOrder);
        Page<Category> categoryPage = categoryRepository.findAll(pageDetails);
        List<Category> categories = categoryPage.getContent();
        if(categories.isEmpty()){
            throw new APIException("No category created till now.");
        }
        List<CategoryDTO> categoryDTOS = categories.stream()
                .map(category -> modelMapper.map(category, CategoryDTO.class))
                .toList();
        CategoryResponse categoryResponse = new CategoryResponse();
        categoryResponse.setContent(categoryDTOS);
        categoryResponse.setPageNumber(categoryPage.getNumber());
        categoryResponse.setPageSize(categoryPage.getSize());
        categoryResponse.setTotalpages(categoryPage.getTotalPages());
        categoryResponse.setTotalElements(categoryPage.getTotalElements());
        categoryResponse.setLastPage(categoryPage.isLast());
        return categoryResponse;
    }

     @Override
     @com.springBoot.ecommerce.catalog.CatalogWrite
    public CategoryDTO createCategory(CategoryDTO categoryDTO){
        Category category = modelMapper.map(categoryDTO,Category.class);
        category.setCategoryId(null);
        Category savedCategoryFromDB = categoryRepository.findByCategoryName(category.getCategoryName());
        if(savedCategoryFromDB !=null){
            throw new APIException("Category with the name "+ category.getCategoryName()+"already exists!!");
        }
     Category savedCategory = categoryRepository.save(category);

        return modelMapper.map(savedCategory, CategoryDTO.class);

     }

    @Override
    @com.springBoot.ecommerce.catalog.CatalogWrite
    public CategoryDTO deleteCategory(Long categoryId){

        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("category","categoryId",categoryId));

        CategoryDTO categoryDTO = modelMapper.map(category,CategoryDTO.class);

        categoryRepository.delete(category);
         return categoryDTO;
    }

    @Override
    @com.springBoot.ecommerce.catalog.CatalogWrite
    public CategoryDTO updateCategory(CategoryDTO categoryDTO,Long categoryId) {
        Category savedCategory = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("category","categoryId",categoryId));
        savedCategory.setCategoryName(categoryDTO.getCategoryName());
        categoryRepository.save(savedCategory);
        return modelMapper.map(savedCategory,CategoryDTO.class);

    }
}
