package com.rakire.repository;

import com.rakire.domain.monetization.CoinPackage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CoinPackageRepository extends JpaRepository<CoinPackage, Integer> {

    /** Lots en vente, du moins cher au plus cher. */
    List<CoinPackage> findByActiveTrueOrderByPriceXofAsc();
}
