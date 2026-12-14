package com.gymmanagement.commerce.food;

import static com.gymmanagement.commerce.food.FoodDtos.*;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.gymmanagement.common.ApiResponse;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.http.HttpStatus;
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
class FoodController {

    private final FoodCatalog catalog;
    private final FoodOrders orders;
    private final FoodInventory inventory;

    FoodController(FoodCatalog catalog, FoodOrders orders, FoodInventory inventory) {
        this.catalog = catalog;
        this.orders = orders;
        this.inventory = inventory;
    }

    @GetMapping("/food-categories")
    PageResponse<Category> categories(@RequestParam(required = false) String q,
        @RequestParam(required = false) Boolean isActive, @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int pageSize, Authentication auth) {
        return catalog.categories(PhaseActor.from(auth), q, isActive, page, pageSize);
    }

    @GetMapping("/food-categories/{id}")
    ApiResponse<Category> category(@PathVariable long id, Authentication auth) {
        return ApiResponse.ok(catalog.category(id, PhaseActor.from(auth)));
    }

    @PostMapping("/food-categories")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<Category> createCategory(@Valid @RequestBody CategoryWrite input, Authentication auth) {
        return ApiResponse.ok(catalog.createCategory(input, PhaseActor.from(auth)));
    }

    @PatchMapping("/food-categories/{id}")
    ApiResponse<Category> patchCategory(@PathVariable long id, @RequestBody ObjectNode input, Authentication auth) {
        return ApiResponse.ok(catalog.updateCategory(id, input, PhaseActor.from(auth)));
    }

    @DeleteMapping("/food-categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteCategory(@PathVariable long id, Authentication auth) {
        catalog.deleteCategory(id, PhaseActor.from(auth));
    }

    @GetMapping("/food-items")
    PageResponse<Item> items(@RequestParam(required = false) String q, @RequestParam(required = false) Long categoryId,
        @RequestParam(required = false) BigDecimal minCalories, @RequestParam(required = false) BigDecimal maxCalories,
        @RequestParam(required = false) Boolean available, @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int pageSize, Authentication auth) {
        return catalog.items(PhaseActor.from(auth), q, categoryId, minCalories, maxCalories, available, page, pageSize);
    }

    @GetMapping("/food-items/{id}")
    ApiResponse<Item> item(@PathVariable long id, Authentication auth) {
        return ApiResponse.ok(catalog.item(id, PhaseActor.from(auth)));
    }

    @PostMapping("/food-items")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<Item> createItem(@Valid @RequestBody ItemWrite input, Authentication auth) {
        return ApiResponse.ok(catalog.createItem(input, PhaseActor.from(auth)));
    }

    @PatchMapping("/food-items/{id}")
    ApiResponse<Item> patchItem(@PathVariable long id, @RequestBody ObjectNode input, Authentication auth) {
        return ApiResponse.ok(catalog.updateItem(id, input, PhaseActor.from(auth)));
    }

    @DeleteMapping("/food-items/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteItem(@PathVariable long id, Authentication auth) {
        catalog.deleteItem(id, PhaseActor.from(auth));
    }

    @GetMapping("/food-inventory-transactions")
    PageResponse<MovementRow> movements(@RequestParam(required = false) Long foodItemId,
        @RequestParam(required = false) Movement type, @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int pageSize, Authentication auth) {
        return inventory.list(PhaseActor.from(auth), foodItemId, type, page, pageSize);
    }

    @PostMapping("/food-inventory-transactions")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<MovementRow> moveStock(@Valid @RequestBody MovementWrite input, Authentication auth) {
        return ApiResponse.ok(inventory.change(PhaseActor.from(auth), input));
    }

    @GetMapping("/food-orders")
    PageResponse<Order> list(@RequestParam(required = false) Long memberId, @RequestParam(required = false) State status,
        @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to,
        @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize, Authentication auth) {
        return orders.list(PhaseActor.from(auth), memberId, status, from, to, page, pageSize);
    }

    @GetMapping("/members/{memberId}/food-orders")
    PageResponse<Order> memberOrders(@PathVariable long memberId, @RequestParam(required = false) State status,
        @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to,
        @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize, Authentication auth) {
        return orders.list(PhaseActor.from(auth), memberId, status, from, to, page, pageSize);
    }

    @GetMapping("/food-orders/{id}")
    ApiResponse<Order> order(@PathVariable long id, Authentication auth) {
        return ApiResponse.ok(orders.get(id, PhaseActor.from(auth)));
    }

    @PostMapping("/food-orders")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<Order> createOrder(@Valid @RequestBody OrderWrite input, Authentication auth) {
        return ApiResponse.ok(orders.create(input, PhaseActor.from(auth)));
    }

    @PostMapping("/food-orders/{id}/status-transitions")
    ApiResponse<Order> transition(@PathVariable long id, @Valid @RequestBody Change input, Authentication auth) {
        return ApiResponse.ok(orders.transition(id, input, PhaseActor.from(auth)));
    }

    @PostMapping("/food-orders/{id}/cancellations")
    ApiResponse<Order> cancel(@PathVariable long id, @Valid @RequestBody(required = false) Cancel input, Authentication auth) {
        return ApiResponse.ok(orders.cancel(id, input, PhaseActor.from(auth)));
    }
}
