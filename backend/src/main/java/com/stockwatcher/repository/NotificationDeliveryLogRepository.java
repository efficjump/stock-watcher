package com.stockwatcher.repository;

import com.stockwatcher.domain.AppUser;
import com.stockwatcher.domain.NotificationDeliveryLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;

public interface NotificationDeliveryLogRepository extends JpaRepository<NotificationDeliveryLog, Long> {
    boolean existsByOwnerAndAlertKeyAndChannelNameAndCreatedAtAfter(AppUser owner, String alertKey, String channelName, Instant createdAt);

    List<NotificationDeliveryLog> findTop50ByOwnerOrderByCreatedAtDesc(AppUser owner);

    @Modifying
    @Query("update NotificationDeliveryLog log set log.owner = :owner where log.owner is null")
    int assignOwnerToUnowned(AppUser owner);
}
