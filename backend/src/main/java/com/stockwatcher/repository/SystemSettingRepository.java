package com.stockwatcher.repository;

import com.stockwatcher.domain.SystemSetting;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SystemSettingRepository extends JpaRepository<SystemSetting, String> {
    List<SystemSetting> findAllByOrderByKeyAsc();
}
