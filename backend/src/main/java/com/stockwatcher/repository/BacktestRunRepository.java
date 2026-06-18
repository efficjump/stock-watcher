package com.stockwatcher.repository;

import com.stockwatcher.domain.BacktestRun;
import com.stockwatcher.domain.StockTarget;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BacktestRunRepository extends JpaRepository<BacktestRun, Long> {
    List<BacktestRun> findTop20ByStockTargetOrderByCreatedAtDesc(StockTarget stockTarget);

    void deleteByStockTarget(StockTarget stockTarget);
}
