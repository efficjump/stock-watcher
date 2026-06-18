package com.stockwatcher.repository;

import com.stockwatcher.domain.StockTarget;
import com.stockwatcher.domain.StrategyTuningRun;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface StrategyTuningRunRepository extends JpaRepository<StrategyTuningRun, Long> {
    List<StrategyTuningRun> findTop10ByStockTargetOrderByCreatedAtDesc(StockTarget stockTarget);

    Optional<StrategyTuningRun> findByIdAndStockTarget(Long id, StockTarget stockTarget);

    void deleteByStockTarget(StockTarget stockTarget);
}
