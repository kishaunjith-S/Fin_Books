package com.finbooks.vendor;

import java.net.URI;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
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

import com.finbooks.common.response.PageResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/vendors")
public class VendorController {

    private final VendorService vendorService;

    public VendorController(VendorService vendorService) {
        this.vendorService = vendorService;
    }

    /** GET /api/vendors?search=steel&active=true&page=0&size=20&sort=displayName,asc (all optional). */
    @GetMapping
    public PageResponse<VendorResponse> listVendors(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean active,
            @PageableDefault(size = 20, sort = "displayName") Pageable pageable) {
        return vendorService.listVendors(search, active, pageable);
    }

    @GetMapping("/{id}")
    public VendorResponse getVendor(@PathVariable Long id) {
        return vendorService.getVendor(id);
    }

    @PostMapping
    public ResponseEntity<VendorResponse> createVendor(@Valid @RequestBody VendorRequest request) {
        VendorResponse created = vendorService.createVendor(request);
        return ResponseEntity.created(URI.create("/api/vendors/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    public VendorResponse updateVendor(@PathVariable Long id, @Valid @RequestBody VendorRequest request) {
        return vendorService.updateVendor(id, request);
    }

    @PostMapping("/{id}/deactivate")
    public VendorResponse deactivateVendor(@PathVariable Long id) {
        return vendorService.deactivateVendor(id);
    }

    @PostMapping("/{id}/activate")
    public VendorResponse activateVendor(@PathVariable Long id) {
        return vendorService.activateVendor(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteVendor(@PathVariable Long id) {
        vendorService.deleteVendor(id);
    }
}
