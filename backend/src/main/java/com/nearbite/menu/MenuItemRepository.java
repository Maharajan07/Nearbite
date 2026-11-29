package com.nearbite.menu;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MenuItemRepository extends JpaRepository<MenuItem, UUID> {
    List<MenuItem> findByVendorIdOrderBySortOrderAscCreatedAtAsc(UUID vendorId);

    void deleteByCategoryIdAndVendorId(UUID categoryId, UUID vendorId);
}
