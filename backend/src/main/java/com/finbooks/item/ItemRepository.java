package com.finbooks.item;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Database access for items. Every lookup takes an organizationId, so an item
 * is only ever found inside the organization it belongs to.
 */
public interface ItemRepository extends JpaRepository<Item, Long>, JpaSpecificationExecutor<Item> {

    Optional<Item> findByIdAndOrganizationId(Long id, Long organizationId);

    boolean existsByOrganizationIdAndNameIgnoreCase(Long organizationId, String name);

    boolean existsByOrganizationIdAndNameIgnoreCaseAndIdNot(Long organizationId, String name, Long id);

    boolean existsByOrganizationIdAndSkuIgnoreCase(Long organizationId, String sku);

    boolean existsByOrganizationIdAndSkuIgnoreCaseAndIdNot(Long organizationId, String sku, Long id);
}
