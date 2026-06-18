package com.stockwatcher.repository;

import com.stockwatcher.domain.MarketDataProviderStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MarketDataProviderStatusRepository extends JpaRepository<MarketDataProviderStatus, String> {
    List<MarketDataProviderStatus> findAllByOrderByProviderNameAsc();
}
