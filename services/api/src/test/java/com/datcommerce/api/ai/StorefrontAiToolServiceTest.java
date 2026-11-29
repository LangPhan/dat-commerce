package com.datcommerce.api.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.datcommerce.api.cart.CartService;
import com.datcommerce.api.catalog.CatalogAdminService;
import com.datcommerce.api.catalog.CatalogDtos;
import com.datcommerce.api.catalog.CatalogStoreService;
import com.datcommerce.api.catalog.CategoryRepository;
import com.datcommerce.api.catalog.ProductEntity;
import com.datcommerce.api.catalog.ProductRepository;
import com.datcommerce.api.common.security.AuthenticatedUser;
import com.datcommerce.api.promotion.PromotionRepository;
import com.datcommerce.api.store.StoreEntity;
import com.datcommerce.api.store.StoreRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StorefrontAiToolServiceTest {

    private UUID storeId;
    private AuthenticatedUser customer;
    private ObjectMapper objectMapper;
    private CatalogStoreService catalogStoreService;
    private StorefrontAiToolService toolService;

    @BeforeEach
    void setUp() {
        storeId = UUID.randomUUID();
        customer = new AuthenticatedUser(
                UUID.randomUUID(),
                storeId,
                "buyer@datcommerce.local",
                "Minh Tran",
                List.of(),
                List.of()
        );
        objectMapper = new ObjectMapper();

        StoreRepository storeRepository = mock(StoreRepository.class);
        ProductRepository productRepository = mock(ProductRepository.class);
        CategoryRepository categoryRepository = mock(CategoryRepository.class);
        CatalogAdminService catalogAdminService = mock(CatalogAdminService.class);
        CartService cartService = mock(CartService.class);
        PromotionRepository promotionRepository = mock(PromotionRepository.class);

        StoreEntity store = new StoreEntity();
        store.setId(storeId);
        store.setCode("terrain-supply");
        when(storeRepository.findByCode("terrain-supply")).thenReturn(Optional.of(store));

        UUID catLaptopsId = UUID.randomUUID();
        UUID catPhonesId = UUID.randomUUID();
        UUID catFootwearId = UUID.randomUUID();
        UUID catRunningId = UUID.randomUUID();
        UUID catAudioId = UUID.randomUUID();

        List<CatalogDtos.CategoryDto> categories = List.of(
                new CatalogDtos.CategoryDto(catLaptopsId, null, "laptops", "Laptops", "", null, null, null, 2L, Instant.now()),
                new CatalogDtos.CategoryDto(catPhonesId, null, "phones", "Phones", "", null, null, null, 2L, Instant.now()),
                new CatalogDtos.CategoryDto(catFootwearId, null, "footwear", "Footwear", "", null, null, null, 1L, Instant.now()),
                new CatalogDtos.CategoryDto(catRunningId, null, "running-shoes", "Running Shoes", "", null, null, null, 1L, Instant.now()),
                new CatalogDtos.CategoryDto(catAudioId, null, "audio", "Audio & Headphones", "", null, null, null, 1L, Instant.now())
        );
        when(catalogAdminService.listCategories(storeId)).thenReturn(categories);

        CatalogDtos.ProductDto frameworkLaptop = product(
                "laptop-bulk-020-framework",
                "Framework Creator Edition 16 S20",
                "Framework",
                "Laptop",
                "laptop",
                "16.0-inch CNC aluminum mobile workstation with NVMe PCIe storage.",
                new BigDecimal("2299.00"),
                List.of(new CatalogDtos.CategoryRefDto(catLaptopsId, "laptops", "Laptops")),
                List.of(attr("ram_gb", "RAM", "32 GB"), attr("cpu", "CPU", "Core Ultra 9 285H")),
                "DC-LP-020-A",
                "32GB / 1024GB"
        );
        CatalogDtos.ProductDto formaBookAir = product(
                "formabook-air-15",
                "FormaBook Air 15",
                "Forma",
                "Laptop",
                "laptop",
                "Ultra-thin 15-inch productivity machine with all-day battery.",
                new BigDecimal("1299.00"),
                List.of(new CatalogDtos.CategoryRefDto(catLaptopsId, "laptops", "Laptops")),
                List.of(attr("ram_gb", "RAM", "16 GB"), attr("cpu", "CPU", "Core Ultra 5")),
                "DC-FB-AIR-15",
                "16GB / 512GB"
        );
        CatalogDtos.ProductDto onePlusPhone = product(
                "phone-bulk-020-oneplus",
                "OnePlus 16 Field Edition #20",
                "OnePlus",
                "Phone",
                "phone",
                "5G rugged flagship with OLED display.",
                new BigDecimal("759.00"),
                List.of(new CatalogDtos.CategoryRefDto(catPhonesId, "phones", "Phones")),
                List.of(attr("storage_gb", "Storage", "256 GB")),
                "DC-PH-020",
                "256GB / Black"
        );
        CatalogDtos.ProductDto fairphone = product(
                "phone-bulk-019-fairphone",
                "Fairphone 15 Field Edition #19",
                "Fairphone",
                "Phone",
                "phone",
                "Modular 5G handset built for longevity.",
                new BigDecimal("649.00"),
                List.of(new CatalogDtos.CategoryRefDto(catPhonesId, "phones", "Phones")),
                List.of(attr("storage_gb", "Storage", "128 GB")),
                "DC-PH-019",
                "128GB / Olive"
        );
        CatalogDtos.ProductDto nikeTrailShoe = product(
                "nike-pegasus-trail-5",
                "Nike Pegasus Trail 5",
                "Nike",
                "Shoes",
                "shoes",
                "Responsive trail and road running shoe with high-traction lug outsole.",
                new BigDecimal("149.00"),
                List.of(
                        new CatalogDtos.CategoryRefDto(catFootwearId, "footwear", "Footwear"),
                        new CatalogDtos.CategoryRefDto(catRunningId, "running-shoes", "Running Shoes")
                ),
                List.of(attr("terrain", "Terrain", "Trail")),
                "DC-SH-005",
                "EU 42 / Moss"
        );
        CatalogDtos.ProductDto sonyHeadphone = product(
                "headphones-001-sony-studio-air-mk1",
                "Sony Studio Air MK1",
                "Sony",
                "Headphones",
                "headphones",
                "Active noise-cancelling studio wireless over-ear headphones.",
                new BigDecimal("299.00"),
                List.of(new CatalogDtos.CategoryRefDto(catAudioId, "audio", "Audio & Headphones")),
                List.of(attr("anc", "ANC", "Yes")),
                "DC-AU-001",
                "Matte Black"
        );

        List<CatalogDtos.ProductDto> allProducts = List.of(
                frameworkLaptop, formaBookAir, onePlusPhone, fairphone, nikeTrailShoe, sonyHeadphone
        );
        when(productRepository.findAllByStoreIdAndStatusOrderByCreatedAtDesc(storeId, "ACTIVE"))
                .thenReturn(List.of(new ProductEntity()));
        when(catalogAdminService.assembleProducts(eq(storeId), any())).thenReturn(allProducts);

        catalogStoreService = new CatalogStoreService(
                storeRepository, productRepository, categoryRepository, catalogAdminService
        );
        toolService = new StorefrontAiToolService(
                catalogStoreService, cartService, promotionRepository, objectMapper
        );
    }

    @Test
    void ignoresZeroMaxPriceAndZeroLimitFromModelToolCall() throws Exception {
        StorefrontAiToolService.TurnSideEffects effects = new StorefrontAiToolService.TurnSideEffects(null);
        String json = toolService.executeTool(
                storeId,
                customer,
                "shop.search_products",
                Map.of(
                        "q", "laptop",
                        "category", "Laptops",
                        "brand", "",
                        "maxPrice", 0,
                        "limit", 0,
                        "sort", "featured"
                ),
                effects
        );

        JsonNode root = objectMapper.readTree(json);
        assertThat(root.path("totalMatches").asInt()).isEqualTo(2);
        assertThat(root.path("products").size()).isEqualTo(2);
        assertThat(effects.recommendedProducts()).hasSize(2);
    }

    @Test
    void resolvesSingularAndAliasCategories() throws Exception {
        StorefrontAiToolService.TurnSideEffects effects = new StorefrontAiToolService.TurnSideEffects(null);
        JsonNode laptopRes = objectMapper.readTree(toolService.executeTool(
                storeId, customer, "shop.search_products",
                Map.of("category", "laptop", "maxPrice", 0), effects
        ));
        assertThat(laptopRes.path("totalMatches").asInt()).isEqualTo(2);

        JsonNode audioRes = objectMapper.readTree(toolService.executeTool(
                storeId, customer, "shop.search_products",
                Map.of("category", "headphones", "maxPrice", 0), effects
        ));
        assertThat(audioRes.path("totalMatches").asInt()).isEqualTo(1);
        assertThat(audioRes.path("products").get(0).path("name").asText()).isEqualTo("Sony Studio Air MK1");

        JsonNode shoeRes = objectMapper.readTree(toolService.executeTool(
                storeId, customer, "shop.search_products",
                Map.of("category", "shoes", "maxPrice", 0), effects
        ));
        assertThat(shoeRes.path("totalMatches").asInt()).isEqualTo(1);
        assertThat(shoeRes.path("products").get(0).path("slug").asText()).isEqualTo("nike-pegasus-trail-5");
    }

    @Test
    void handlesMultiWordAndSynonymQueriesIncludingLivePhoneTrace() throws Exception {
        StorefrontAiToolService.TurnSideEffects effects = new StorefrontAiToolService.TurnSideEffects(null);

        JsonNode phoneRes = objectMapper.readTree(toolService.executeTool(
                storeId, customer, "shop.search_products",
                Map.of("q", "phone smartphone", "category", "phones", "brand", "", "maxPrice", 0, "limit", 8),
                effects
        ));
        assertThat(phoneRes.path("totalMatches").asInt()).isEqualTo(2);

        JsonNode specRes = objectMapper.readTree(toolService.executeTool(
                storeId, customer, "shop.search_products",
                Map.of("q", "framework 32gb", "maxPrice", 0),
                effects
        ));
        assertThat(specRes.path("totalMatches").asInt()).isEqualTo(1);
        assertThat(specRes.path("products").get(0).path("slug").asText()).isEqualTo("laptop-bulk-020-framework");

        JsonNode nikeTrailRes = objectMapper.readTree(toolService.executeTool(
                storeId, customer, "shop.search_products",
                Map.of("q", "nike trail"),
                effects
        ));
        assertThat(nikeTrailRes.path("totalMatches").asInt()).isEqualTo(1);
    }

    @Test
    void handlesVietnameseQueries() throws Exception {
        StorefrontAiToolService.TurnSideEffects effects = new StorefrontAiToolService.TurnSideEffects(null);

        JsonNode laptopVi = objectMapper.readTree(toolService.executeTool(
                storeId, customer, "shop.search_products",
                Map.of("q", "t\u01b0 v\u1ea5n m\u00e1y t\u00ednh x\u00e1ch tay", "maxPrice", 0),
                effects
        ));
        assertThat(laptopVi.path("totalMatches").asInt()).isEqualTo(2);

        JsonNode phoneVi = objectMapper.readTree(toolService.executeTool(
                storeId, customer, "shop.search_products",
                Map.of("q", "mua \u0111i\u1ec7n tho\u1ea1i", "maxPrice", 0),
                effects
        ));
        assertThat(phoneVi.path("totalMatches").asInt()).isEqualTo(2);

        JsonNode audioVi = objectMapper.readTree(toolService.executeTool(
                storeId, customer, "shop.search_products",
                Map.of("q", "tai nghe", "maxPrice", 0),
                effects
        ));
        assertThat(audioVi.path("totalMatches").asInt()).isEqualTo(1);
    }

    @Test
    void relaxesOverConstrainedCategorySearchWithTransparentNote() throws Exception {
        StorefrontAiToolService.TurnSideEffects effects = new StorefrontAiToolService.TurnSideEffects(null);

        JsonNode res = objectMapper.readTree(toolService.executeTool(
                storeId, customer, "shop.search_products",
                Map.of("q", "laptop gaming", "category", "Laptops", "maxPrice", 0),
                effects
        ));
        assertThat(res.path("totalMatches").asInt()).isEqualTo(2);
        assertThat(res.path("relaxedSearch").asBoolean()).isTrue();
        assertThat(res.path("searchNote").asText()).isNotBlank();
    }

    @Test
    void respectsPositiveMaxPriceAndExplainsWhenBudgetIsTooLow() throws Exception {
        StorefrontAiToolService.TurnSideEffects effects = new StorefrontAiToolService.TurnSideEffects(null);

        JsonNode under1500 = objectMapper.readTree(toolService.executeTool(
                storeId, customer, "shop.search_products",
                Map.of("category", "laptops", "maxPrice", 1500),
                effects
        ));
        assertThat(under1500.path("totalMatches").asInt()).isEqualTo(1);
        assertThat(under1500.path("products").get(0).path("slug").asText()).isEqualTo("formabook-air-15");

        JsonNode under300 = objectMapper.readTree(toolService.executeTool(
                storeId, customer, "shop.search_products",
                Map.of("category", "laptops", "maxPrice", 300),
                effects
        ));
        assertThat(under300.path("totalMatches").asInt()).isEqualTo(0);
        assertThat(under300.path("products").size()).isEqualTo(0);
        assertThat(under300.path("budgetTooLow").asBoolean()).isTrue();
        assertThat(under300.path("lowestAvailablePrice").decimalValue()).isEqualByComparingTo("1299.00");
        assertThat(under300.path("closestAlternatives").size()).isGreaterThan(0);
    }

    @Test
    void ignoresPlaceholderFiltersAndListsCategoriesWhenNothingMatches() throws Exception {
        StorefrontAiToolService.TurnSideEffects effects = new StorefrontAiToolService.TurnSideEffects(null);

        JsonNode placeholders = objectMapper.readTree(toolService.executeTool(
                storeId, customer, "shop.search_products",
                Map.of("q", "all", "category", "none", "brand", "any", "maxPrice", -10),
                effects
        ));
        assertThat(placeholders.path("totalMatches").asInt()).isEqualTo(6);

        JsonNode missing = objectMapper.readTree(toolService.executeTool(
                storeId, customer, "shop.search_products",
                Map.of("q", "refrigerator"),
                effects
        ));
        assertThat(missing.path("totalMatches").asInt()).isEqualTo(0);
        assertThat(missing.path("availableCategories").size()).isEqualTo(5);
    }

    private static CatalogDtos.ProductAttributeDto attr(String code, String name, String displayValue) {
        return new CatalogDtos.ProductAttributeDto(
                UUID.randomUUID(), code, name, "TEXT", null, displayValue, displayValue, true, true
        );
    }

    private static CatalogDtos.ProductDto product(
            String slug,
            String name,
            String brand,
            String productTypeName,
            String productTypeCode,
            String description,
            BigDecimal price,
            List<CatalogDtos.CategoryRefDto> categories,
            List<CatalogDtos.ProductAttributeDto> attributes,
            String sku,
            String variantTitle
    ) {
        UUID productId = UUID.randomUUID();
        UUID variantId = UUID.randomUUID();
        return new CatalogDtos.ProductDto(
                productId,
                UUID.randomUUID(),
                productTypeName,
                productTypeCode,
                slug,
                name,
                brand,
                description,
                "ACTIVE",
                "/media/laptop-air.svg",
                List.of(),
                null,
                null,
                new BigDecimal("4.8"),
                12,
                price,
                price,
                null,
                25,
                categories,
                attributes,
                List.of(new CatalogDtos.VariantDto(
                        variantId, sku, variantTitle, "ACTIVE", price, null, "USD", 25, Map.of(), 1L
                )),
                1L,
                Instant.now(),
                Instant.now()
        );
    }
}
