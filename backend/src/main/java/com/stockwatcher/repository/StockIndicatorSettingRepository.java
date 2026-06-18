package com.stockwatcher.repository;

import com.stockwatcher.domain.IndicatorDefinition;
import com.stockwatcher.domain.StockIndicatorSetting;
import com.stockwatcher.domain.StockTarget;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface StockIndicatorSettingRepository extends JpaRepository<StockIndicatorSetting, Long> {
    List<StockIndicatorSetting> findByStockTargetOrderByIndicatorDefinition_NameAsc(StockTarget stockTarget);

    List<StockIndicatorSetting> findByStockTargetAndEnabledTrueOrderByIndicatorDefinition_NameAsc(StockTarget stockTarget);

    Optional<StockIndicatorSetting> findByStockTargetAndIndicatorDefinition(
            StockTarget stockTarget,
            IndicatorDefinition indicatorDefinition
    );

    void deleteByStockTarget(StockTarget stockTarget);
}
