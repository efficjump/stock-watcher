package com.stockwatcher.repository;

import com.stockwatcher.domain.AppUser;
import com.stockwatcher.domain.UserSetting;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserSettingRepository extends JpaRepository<UserSetting, Long> {
    Optional<UserSetting> findByOwnerAndKey(AppUser owner, String key);

    List<UserSetting> findAllByOwnerOrderByKeyAsc(AppUser owner);
}
