package com.stockwatcher.repository;

import com.stockwatcher.domain.AppUser;
import com.stockwatcher.domain.ThemeWatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ThemeWatchRepository extends JpaRepository<ThemeWatch, Long> {
    Optional<ThemeWatch> findByOwnerAndName(AppUser owner, String name);

    Optional<ThemeWatch> findByIdAndOwner(Long id, AppUser owner);

    List<ThemeWatch> findByEnabledTrueOrderByNameAsc();

    List<ThemeWatch> findByOwnerAndEnabledTrueOrderByNameAsc(AppUser owner);

    List<ThemeWatch> findAllByOwnerOrderByNameAsc(AppUser owner);

    @Modifying
    @Query("update ThemeWatch theme set theme.owner = :owner where theme.owner is null")
    int assignOwnerToUnowned(AppUser owner);
}
