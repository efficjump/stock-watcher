package com.stockwatcher.repository;

import com.stockwatcher.domain.ThemeResearchRun;
import com.stockwatcher.domain.ThemeWatch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ThemeResearchRunRepository extends JpaRepository<ThemeResearchRun, Long> {
    List<ThemeResearchRun> findTop20ByThemeWatchOrderByCreatedAtDesc(ThemeWatch themeWatch);

    List<ThemeResearchRun> findTop80ByThemeWatch_Owner_IdOrderByCreatedAtDesc(Long ownerId);

    void deleteByThemeWatch(ThemeWatch themeWatch);
}
