package com.stockwatcher.repository;

import com.stockwatcher.domain.AppUser;
import com.stockwatcher.domain.MarketEvent;
import com.stockwatcher.domain.StockTarget;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface MarketEventRepository extends JpaRepository<MarketEvent, Long> {
    List<MarketEvent> findTop80ByEventAtAfterOrderByEventAtAsc(Instant eventAt);

    List<MarketEvent> findTop80ByStockTarget_Owner_IdAndEventAtAfterOrderByEventAtAsc(Long ownerId, Instant eventAt);

    List<MarketEvent> findTop80ByOwner_IdAndEventAtAfterOrderByEventAtAsc(Long ownerId, Instant eventAt);

    List<MarketEvent> findTop80ByStockTargetAndEventAtAfterOrderByEventAtAsc(StockTarget stockTarget, Instant eventAt);

    Optional<MarketEvent> findByIdAndOwner(Long id, AppUser owner);

    Optional<MarketEvent> findByStockTargetAndTitleAndEventAtAndCategory(
            StockTarget stockTarget,
            String title,
            Instant eventAt,
            String category
    );

    void deleteByStockTarget(StockTarget stockTarget);

    @Modifying
    @Query("update MarketEvent event set event.owner = :owner where event.owner is null")
    int assignOwnerToUnowned(AppUser owner);
}
