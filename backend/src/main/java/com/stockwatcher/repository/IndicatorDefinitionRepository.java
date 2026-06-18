package com.stockwatcher.repository;

import com.stockwatcher.domain.IndicatorDefinition;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface IndicatorDefinitionRepository extends JpaRepository<IndicatorDefinition, Long> {
    Optional<IndicatorDefinition> findByCode(String code);

    List<IndicatorDefinition> findAllByOrderByCategoryAscNameAsc();

    List<IndicatorDefinition> findByEnabledTrueOrderByCategoryAscNameAsc();
}
