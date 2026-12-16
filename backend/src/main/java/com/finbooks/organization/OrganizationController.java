package com.finbooks.organization;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/**
 * HTTP endpoints for the current organization's profile.
 * Singular path with no id: the backend decides which organization you get.
 */
@RestController
@RequestMapping("/api/organization")
public class OrganizationController {

    private final OrganizationService organizationService;

    public OrganizationController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @GetMapping
    public OrganizationResponse getCurrentOrganization() {
        return organizationService.getCurrentOrganization();
    }

    @PutMapping
    public OrganizationResponse updateCurrentOrganization(@Valid @RequestBody UpdateOrganizationRequest request) {
        return organizationService.updateCurrentOrganization(request);
    }
}
