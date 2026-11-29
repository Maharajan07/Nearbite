package com.nearbite.menu;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MenuCategoryRepository extends JpaRepository<MenuCategory, UUID> {
    List<MenuCategory> findByVendorIdOrderBySortOrderAscCreatedAtAsc(UUID vendorId);
}
