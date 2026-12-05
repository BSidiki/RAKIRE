package com.rakire.repository;

import com.rakire.domain.enums.GiftCategory;
import com.rakire.domain.monetization.Gift;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GiftRepository extends JpaRepository<Gift, Integer> {

    /** Cadeaux disponibles, du moins cher au plus cher. */
    List<Gift> findByActiveTrueOrderByCoinCostAsc();

    /** Idem, pour une seule catégorie — notamment les cadeaux de réconciliation rakiré. */
    List<Gift> findByActiveTrueAndCategoryOrderByCoinCostAsc(GiftCategory category);
}
