package com.datcommerce.api.ai;

import com.datcommerce.api.cart.CartService;
import com.datcommerce.api.catalog.CatalogDtos;
import com.datcommerce.api.catalog.CatalogStoreService;
import com.datcommerce.api.common.exception.ApiException;
import com.datcommerce.api.common.security.AuthenticatedUser;
import com.datcommerce.api.promotion.PromotionEntity;
import com.datcommerce.api.promotion.PromotionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class StorefrontAiToolService {

    public static final Set<String> ALLOWED_TOOL_NAMES = Set.of(
            "shop.search_products",
            "shop.get_product_details",
            "shop.list_categories_and_collections",
            "shop.list_active_promotions",
            "shop.add_to_cart",
            "shop.prefill_checkout"
    );

    private static final Set<String> PLACEHOLDER_FILTER_VALUES = Set.of(
            "null", "none", "n/a", "na", "any", "all", "*", "undefined", "-"
    );

    private static final Set<String> VALID_SORTS = Set.of(
            "featured", "price_asc", "price_desc", "rating", "newest", "low", "high"
    );

    private static final Set<String> QUERY_STOP_WORDS = Set.of(
            "a", "an", "the", "for", "of", "in", "on", "to", "with", "me", "my", "i", "want", "wanna",
            "buy", "find", "show", "list", "search", "recommend", "suggest", "best", "good", "please",
            "product", "products", "item", "items", "shop", "store", "looking",
            "tu", "van", "cho", "toi", "minh", "mua", "tim", "goi", "y", "san", "pham", "nao", "tot",
            "gia", "re", "co", "ban", "khong", "xem", "can", "muon", "cua", "cac", "loai", "mau"
    );

    /**
     * Ordered longest-first so multi-word Vietnamese/English phrases translate before single words.
     */
    private static final List<Map.Entry<String, String>> PHRASE_SYNONYMS = List.of(
            Map.entry("may tinh xach tay", "laptop"),
            Map.entry("may tinh bang", "tablet"),
            Map.entry("giay chay bo", "running shoes"),
            Map.entry("giay chay dia hinh", "trail running"),
            Map.entry("giay the thao", "running shoes"),
            Map.entry("dong ho thong minh", "smartwatch"),
            Map.entry("dien thoai thong minh", "phone"),
            Map.entry("dien thoai", "phone"),
            Map.entry("tai nghe", "headphones"),
            Map.entry("man hinh", "monitor"),
            Map.entry("cam trai", "camping"),
            Map.entry("ao khoac", "jacket"),
            Map.entry("quan ao", "apparel"),
            Map.entry("phu kien", "accessories"),
            Map.entry("dien tu", "electronics"),
            Map.entry("ba lo", "backpack"),
            Map.entry("may tinh", "laptop"),
            Map.entry("dong ho", "smartwatch"),
            Map.entry("smartphones", "phone"),
            Map.entry("smartphone", "phone"),
            Map.entry("notebooks", "laptop"),
            Map.entry("notebook", "laptop"),
            Map.entry("ultrabooks", "laptop"),
            Map.entry("ultrabook", "laptop"),
            Map.entry("sneakers", "shoe"),
            Map.entry("sneaker", "shoe"),
            Map.entry("earbuds", "headphones"),
            Map.entry("earbud", "headphones"),
            Map.entry("giay", "shoe"),
            Map.entry("balo", "backpack"),
            Map.entry("leu", "camping")
    );

    /**
     * Maps normalized keyword/alias -> preferred category slugs (checked in priority order against live categories).
     */
    private static final List<Map.Entry<String, List<String>>> CATEGORY_ALIAS_RULES = List.of(
            Map.entry("trail running", List.of("trail-running", "running-shoes", "footwear")),
            Map.entry("chay dia hinh", List.of("trail-running", "running-shoes", "footwear")),
            Map.entry("running shoe", List.of("running-shoes", "footwear")),
            Map.entry("giay chay", List.of("running-shoes", "footwear")),
            Map.entry("may tinh xach tay", List.of("laptops")),
            Map.entry("may tinh bang", List.of("tablets")),
            Map.entry("dong ho thong minh", List.of("smartwatches")),
            Map.entry("dien thoai", List.of("phones")),
            Map.entry("tai nghe", List.of("audio")),
            Map.entry("man hinh", List.of("monitors")),
            Map.entry("cam trai", List.of("camping-gear")),
            Map.entry("ao khoac", List.of("apparel")),
            Map.entry("quan ao", List.of("apparel")),
            Map.entry("phu kien", List.of("accessories")),
            Map.entry("dien tu", List.of("electronics")),
            Map.entry("ba lo", List.of("backpacks")),
            Map.entry("may tinh", List.of("laptops")),
            Map.entry("dong ho", List.of("smartwatches")),
            Map.entry("laptop", List.of("laptops")),
            Map.entry("notebook", List.of("laptops")),
            Map.entry("ultrabook", List.of("laptops")),
            Map.entry("smartphone", List.of("phones")),
            Map.entry("phone", List.of("phones")),
            Map.entry("mobile", List.of("phones")),
            Map.entry("footwear", List.of("footwear", "running-shoes")),
            Map.entry("shoe", List.of("footwear", "running-shoes")),
            Map.entry("sneaker", List.of("footwear", "running-shoes")),
            Map.entry("giay", List.of("footwear", "running-shoes")),
            Map.entry("headphone", List.of("audio")),
            Map.entry("earbud", List.of("audio")),
            Map.entry("audio", List.of("audio")),
            Map.entry("smartwatch", List.of("smartwatches")),
            Map.entry("watch", List.of("smartwatches")),
            Map.entry("tablet", List.of("tablets")),
            Map.entry("ipad", List.of("tablets")),
            Map.entry("monitor", List.of("monitors")),
            Map.entry("display", List.of("monitors")),
            Map.entry("backpack", List.of("backpacks")),
            Map.entry("daypack", List.of("backpacks")),
            Map.entry("balo", List.of("backpacks")),
            Map.entry("camping", List.of("camping-gear")),
            Map.entry("tent", List.of("camping-gear")),
            Map.entry("leu", List.of("camping-gear")),
            Map.entry("apparel", List.of("apparel")),
            Map.entry("jacket", List.of("apparel")),
            Map.entry("clothing", List.of("apparel")),
            Map.entry("fleece", List.of("apparel")),
            Map.entry("accessory", List.of("accessories")),
            Map.entry("accessories", List.of("accessories")),
            Map.entry("electronic", List.of("electronics"))
    );

    private final CatalogStoreService catalogStoreService;
    private final CartService cartService;
    private final PromotionRepository promotionRepository;
    private final ObjectMapper objectMapper;

    public StorefrontAiToolService(
            CatalogStoreService catalogStoreService,
            CartService cartService,
            PromotionRepository promotionRepository,
            ObjectMapper objectMapper
    ) {
        this.catalogStoreService = catalogStoreService;
        this.cartService = cartService;
        this.promotionRepository = promotionRepository;
        this.objectMapper = objectMapper;
    }

    public static final class TurnSideEffects {
        private String sessionToken;
        private final Map<UUID, AiDtos.StorefrontProductRecommendationDto> recommendations = new LinkedHashMap<>();
        private CartService.CartResponse updatedCart;
        private AiDtos.CheckoutPrefillDto checkoutPrefill;

        public TurnSideEffects(String initialSessionToken) {
            this.sessionToken = initialSessionToken;
        }

        public String sessionToken() {
            return sessionToken;
        }

        public List<AiDtos.StorefrontProductRecommendationDto> recommendedProducts() {
            return List.copyOf(recommendations.values());
        }

        public CartService.CartResponse updatedCart() {
            return updatedCart;
        }

        public AiDtos.CheckoutPrefillDto checkoutPrefill() {
            return checkoutPrefill;
        }

        private void addRecommendation(AiDtos.StorefrontProductRecommendationDto dto) {
            if (dto != null && dto.productId() != null && recommendations.size() < 6) {
                recommendations.putIfAbsent(dto.productId(), dto);
            }
        }
    }

    public List<AiModelGateway.ToolDefinition> toolDefinitions() {
        return List.of(
                new AiModelGateway.ToolDefinition(
                        "shop.search_products",
                        "Search live storefront products by optional keyword, category, brand, max price, and sort order.",
                        Map.of(
                                "type", "object",
                                "required", List.of(),
                                "properties", Map.of(
                                        "q", Map.of("type", "string", "description", "Optional concise English keyword(s) across names, brands, categories, specs. Leave empty when browsing a category."),
                                        "category", Map.of("type", "string", "description", "Optional category slug or name (e.g. laptops, phones, footwear, audio, monitors, tablets, smartwatches)."),
                                        "brand", Map.of("type", "string", "description", "Optional exact brand name; leave empty if not requested."),
                                        "maxPrice", Map.of("type", "number", "description", "Optional maximum price in USD (must be > 0). Omit or pass 0 when the customer has no budget cap."),
                                        "sort", Map.of("type", "string", "enum", List.of("featured", "price_asc", "price_desc", "rating", "newest")),
                                        "limit", Map.of("type", "integer", "minimum", 1, "maximum", 8)
                                )
                        )
                ),
                new AiModelGateway.ToolDefinition(
                        "shop.get_product_details",
                        "Fetch product description, specs, variants, pricing, and stock by slug, ID, or query.",
                        Map.of(
                                "type", "object",
                                "required", List.of("slugOrQuery"),
                                "properties", Map.of(
                                        "slugOrQuery", Map.of("type", "string")
                                )
                        )
                ),
                new AiModelGateway.ToolDefinition(
                        "shop.list_categories_and_collections",
                        "List all product categories and collections.",
                        Map.of("type", "object", "required", List.of(), "properties", Map.of())
                ),
                new AiModelGateway.ToolDefinition(
                        "shop.list_active_promotions",
                        "List active discount codes and promotions.",
                        Map.of("type", "object", "required", List.of(), "properties", Map.of())
                ),
                new AiModelGateway.ToolDefinition(
                        "shop.add_to_cart",
                        "Add a product variant (or default in-stock variant of productSlug) to the customer's cart.",
                        Map.of(
                                "type", "object",
                                "required", List.of(),
                                "properties", Map.of(
                                        "variantId", Map.of("type", "string"),
                                        "productSlug", Map.of("type", "string"),
                                        "sku", Map.of("type", "string"),
                                        "quantity", Map.of("type", "integer", "minimum", 1, "maximum", 20, "default", 1)
                                )
                        )
                ),
                new AiModelGateway.ToolDefinition(
                        "shop.prefill_checkout",
                        "Prefill shipping address, contact details, shipping method, and promotion code into checkout for user review. NEVER places an order.",
                        Map.of(
                                "type", "object",
                                "required", List.of(),
                                "properties", Map.of(
                                        "customerName", Map.of("type", "string"),
                                        "customerEmail", Map.of("type", "string"),
                                        "line1", Map.of("type", "string"),
                                        "city", Map.of("type", "string"),
                                        "state", Map.of("type", "string"),
                                        "postalCode", Map.of("type", "string"),
                                        "shippingMethod", Map.of("type", "string", "enum", List.of("standard", "express")),
                                        "promotionCode", Map.of("type", "string"),
                                        "note", Map.of("type", "string")
                                )
                        )
                )
        );
    }

    public String executeTool(
            UUID storeId,
            AuthenticatedUser actor,
            String toolName,
            Map<String, Object> arguments,
            TurnSideEffects sideEffects
    ) {
        Map<String, Object> args = arguments != null ? arguments : Map.of();
        try {
            Object payload = switch (toolName) {
                case "shop.search_products" -> handleSearchProducts(args, sideEffects);
                case "shop.get_product_details" -> handleGetProductDetails(args, sideEffects);
                case "shop.list_categories_and_collections" -> handleListCategoriesAndCollections();
                case "shop.list_active_promotions" -> handleListActivePromotions(storeId);
                case "shop.add_to_cart" -> handleAddToCart(args, sideEffects);
                case "shop.prefill_checkout" -> handlePrefillCheckout(actor, args, sideEffects);
                default -> Map.of("error", "Unknown or unsupported storefront tool: " + toolName);
            };
            return objectMapper.writeValueAsString(payload);
        } catch (ApiException ex) {
            return safeErrorJson(ex.getMessage());
        } catch (Exception ex) {
            return safeErrorJson("Tool execution failed: " + ex.getMessage());
        }
    }

    private Map<String, Object> handleSearchProducts(Map<String, Object> args, TurnSideEffects sideEffects) {
        String rawQ = cleanOptionalFilter(args.get("q"));
        String rawCategory = cleanOptionalFilter(args.get("category"));
        String rawBrand = cleanOptionalFilter(args.get("brand"));
        BigDecimal maxPrice = toPositiveBigDecimal(args.get("maxPrice"));
        String sort = normalizeSort(str(args.get("sort")));
        int limit = clampPositiveInt(args.get("limit"), 5, 1, 8);

        List<CatalogDtos.CategoryDto> liveCategories = safeListCategories();
        String resolvedCategory = resolveCategorySlug(rawCategory, liveCategories);
        String effectiveQ = rawQ;

        if (StringUtils.hasText(rawCategory) && !StringUtils.hasText(resolvedCategory) && !liveCategories.isEmpty()) {
            if (!StringUtils.hasText(effectiveQ)) {
                effectiveQ = rawCategory;
            }
        }

        CatalogDtos.StoreProductListResponse res = safeListProducts(
                effectiveQ, resolvedCategory, rawBrand, maxPrice, sort, limit
        );

        boolean relaxed = false;
        String searchNote = null;

        String normalizedQ = normalizeSearchQuery(effectiveQ);
        String inferredCategory = StringUtils.hasText(resolvedCategory)
                ? resolvedCategory
                : inferCategorySlugFromQuery(effectiveQ, liveCategories);

        // Fallback A: normalize Vietnamese/synonym phrases & infer category from q
        if (res.items().isEmpty() && (StringUtils.hasText(effectiveQ) || StringUtils.hasText(inferredCategory))) {
            boolean queryChanged = !normalizedQ.equalsIgnoreCase(effectiveQ);
            boolean catChanged = !inferredCategory.equalsIgnoreCase(resolvedCategory);
            if (queryChanged || catChanged) {
                CatalogDtos.StoreProductListResponse normalizedRes = safeListProducts(
                        normalizedQ, inferredCategory, rawBrand, maxPrice, sort, limit
                );
                if (!normalizedRes.items().isEmpty()) {
                    res = normalizedRes;
                }
            }
        }

        // Fallback B: multi-word query with extra unmatched tokens (e.g. "laptop gaming", "framework gaming")
        if (res.items().isEmpty() && StringUtils.hasText(normalizedQ)) {
            TokenSearchMatch tokenMatch = searchBestSingleToken(
                    normalizedQ, inferredCategory, rawBrand, maxPrice, sort, limit, liveCategories
            );
            if (tokenMatch != null && !tokenMatch.response().items().isEmpty()) {
                res = tokenMatch.response();
                relaxed = true;
                searchNote = "No exact match for '" + effectiveQ + "'; showing closest matches for '" + tokenMatch.token() + "'.";
            }
        }

        // Fallback C: brand argument might actually be a model/series name (e.g. brand="FormaBook")
        if (res.items().isEmpty() && StringUtils.hasText(rawBrand)) {
            String combinedQ = StringUtils.hasText(normalizedQ) ? (normalizedQ + " " + rawBrand) : rawBrand;
            CatalogDtos.StoreProductListResponse brandAsQuery = safeListProducts(
                    combinedQ, inferredCategory, "", maxPrice, sort, limit
            );
            if (brandAsQuery.items().isEmpty() && StringUtils.hasText(normalizedQ)) {
                brandAsQuery = safeListProducts(rawBrand, inferredCategory, "", maxPrice, sort, limit);
            }
            if (!brandAsQuery.items().isEmpty()) {
                res = brandAsQuery;
                relaxed = true;
                searchNote = "Matched '" + rawBrand + "' by product name/keyword rather than exact brand field.";
            }
        }

        // Fallback D: category resolved, but extra keyword/brand filter was too strict
        if (res.items().isEmpty() && StringUtils.hasText(inferredCategory)
                && (StringUtils.hasText(effectiveQ) || StringUtils.hasText(rawBrand))) {
            CatalogDtos.StoreProductListResponse catOnly = safeListProducts(
                    "", inferredCategory, "", maxPrice, sort, limit
            );
            if (!catOnly.items().isEmpty()) {
                res = catOnly;
                relaxed = true;
                String catLabel = findCategoryDisplayName(inferredCategory, liveCategories);
                searchNote = "No exact match for all filters; showing available products in category '" + catLabel + "'.";
            }
        }

        // Fallback E: budget cap was lower than the cheapest matching product
        if (res.items().isEmpty() && maxPrice != null) {
            CatalogDtos.StoreProductListResponse overBudget = findWithoutPriceCap(
                    normalizedQ, effectiveQ, inferredCategory, rawBrand, limit
            );
            if (overBudget != null && !overBudget.items().isEmpty()) {
                BigDecimal lowestPrice = null;
                List<Map<String, Object>> alternatives = new ArrayList<>();
                for (CatalogDtos.ProductDto p : overBudget.items()) {
                    if (p.minPrice() != null && (lowestPrice == null || p.minPrice().compareTo(lowestPrice) < 0)) {
                        lowestPrice = p.minPrice();
                    }
                    if (alternatives.size() < 3) {
                        AiDtos.StorefrontProductRecommendationDto rec = toRecommendation(p);
                        if (rec != null) {
                            sideEffects.addRecommendation(rec);
                        }
                        alternatives.add(summarizeProduct(p, false));
                    }
                }
                Map<String, Object> out = new LinkedHashMap<>();
                out.put("totalMatches", 0);
                out.put("products", List.of());
                out.put("budgetTooLow", true);
                out.put("requestedMaxPrice", maxPrice);
                if (lowestPrice != null) {
                    out.put("lowestAvailablePrice", lowestPrice);
                }
                out.put("closestAlternatives", alternatives);
                out.put("searchNote", "No matching products found at or below $" + maxPrice
                        + (lowestPrice != null ? ". Lowest-priced matching options start at $" + lowestPrice + "." : "."));
                return out;
            }
        }

        List<Map<String, Object>> summarized = new ArrayList<>();
        for (CatalogDtos.ProductDto p : res.items()) {
            AiDtos.StorefrontProductRecommendationDto rec = toRecommendation(p);
            if (rec != null) {
                sideEffects.addRecommendation(rec);
            }
            summarized.add(summarizeProduct(p, false));
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("totalMatches", res.totalElements());
        out.put("products", summarized);
        if (StringUtils.hasText(inferredCategory)) {
            out.put("appliedCategory", inferredCategory);
        }
        if (maxPrice != null) {
            out.put("appliedMaxPrice", maxPrice);
        }
        if (relaxed) {
            out.put("relaxedSearch", true);
        }
        if (StringUtils.hasText(searchNote)) {
            out.put("searchNote", searchNote);
        }
        if (summarized.isEmpty() && !liveCategories.isEmpty()) {
            out.put("availableCategories", liveCategories.stream()
                    .map(c -> {
                        Map<String, Object> cm = new LinkedHashMap<>();
                        cm.put("slug", c.slug());
                        cm.put("name", c.name());
                        cm.put("productCount", c.productCount());
                        return cm;
                    })
                    .toList());
        }
        return out;
    }

    private Map<String, Object> handleGetProductDetails(Map<String, Object> args, TurnSideEffects sideEffects) {
        String slugOrQuery = str(args.get("slugOrQuery"));
        if (!StringUtils.hasText(slugOrQuery)) {
            return Map.of("error", "slugOrQuery is required");
        }
        CatalogDtos.ProductDto product = resolveProduct(slugOrQuery);
        if (product == null) {
            return Map.of("found", false, "query", slugOrQuery);
        }
        AiDtos.StorefrontProductRecommendationDto rec = toRecommendation(product);
        if (rec != null) {
            sideEffects.addRecommendation(rec);
        }
        return Map.of("found", true, "product", summarizeProduct(product, true));
    }

    private Map<String, Object> handleListCategoriesAndCollections() {
        List<Map<String, Object>> categories = safeListCategories().stream()
                .map(c -> Map.<String, Object>of(
                        "slug", c.slug(),
                        "name", c.name(),
                        "productCount", c.productCount()
                ))
                .toList();
        List<CatalogDtos.CollectionDto> rawCollections = catalogStoreService.listCollections();
        List<Map<String, Object>> collections = (rawCollections == null ? List.<CatalogDtos.CollectionDto>of() : rawCollections).stream()
                .map(c -> Map.<String, Object>of(
                        "slug", c.slug(),
                        "name", c.name(),
                        "description", c.description() != null ? c.description() : "",
                        "productCount", c.productIds() != null ? c.productIds().size() : 0
                ))
                .toList();
        return Map.of("categories", categories, "collections", collections);
    }

    private Map<String, Object> handleListActivePromotions(UUID storeId) {
        Instant now = Instant.now();
        List<Map<String, Object>> active = new ArrayList<>();
        for (PromotionEntity pr : promotionRepository.findAllByStoreIdOrderByCreatedAtDesc(storeId)) {
            if (!"ACTIVE".equalsIgnoreCase(pr.getStatus())) continue;
            if (pr.getStartsAt() != null && now.isBefore(pr.getStartsAt())) continue;
            if (pr.getEndsAt() != null && now.isAfter(pr.getEndsAt())) continue;
            if (pr.getUsageLimit() != null && pr.getUsedCount() != null && pr.getUsedCount() >= pr.getUsageLimit()) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("code", pr.getCode());
            row.put("name", pr.getName());
            row.put("type", pr.getType());
            row.put("value", pr.getValue());
            row.put("scopeType", pr.getScopeType());
            row.put("endsAt", pr.getEndsAt());
            active.add(row);
        }
        return Map.of("promotions", active);
    }

    private Map<String, Object> handleAddToCart(Map<String, Object> args, TurnSideEffects sideEffects) {
        int qty = clampPositiveInt(args.get("quantity"), 1, 1, 20);
        UUID resolvedVariantId = tryUuid(str(args.get("variantId")));
        String productSlug = str(args.get("productSlug"));
        if (!StringUtils.hasText(productSlug)) {
            productSlug = str(args.get("slug"));
        }
        String sku = str(args.get("sku"));

        CatalogDtos.ProductDto matchedProduct = null;
        if (resolvedVariantId == null && StringUtils.hasText(productSlug)) {
            matchedProduct = resolveProduct(productSlug);
            if (matchedProduct != null && matchedProduct.variants() != null) {
                resolvedVariantId = pickVariantId(matchedProduct, sku);
            }
        }
        if (resolvedVariantId == null) {
            return Map.of("added", false, "error", "Could not resolve an active product variant to add to cart");
        }

        CartService.CartResponse cart = cartService.addItem(
                sideEffects.sessionToken,
                new CartService.AddCartItemRequest(resolvedVariantId, qty)
        );
        sideEffects.updatedCart = cart;
        sideEffects.sessionToken = cart.sessionToken();

        if (matchedProduct != null) {
            AiDtos.StorefrontProductRecommendationDto rec = toRecommendation(matchedProduct);
            if (rec != null) {
                sideEffects.addRecommendation(rec);
            }
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("added", true);
        res.put("variantId", resolvedVariantId);
        res.put("quantity", qty);
        res.put("cartItemCount", cart.items().stream().mapToInt(CartService.CartLineDto::quantity).sum());
        res.put("subtotal", cart.subtotal());
        res.put("grandTotal", cart.grandTotal());
        res.put("promotionCode", cart.promotionCode() != null ? cart.promotionCode() : "");
        return res;
    }

    private Map<String, Object> handlePrefillCheckout(
            AuthenticatedUser actor,
            Map<String, Object> args,
            TurnSideEffects sideEffects
    ) {
        String name = firstNonBlank(str(args.get("customerName")), actor != null ? actor.fullName() : "", "");
        String email = firstNonBlank(str(args.get("customerEmail")), actor != null ? actor.email() : "", "");
        String line1 = firstNonBlank(str(args.get("line1")), str(args.get("address")), "");
        String city = str(args.get("city"));
        String state = str(args.get("state"));
        String postalCode = str(args.get("postalCode"));
        String shippingMethod = "express".equalsIgnoreCase(str(args.get("shippingMethod"))) ? "express" : "standard";
        String promoCode = str(args.get("promotionCode")).toUpperCase(Locale.ROOT);
        String note = str(args.get("note"));

        String promoNote = null;
        if (StringUtils.hasText(promoCode)) {
            try {
                CartService.CartResponse promoCart = cartService.applyPromotion(sideEffects.sessionToken, promoCode);
                sideEffects.updatedCart = promoCart;
                sideEffects.sessionToken = promoCart.sessionToken();
                promoNote = "Applied code " + promoCart.promotionCode();
            } catch (ApiException ex) {
                promoNote = "Saved for checkout form; note: " + ex.getMessage();
            }
        }

        AiDtos.CheckoutPrefillDto prefill = new AiDtos.CheckoutPrefillDto(
                name, email, line1, city, state, postalCode, shippingMethod, promoCode, note
        );
        sideEffects.checkoutPrefill = prefill;

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("status", "prefilled");
        out.put("checkoutPath", "/store/checkout");
        out.put("requiresUserConfirmation", true);
        out.put("autoSubmitted", false);
        out.put("prefill", prefill);
        if (promoNote != null) {
            out.put("promotionStatus", promoNote);
        }
        return out;
    }

    private CatalogDtos.ProductDto resolveProduct(String slugOrQuery) {
        String trimmed = slugOrQuery.trim();
        try {
            return catalogStoreService.getProductByIdOrSlug(trimmed);
        } catch (ApiException ignored) {
            CatalogDtos.StoreProductListResponse fallback = safeListProducts(trimmed, null, null, null, "featured", 1);
            if (!fallback.items().isEmpty()) {
                return fallback.items().getFirst();
            }
            String normalized = normalizeSearchQuery(trimmed);
            if (StringUtils.hasText(normalized) && !normalized.equalsIgnoreCase(trimmed)) {
                CatalogDtos.StoreProductListResponse normFallback = safeListProducts(normalized, null, null, null, "featured", 1);
                if (!normFallback.items().isEmpty()) {
                    return normFallback.items().getFirst();
                }
            }
            return null;
        }
    }

    private CatalogDtos.StoreProductListResponse safeListProducts(
            String q,
            String category,
            String brand,
            BigDecimal maxPrice,
            String sort,
            int limit
    ) {
        CatalogDtos.StoreProductListResponse res = catalogStoreService.listProducts(
                q, category, brand, maxPrice, sort, Map.of(), 0, limit
        );
        if (res == null || res.items() == null) {
            return new CatalogDtos.StoreProductListResponse(List.of(), 0, limit, 0, 0, List.of());
        }
        return res;
    }

    private List<CatalogDtos.CategoryDto> safeListCategories() {
        List<CatalogDtos.CategoryDto> list = catalogStoreService.listCategories();
        return list == null ? List.of() : list;
    }

    private record TokenSearchMatch(String token, CatalogDtos.StoreProductListResponse response) {}

    private TokenSearchMatch searchBestSingleToken(
            String normalizedQ,
            String category,
            String brand,
            BigDecimal maxPrice,
            String sort,
            int limit,
            List<CatalogDtos.CategoryDto> liveCategories
    ) {
        List<String> tokens = extractSearchTokens(normalizedQ);
        if (tokens.size() <= 1) {
            return null;
        }
        Set<String> catWords = new LinkedHashSet<>();
        if (StringUtils.hasText(category)) {
            catWords.add(singularize(normalizeAscii(category)));
            String catName = findCategoryDisplayName(category, liveCategories);
            for (String w : extractSearchTokens(catName)) {
                catWords.add(singularize(w));
            }
        }
        // Prefer specific (non-category) tokens first, e.g. "framework" before "laptop"
        List<String> prioritized = new ArrayList<>();
        for (String t : tokens) {
            if (!catWords.contains(singularize(t))) {
                prioritized.add(t);
            }
        }
        for (String t : tokens) {
            if (!prioritized.contains(t)) {
                prioritized.add(t);
            }
        }
        for (String token : prioritized) {
            CatalogDtos.StoreProductListResponse attempt = safeListProducts(
                    token, category, brand, maxPrice, sort, limit
            );
            if (!attempt.items().isEmpty()) {
                return new TokenSearchMatch(token, attempt);
            }
        }
        return null;
    }

    private CatalogDtos.StoreProductListResponse findWithoutPriceCap(
            String normalizedQ,
            String effectiveQ,
            String category,
            String brand,
            int limit
    ) {
        CatalogDtos.StoreProductListResponse attempt = safeListProducts(
                StringUtils.hasText(normalizedQ) ? normalizedQ : effectiveQ,
                category,
                brand,
                null,
                "price_asc",
                limit
        );
        if (!attempt.items().isEmpty()) {
            return attempt;
        }
        if (StringUtils.hasText(category)) {
            CatalogDtos.StoreProductListResponse catAttempt = safeListProducts(
                    "", category, brand, null, "price_asc", limit
            );
            if (!catAttempt.items().isEmpty()) {
                return catAttempt;
            }
            return safeListProducts("", category, "", null, "price_asc", limit);
        }
        return attempt;
    }

    static String resolveCategorySlug(String rawCategory, List<CatalogDtos.CategoryDto> liveCategories) {
        if (!StringUtils.hasText(rawCategory)) {
            return "";
        }
        if (liveCategories == null || liveCategories.isEmpty()) {
            return rawCategory.trim();
        }
        String trimmed = rawCategory.trim();
        String ascii = normalizeAscii(trimmed);
        String slugged = toSlug(ascii);
        String stem = singularize(slugged);

        // 1. Exact slug or name
        for (CatalogDtos.CategoryDto c : liveCategories) {
            if (c.slug().equalsIgnoreCase(trimmed) || c.name().equalsIgnoreCase(trimmed)) {
                return c.slug();
            }
        }
        // 2. Normalized slug / singularized match
        for (CatalogDtos.CategoryDto c : liveCategories) {
            String cSlug = toSlug(normalizeAscii(c.slug()));
            String cName = toSlug(normalizeAscii(c.name()));
            if (cSlug.equals(slugged) || cName.equals(slugged)
                    || (stem.length() >= 3 && (singularize(cSlug).equals(stem) || singularize(cName).equals(stem)))) {
                return c.slug();
            }
        }
        // 3. Alias rules (English & Vietnamese)
        String aliasSlug = matchAliasCategory(ascii, liveCategories);
        if (StringUtils.hasText(aliasSlug)) {
            return aliasSlug;
        }
        // 4. Token overlap with live category words (e.g. "headphones" -> "Audio & Headphones")
        List<String> inputTokens = extractSearchTokens(ascii);
        for (String token : inputTokens) {
            String tokenStem = singularize(token);
            if (tokenStem.length() < 3) continue;
            for (CatalogDtos.CategoryDto c : liveCategories) {
                for (String cw : extractSearchTokens(normalizeAscii(c.name() + " " + c.slug()))) {
                    if (cw.equals(token) || singularize(cw).equals(tokenStem)) {
                        return c.slug();
                    }
                }
            }
        }
        return "";
    }

    static String inferCategorySlugFromQuery(String rawQuery, List<CatalogDtos.CategoryDto> liveCategories) {
        if (!StringUtils.hasText(rawQuery) || liveCategories == null || liveCategories.isEmpty()) {
            return "";
        }
        String ascii = normalizeAscii(rawQuery);
        String aliasSlug = matchAliasCategory(ascii, liveCategories);
        if (StringUtils.hasText(aliasSlug)) {
            return aliasSlug;
        }
        List<String> tokens = extractSearchTokens(ascii);
        for (String token : tokens) {
            String tokenStem = singularize(token);
            if (tokenStem.length() < 4) continue;
            for (CatalogDtos.CategoryDto c : liveCategories) {
                String cSlug = toSlug(normalizeAscii(c.slug()));
                String cName = toSlug(normalizeAscii(c.name()));
                if (cSlug.equals(token) || cName.equals(token)
                        || singularize(cSlug).equals(tokenStem) || singularize(cName).equals(tokenStem)) {
                    return c.slug();
                }
            }
        }
        return "";
    }

    private static String matchAliasCategory(String normalizedAscii, List<CatalogDtos.CategoryDto> liveCategories) {
        if (!StringUtils.hasText(normalizedAscii)) return "";
        String padded = " " + normalizedAscii + " ";
        for (Map.Entry<String, List<String>> rule : CATEGORY_ALIAS_RULES) {
            String key = rule.getKey();
            boolean matched = padded.contains(" " + key + " ")
                    || (!key.contains(" ") && containsWordOrPlural(normalizedAscii, key));
            if (matched) {
                for (String candidateSlug : rule.getValue()) {
                    for (CatalogDtos.CategoryDto c : liveCategories) {
                        if (c.slug().equalsIgnoreCase(candidateSlug)) {
                            return c.slug();
                        }
                    }
                }
            }
        }
        return "";
    }

    private static boolean containsWordOrPlural(String asciiText, String word) {
        String wordStem = singularize(word);
        for (String token : asciiText.split("\\s+")) {
            if (token.equals(word) || singularize(token).equals(wordStem)) {
                return true;
            }
        }
        return false;
    }

    static String normalizeSearchQuery(String rawQ) {
        if (!StringUtils.hasText(rawQ)) {
            return "";
        }
        String text = normalizeAscii(rawQ);
        for (Map.Entry<String, String> entry : PHRASE_SYNONYMS) {
            String from = entry.getKey();
            String to = entry.getValue();
            if (from.contains(" ")) {
                text = text.replace(from, to);
            } else {
                text = text.replaceAll("\\b" + Pattern.quote(from) + "\\b", to);
            }
        }
        LinkedHashSet<String> kept = new LinkedHashSet<>();
        for (String token : text.split("\\s+")) {
            if (token.isBlank() || QUERY_STOP_WORDS.contains(token)) {
                continue;
            }
            kept.add(token);
        }
        return String.join(" ", kept);
    }

    private static List<String> extractSearchTokens(String text) {
        if (!StringUtils.hasText(text)) return List.of();
        LinkedHashSet<String> tokens = new LinkedHashSet<>();
        for (String t : normalizeAscii(text).split("\\s+")) {
            if (!t.isBlank() && !QUERY_STOP_WORDS.contains(t)) {
                tokens.add(t);
            }
        }
        return new ArrayList<>(tokens);
    }

    private static String findCategoryDisplayName(String slug, List<CatalogDtos.CategoryDto> liveCategories) {
        if (liveCategories != null) {
            for (CatalogDtos.CategoryDto c : liveCategories) {
                if (c.slug().equalsIgnoreCase(slug)) {
                    return c.name();
                }
            }
        }
        return slug;
    }

    private static String normalizeAscii(String input) {
        if (input == null) return "";
        String replaced = input.replace('\u0111', 'd').replace('\u0110', 'D');
        String decomposed = Normalizer.normalize(replaced, Normalizer.Form.NFD);
        String noMarks = decomposed.replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return noMarks.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ")
                .trim();
    }

    private static String toSlug(String normalizedAscii) {
        return normalizedAscii.replaceAll("\\s+", "-");
    }

    private static String singularize(String token) {
        if (token == null || token.length() < 4) return token == null ? "" : token;
        if (token.endsWith("ies") && token.length() >= 5) {
            return token.substring(0, token.length() - 3) + "y";
        }
        if (token.endsWith("ches") || token.endsWith("shes") || token.endsWith("xes")
                || token.endsWith("zes") || token.endsWith("sses")) {
            return token.substring(0, token.length() - 2);
        }
        if (token.endsWith("s") && !token.endsWith("ss") && !token.endsWith("us") && !token.endsWith("is")) {
            return token.substring(0, token.length() - 1);
        }
        return token;
    }

    private static UUID pickVariantId(CatalogDtos.ProductDto product, String preferredSku) {
        if (product.variants() == null || product.variants().isEmpty()) return null;
        if (StringUtils.hasText(preferredSku)) {
            for (CatalogDtos.VariantDto v : product.variants()) {
                if ("ACTIVE".equalsIgnoreCase(v.status()) && preferredSku.equalsIgnoreCase(v.sku())) return v.id();
            }
        }
        for (CatalogDtos.VariantDto v : product.variants()) {
            if ("ACTIVE".equalsIgnoreCase(v.status()) && v.availableStock() > 0) return v.id();
        }
        for (CatalogDtos.VariantDto v : product.variants()) {
            if ("ACTIVE".equalsIgnoreCase(v.status())) return v.id();
        }
        return product.variants().getFirst().id();
    }

    private static AiDtos.StorefrontProductRecommendationDto toRecommendation(CatalogDtos.ProductDto p) {
        if (p == null) return null;
        CatalogDtos.VariantDto best = null;
        if (p.variants() != null) {
            for (CatalogDtos.VariantDto v : p.variants()) {
                if (v != null && "ACTIVE".equalsIgnoreCase(v.status()) && v.availableStock() > 0) {
                    best = v;
                    break;
                }
            }
            if (best == null && !p.variants().isEmpty()) {
                best = p.variants().getFirst();
            }
        }
        return new AiDtos.StorefrontProductRecommendationDto(
                p.id(),
                best != null ? best.id() : null,
                p.slug(),
                p.name(),
                p.brand(),
                best != null && best.price() != null ? best.price() : p.minPrice(),
                p.primaryImageUrl(),
                best != null && best.title() != null ? best.title() : "",
                best != null && best.sku() != null ? best.sku() : "",
                best != null ? best.availableStock() : p.totalStock()
        );
    }

    private static Map<String, Object> summarizeProduct(CatalogDtos.ProductDto p, boolean includeFullSpecs) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("productId", p.id());
        m.put("slug", p.slug());
        m.put("name", p.name());
        m.put("brand", p.brand());
        m.put("minPrice", p.minPrice());
        m.put("maxPrice", p.maxPrice());
        m.put("rating", p.rating());
        m.put("totalStock", p.totalStock());
        m.put("primaryImageUrl", p.primaryImageUrl());
        if (includeFullSpecs && StringUtils.hasText(p.description())) {
            m.put("description", p.description());
        }
        List<CatalogDtos.CategoryRefDto> categories = p.categories() != null ? p.categories() : List.of();
        m.put("categories", categories.stream()
                .filter(c -> c != null && StringUtils.hasText(c.name()))
                .map(CatalogDtos.CategoryRefDto::name)
                .toList());
        int attrLimit = includeFullSpecs ? 16 : 5;
        List<CatalogDtos.ProductAttributeDto> attributes = p.attributes() != null ? p.attributes() : List.of();
        m.put("attributes", attributes.stream()
                .filter(a -> a != null)
                .limit(attrLimit)
                .map(a -> {
                    Map<String, Object> am = new LinkedHashMap<>();
                    am.put("name", a.name() != null ? a.name() : "");
                    am.put("value", a.displayValue() != null ? a.displayValue() : "");
                    return am;
                })
                .toList());
        int varLimit = includeFullSpecs ? 12 : 3;
        List<CatalogDtos.VariantDto> variants = p.variants() != null ? p.variants() : List.of();
        m.put("variants", variants.stream()
                .filter(v -> v != null && "ACTIVE".equalsIgnoreCase(v.status()))
                .limit(varLimit)
                .map(v -> {
                    Map<String, Object> vm = new LinkedHashMap<>();
                    vm.put("variantId", v.id());
                    vm.put("title", v.title() != null ? v.title() : "");
                    vm.put("sku", v.sku() != null ? v.sku() : "");
                    vm.put("price", v.price());
                    vm.put("availableStock", v.availableStock());
                    vm.put("options", v.options() != null ? v.options() : Map.of());
                    return vm;
                })
                .toList());
        return m;
    }

    private String safeErrorJson(String message) {
        try {
            return objectMapper.writeValueAsString(Map.of("error", message != null ? message : "error"));
        } catch (Exception ignored) {
            return "{\"error\":\"Tool error\"}";
        }
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v).trim();
    }

    private static String cleanOptionalFilter(Object v) {
        String s = str(v);
        if (!StringUtils.hasText(s)) {
            return "";
        }
        return PLACEHOLDER_FILTER_VALUES.contains(s.toLowerCase(Locale.ROOT)) ? "" : s;
    }

    private static String normalizeSort(String sort) {
        if (!StringUtils.hasText(sort)) {
            return "featured";
        }
        String lower = sort.trim().toLowerCase(Locale.ROOT);
        return VALID_SORTS.contains(lower) ? lower : "featured";
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (StringUtils.hasText(v)) return v.trim();
        }
        return "";
    }

    private static BigDecimal toPositiveBigDecimal(Object v) {
        if (v == null) return null;
        try {
            String s = String.valueOf(v).trim().replace("$", "").replace(",", "");
            if (s.isEmpty()) return null;
            BigDecimal parsed = new BigDecimal(s);
            return parsed.compareTo(BigDecimal.ZERO) > 0 ? parsed : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static int clampPositiveInt(Object v, int fallback, int min, int max) {
        if (v == null) return fallback;
        try {
            int n = v instanceof Number num ? num.intValue() : Integer.parseInt(String.valueOf(v).trim());
            if (n <= 0) {
                return fallback;
            }
            return Math.min(Math.max(n, min), max);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static UUID tryUuid(String raw) {
        if (!StringUtils.hasText(raw)) return null;
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
