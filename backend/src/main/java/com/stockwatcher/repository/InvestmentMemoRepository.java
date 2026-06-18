package com.stockwatcher.repository;

import com.stockwatcher.domain.InvestmentMemo;
import com.stockwatcher.domain.StockTarget;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface InvestmentMemoRepository extends JpaRepository<InvestmentMemo, Long> {
    List<InvestmentMemo> findTop30ByStockTargetOrderByCreatedAtDesc(StockTarget stockTarget);

    Optional<InvestmentMemo> findByIdAndStockTarget(Long id, StockTarget stockTarget);

    void deleteByStockTarget(StockTarget stockTarget);
}
