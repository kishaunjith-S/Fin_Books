package com.finbooks.expense;

import java.net.URI;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/expense-categories")
public class ExpenseCategoryController {

    private final ExpenseCategoryService categoryService;

    public ExpenseCategoryController(ExpenseCategoryService categoryService) {
        this.categoryService = categoryService;
    }

    /** GET /api/expense-categories?active=true (optional): the whole list, by name. */
    @GetMapping
    public List<ExpenseCategoryResponse> listCategories(@RequestParam(required = false) Boolean active) {
        return categoryService.listCategories(active);
    }

    @PostMapping
    public ResponseEntity<ExpenseCategoryResponse> createCategory(@Valid @RequestBody ExpenseCategoryRequest request) {
        ExpenseCategoryResponse created = categoryService.createCategory(request);
        return ResponseEntity.created(URI.create("/api/expense-categories/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    public ExpenseCategoryResponse renameCategory(@PathVariable Long id, @Valid @RequestBody ExpenseCategoryRequest request) {
        return categoryService.renameCategory(id, request);
    }

    @PostMapping("/{id}/deactivate")
    public ExpenseCategoryResponse deactivateCategory(@PathVariable Long id) {
        return categoryService.deactivateCategory(id);
    }

    @PostMapping("/{id}/activate")
    public ExpenseCategoryResponse activateCategory(@PathVariable Long id) {
        return categoryService.activateCategory(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCategory(@PathVariable Long id) {
        categoryService.deleteCategory(id);
    }
}
