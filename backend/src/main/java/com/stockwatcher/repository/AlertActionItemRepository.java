package com.stockwatcher.repository;

import com.stockwatcher.domain.AppUser;
import com.stockwatcher.domain.AlertActionItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AlertActionItemRepository extends JpaRepository<AlertActionItem, Long> {
    Optional<AlertActionItem> findByOwnerAndAlertKey(AppUser owner, String alertKey);

    Optional<AlertActionItem> findByIdAndOwner(Long id, AppUser owner);

    List<AlertActionItem> findTop80ByOwnerAndStatusInOrderByUpdatedAtDesc(AppUser owner, List<String> statuses);
}
