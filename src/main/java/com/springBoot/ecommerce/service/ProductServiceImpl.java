package com.springBoot.ecommerce.service;

import com.springBoot.ecommerce.Exceptions.APIException;
import com.springBoot.ecommerce.Exceptions.ResourceNotFoundException;
import com.springBoot.ecommerce.Repository.CategoryRepository;
import com.springBoot.ecommerce.Repository.ProductRepository;
import com.springBoot.ecommerce.model.Cart;
import com.springBoot.ecommerce.model.Category;
import com.springBoot.ecommerce.model.Product;
import com.springBoot.ecommerce.payload.ProductDTO;
import com.springBoot.ecommerce.payload.ProductResponse;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@Service
@org.springframework.transaction.annotation.Transactional
public class ProductServiceImpl implements ProductService{

    @Autowired
    private com.springBoot.ecommerce.util.AuthUtil auth;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private CategoryRepository categoryRepository;
    @Autowired
    private ModelMapper modelMapper;

    @Autowired
    private FileService fileService;

    @Value("${project.image}")
    private String path;

    @Override
    @com.springBoot.ecommerce.catalog.CatalogWrite
    public ProductDTO addProduct(Long categoryId, ProductDTO productDTO) {

        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category", "categoryId", categoryId));

        boolean isProductNotPresent = true;
        List<Product> products = category.getProducts();
        for (Product product : products) {
            if (product.getProductName().equals(productDTO.getProductName())) {
                isProductNotPresent = false;
                break;
            }
        }

        if (isProductNotPresent) {
            Product product = modelMapper.map(productDTO, Product.class);
            product.setProductId(null);
            product.setUser(auth.loggedInUser());
            product.setCategory(category);
            product.setImage("default.png");
            price(product);
            Product savedProduct = productRepository.save(product);
            return modelMapper.map(savedProduct, ProductDTO.class);
        }
        else{
            throw new APIException("Product already exists!!");
        }
    }

    @Override
    @org.springframework.cache.annotation.Cacheable("getAllProducts")
    public ProductResponse getAllProducts(Integer pageNumber, Integer pageSize, String sortBy, String sortOrder){

        if (pageNumber < 0 || pageSize < 1 || pageSize > 100 || !java.util.Set.of("productId","productName","price","specialPrice","quantity","discount").contains(sortBy))
            throw new APIException("Invalid pagination or sort field");
        Sort sortByAndOrder = sortOrder.equalsIgnoreCase("asc")
                ? Sort.by(sortBy).ascending()
                : Sort.by(sortBy).descending();
        Pageable pageDetails = PageRequest.of(pageNumber,pageSize,sortByAndOrder);
        Page<Product> pageProducts = productRepository.findAll(pageDetails);

        List<Product> products = pageProducts.getContent();

        if(products.isEmpty()){
            throw new APIException("No products created till now");
        }
        List<ProductDTO> productDTOS = products.stream()
                .map(product ->modelMapper.map(product,ProductDTO.class))
                .toList();
        ProductResponse productResponse = new ProductResponse();
        productResponse.setContent(productDTOS);
        productResponse.setPageNumber(pageProducts.getNumber());
        productResponse.setPageSize(pageProducts.getSize());
        productResponse.setTotalElements(pageProducts.getTotalElements());
        productResponse.setTotalPages(pageProducts.getTotalPages());
        productResponse.setLastPage(pageProducts.isLast());
        return productResponse;
    }

    @Override
    @org.springframework.cache.annotation.Cacheable("getProductsByCategory")
    public ProductResponse getProductsByCategory(Long categoryId,Integer pageNumber, Integer pageSize, String sortBy, String sortOrder){

        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category","categoryId",categoryId));

        if (pageNumber < 0 || pageSize < 1 || pageSize > 100 || !java.util.Set.of("productId","productName","price","specialPrice","quantity","discount").contains(sortBy))
            throw new APIException("Invalid pagination or sort field");
        Sort sortByAndOrder = sortOrder.equalsIgnoreCase("asc")
                ? Sort.by(sortBy).ascending()
                : Sort.by(sortBy).descending();
        Pageable pageDetails = PageRequest.of(pageNumber,pageSize,sortByAndOrder);
        Page<Product> pageProducts = productRepository.findByCategory(category,pageDetails);

        List<Product> productList = pageProducts.getContent();

        if(productList.isEmpty()){
            throw new APIException("No products on this categoryName : "+category.getCategoryName());
        }

        List<ProductDTO> productDTOS = productList.stream()
                .map(product -> modelMapper.map(product,ProductDTO.class))
                .toList();
        ProductResponse productResponse = new ProductResponse();
        productResponse.setContent(productDTOS);
        productResponse.setPageNumber(pageProducts.getNumber());
        productResponse.setPageSize(pageProducts.getSize());
        productResponse.setTotalElements(pageProducts.getTotalElements());
        productResponse.setTotalPages(pageProducts.getTotalPages());
        productResponse.setLastPage(pageProducts.isLast());
        return productResponse;
    }

    @Override
    @org.springframework.cache.annotation.Cacheable("getProductsByKeyword")
    public ProductResponse getProductsByKeyword(String keyword,Integer pageNumber, Integer pageSize, String sortBy, String sortOrder) {
        if (pageNumber < 0 || pageSize < 1 || pageSize > 100 || !java.util.Set.of("productId","productName","price","specialPrice","quantity","discount").contains(sortBy))
            throw new APIException("Invalid pagination or sort field");
        Sort sortByAndOrder = sortOrder.equalsIgnoreCase("asc")
                ? Sort.by(sortBy).ascending()
                : Sort.by(sortBy).descending();
        Pageable pageDetails = PageRequest.of(pageNumber,pageSize,sortByAndOrder);
        Page<Product> pageProducts = productRepository.findByProductNameLikeIgnoreCase("%"+keyword+"%",pageDetails);

        List<Product> productList = pageProducts.getContent();
        if(productList.isEmpty()){
            throw new APIException("No products found with keyword "+ keyword);
        }

        List<ProductDTO> productDTOS = productList.stream()
                .map(product -> modelMapper.map(product,ProductDTO.class))
                .toList();
        ProductResponse productResponse = new ProductResponse();
        productResponse.setContent(productDTOS);
        productResponse.setPageNumber(pageProducts.getNumber());
        productResponse.setPageSize(pageProducts.getSize());
        productResponse.setTotalElements(pageProducts.getTotalElements());
        productResponse.setTotalPages(pageProducts.getTotalPages());
        productResponse.setLastPage(pageProducts.isLast());
        return productResponse;
    }

    @Override
    @com.springBoot.ecommerce.catalog.CatalogWrite
    public ProductDTO updateProduct(ProductDTO productDTO, Long productId) {

        Product savedProduct = productRepository.findLockedByProductId(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product","productId",productId));
        authorize(savedProduct);
        Product product = modelMapper.map(productDTO,Product.class);
        savedProduct.setProductName(product.getProductName());
        savedProduct.setDescription(product.getDescription());
        savedProduct.setQuantity(product.getQuantity());
        savedProduct.setDiscount(product.getDiscount());
        savedProduct.setPrice(product.getPrice());
        price(savedProduct);

        productRepository.save(savedProduct);
        return modelMapper.map(savedProduct,ProductDTO.class);
    }

    @Override
    @com.springBoot.ecommerce.catalog.CatalogWrite
    public ProductDTO deleteProduct(Long productId) {
        Product product = productRepository.findLockedByProductId(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product","productId",productId));
        authorize(product);
        productRepository.delete(product);
        return modelMapper.map(product,ProductDTO.class);
    }

    @Override
    @com.springBoot.ecommerce.catalog.CatalogWrite
    public ProductDTO updateProductImage(Long productId, MultipartFile image) throws IOException {
        Product product = productRepository.findLockedByProductId(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product","ProductId",productId));
        authorize(product);
        String fileName = fileService.uploadImage(path,image);

        product.setImage(fileName);
        Product updatedProduct = productRepository.save(product);
        return modelMapper.map(updatedProduct,ProductDTO.class);
    }

    private void authorize(Product product) {
        var actor = auth.loggedInUser();
        if (actor.getRoles().stream().anyMatch(r -> r.getRoleName().name().equals("ROLE_ADMIN"))) return;
        if (product.getUser() == null || !product.getUser().getUserId().equals(actor.getUserId()))
            throw new org.springframework.security.access.AccessDeniedException("Product belongs to another seller");
    }

    private void price(Product product) {
        var price = product.getPrice();
        var discount = product.getDiscount();
        if (price == null || price.signum() <= 0 || price.scale() > 2
                || discount == null || discount.signum() < 0 || discount.scale() > 2
                || discount.compareTo(java.math.BigDecimal.valueOf(100)) >= 0
                || product.getQuantity() == null || product.getQuantity() < 0) {
            throw new APIException("Check price, discount (0 to below 100) and stock");
        }
        var net = price.subtract(price.multiply(discount).movePointLeft(2))
                .setScale(2, java.math.RoundingMode.HALF_UP);
        if (net.signum() <= 0) throw new APIException("Price rounds to zero");
        product.setSpecialPrice(net);
    }

    @org.springframework.cache.annotation.Cacheable("product")
    public ProductDTO detail(Long id) {
        return modelMapper.map(productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product","productId",id)),ProductDTO.class);
    }
}
