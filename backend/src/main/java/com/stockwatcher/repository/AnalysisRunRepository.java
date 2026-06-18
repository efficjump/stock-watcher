package com.stockwatcher.repository;

import com.stockwatcher.domain.AnalysisRun;
import com.stockwatcher.domain.StockTarget;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AnalysisRunRepository extends JpaRepository<AnalysisRun, Long> {
    List<AnalysisRun> findTop30ByStockTargetOrderByCreatedAtDesc(StockTarget stockTarget);

    void deleteByStockTarget(StockTarget stockTarget);
}
