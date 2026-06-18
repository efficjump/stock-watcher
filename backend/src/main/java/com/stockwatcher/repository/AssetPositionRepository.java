package com.stockwatcher.repository;

import com.stockwatcher.domain.AssetPosition;
import com.stockwatcher.domain.StockTarget;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AssetPositionRepository extends JpaRepository<AssetPosition, Long> {
    Optional<AssetPosition> findByStockTarget(StockTarget stockTarget);

    List<AssetPosition> findByStockTarget_Owner_IdAndActiveTrueOrderByStockTarget_SymbolAsc(Long ownerId);

    void deleteByStockTarget(StockTarget stockTarget);
}
