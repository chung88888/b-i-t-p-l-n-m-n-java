package com.gymmanagement.commerce.retail;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.gymmanagement.commerce.retail.RetailDtos.CancelOrder;
import com.gymmanagement.commerce.retail.RetailDtos.Category;
import com.gymmanagement.commerce.retail.RetailDtos.CategoryWrite;
import com.gymmanagement.commerce.retail.RetailDtos.Movement;
import com.gymmanagement.commerce.retail.RetailDtos.MovementType;
import com.gymmanagement.commerce.retail.RetailDtos.MovementWrite;
import com.gymmanagement.commerce.retail.RetailDtos.Order;
import com.gymmanagement.commerce.retail.RetailDtos.OrderStatus;
import com.gymmanagement.commerce.retail.RetailDtos.OrderWrite;
import com.gymmanagement.commerce.retail.RetailDtos.Product;
import com.gymmanagement.commerce.retail.RetailDtos.ProductWrite;
import com.gymmanagement.commerce.retail.RetailDtos.Supplier;
import com.gymmanagement.commerce.retail.RetailDtos.SupplierWrite;
import com.gymmanagement.common.ApiResponse;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class RetailController {
    private static final String MANAGE = "hasAnyRole('ADMIN','MANAGER')";
    private static final String CATALOG = "hasAnyRole('ADMIN','MANAGER','STAFF')";
    private static final String INVENTORY = MANAGE + " or (hasRole('STAFF') and hasAuthority('INVENTORY_WRITE'))";
    private static final String POS = MANAGE + " or (hasRole('STAFF') and hasAuthority('POS_WRITE'))";
    private final RetailCatalogService catalog;
    private final RetailInventoryService inventory;
    private final RetailOrderService orders;

    RetailController(RetailCatalogService catalog, RetailInventoryService inventory, RetailOrderService orders) {
        this.catalog = catalog;
        this.inventory = inventory;
        this.orders = orders;
    }

    @GetMapping("/categories")
    @PreAuthorize(CATALOG)
    PageResponse<Category> categories(@RequestParam(required = false) String q,
        @RequestParam(required = false) Boolean isActive, @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int pageSize) {
        return catalog.categories(q, isActive, page, pageSize);
    }

    @GetMapping("/categories/{id}")
    @PreAuthorize(CATALOG)
    ApiResponse<Category> category(@PathVariable long id) {
        return ApiResponse.ok(catalog.category(id));
    }

    @PostMapping("/categories")
    @PreAuthorize(MANAGE)
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<Category> createCategory(Authentication caller, @Valid @RequestBody CategoryWrite input) {
        return ApiResponse.ok(catalog.createCategory(actor(caller), input));
    }

    @PatchMapping("/categories/{id}")
    @PreAuthorize(MANAGE)
    ApiResponse<Category> updateCategory(Authentication caller, @PathVariable long id, @RequestBody ObjectNode input) {
        return ApiResponse.ok(catalog.updateCategory(actor(caller), id, input));
    }

    @DeleteMapping("/categories/{id}")
    @PreAuthorize(MANAGE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteCategory(Authentication caller, @PathVariable long id) {
        catalog.deleteCategory(actor(caller), id);
    }

    @GetMapping("/suppliers")
    @PreAuthorize(CATALOG)
    PageResponse<Supplier> suppliers(@RequestParam(required = false) String q,
        @RequestParam(required = false) Boolean isActive, @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int pageSize) {
        return catalog.suppliers(q, isActive, page, pageSize);
    }

    @GetMapping("/suppliers/{id}")
    @PreAuthorize(CATALOG)
    ApiResponse<Supplier> supplier(@PathVariable long id) {
        return ApiResponse.ok(catalog.supplier(id));
    }

    @PostMapping("/suppliers")
    @PreAuthorize(MANAGE)
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<Supplier> createSupplier(Authentication caller, @Valid @RequestBody SupplierWrite input) {
        return ApiResponse.ok(catalog.createSupplier(actor(caller), input));
    }

    @PatchMapping("/suppliers/{id}")
    @PreAuthorize(MANAGE)
    ApiResponse<Supplier> updateSupplier(Authentication caller, @PathVariable long id, @RequestBody ObjectNode input) {
        return ApiResponse.ok(catalog.updateSupplier(actor(caller), id, input));
    }

    @DeleteMapping("/suppliers/{id}")
    @PreAuthorize(MANAGE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteSupplier(Authentication caller, @PathVariable long id) {
        catalog.deleteSupplier(actor(caller), id);
    }

    @GetMapping("/products")
    @PreAuthorize(CATALOG)
    PageResponse<Product> products(@RequestParam(required = false) String q,
        @RequestParam(required = false) Long categoryId, @RequestParam(required = false) Boolean isActive,
        @RequestParam(required = false) Boolean lowStock, @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int pageSize) {
        return catalog.products(q, categoryId, isActive, lowStock, page, pageSize);
    }

    @GetMapping("/products/{id}")
    @PreAuthorize(CATALOG)
    ApiResponse<Product> product(@PathVariable long id) {
        return ApiResponse.ok(catalog.product(id));
    }

    @PostMapping("/products")
    @PreAuthorize(MANAGE)
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<Product> createProduct(Authentication caller, @Valid @RequestBody ProductWrite input) {
        return ApiResponse.ok(catalog.createProduct(actor(caller), input));
    }

    @PatchMapping("/products/{id}")
    @PreAuthorize(MANAGE)
    ApiResponse<Product> updateProduct(Authentication caller, @PathVariable long id, @RequestBody ObjectNode input) {
        return ApiResponse.ok(catalog.updateProduct(actor(caller), id, input));
    }

    @DeleteMapping("/products/{id}")
    @PreAuthorize(MANAGE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteProduct(Authentication caller, @PathVariable long id) {
        catalog.deleteProduct(actor(caller), id);
    }

    @GetMapping("/inventory-transactions")
    @PreAuthorize(INVENTORY)
    PageResponse<Movement> movements(@RequestParam(required = false) Long productId,
        @RequestParam(required = false) Long lotId, @RequestParam(required = false) MovementType type,
        @RequestParam(required = false) String from, @RequestParam(required = false) String to,
        @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize) {
        return inventory.list(productId, lotId, type, from, to, page, pageSize);
    }

    @PostMapping("/inventory-transactions")
    @PreAuthorize(INVENTORY)
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<List<Movement>> createMovement(Authentication caller, @Valid @RequestBody MovementWrite input) {
        return ApiResponse.ok(inventory.create(actor(caller), input));
    }

    @GetMapping("/pos-orders")
    @PreAuthorize(POS)
    PageResponse<Order> orders(@RequestParam(required = false) OrderStatus status, @RequestParam(required = false) Long memberId,
        @RequestParam(required = false) String from, @RequestParam(required = false) String to,
        @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize) {
        return orders.list(status, memberId, from, to, page, pageSize);
    }

    @GetMapping("/pos-orders/{id}")
    @PreAuthorize(POS)
    ApiResponse<Order> order(@PathVariable long id) {
        return ApiResponse.ok(orders.get(id));
    }

    @PostMapping("/pos-orders")
    @PreAuthorize(POS)
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<Order> createOrder(Authentication caller, @Valid @RequestBody OrderWrite input) {
        return ApiResponse.ok(orders.create(actor(caller), input));
    }

    @PostMapping("/pos-orders/{id}/cancellations")
    @PreAuthorize(POS)
    ApiResponse<Order> cancelOrder(Authentication caller, @PathVariable long id,
        @Valid @RequestBody(required = false) CancelOrder input) {
        return ApiResponse.ok(orders.cancel(actor(caller), id, input == null ? null : input.reason()));
    }

    private static long actor(Authentication caller) {
        return PhaseActor.from(caller).userId();
    }
}
