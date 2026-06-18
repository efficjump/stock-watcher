package com.stockwatcher.repository;

import com.stockwatcher.domain.StockTarget;
import com.stockwatcher.domain.TradeExecutionLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TradeExecutionLogRepository extends JpaRepository<TradeExecutionLog, Long> {
    List<TradeExecutionLog> findTop60ByStockTargetOrderByExecutedAtDesc(StockTarget stockTarget);

    List<TradeExecutionLog> findByStockTargetOrderByExecutedAtAsc(StockTarget stockTarget);

    Optional<TradeExecutionLog> findByIdAndStockTarget(Long id, StockTarget stockTarget);

    void deleteByStockTarget(StockTarget stockTarget);
}
