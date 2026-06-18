package com.stockwatcher.repository;

import com.stockwatcher.domain.AppUser;
import com.stockwatcher.domain.StockTarget;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface StockTargetRepository extends JpaRepository<StockTarget, Long> {
    Optional<StockTarget> findByOwnerAndSymbol(AppUser owner, String symbol);

    Optional<StockTarget> findByIdAndOwner(Long id, AppUser owner);

    List<StockTarget> findByActiveTrueOrderBySymbolAsc();

    List<StockTarget> findByOwnerAndActiveTrueOrderBySymbolAsc(AppUser owner);

    List<StockTarget> findAllByOwnerOrderBySymbolAsc(AppUser owner);

    @Modifying
    @Query("update StockTarget target set target.owner = :owner where target.owner is null")
    int assignOwnerToUnowned(AppUser owner);
}
