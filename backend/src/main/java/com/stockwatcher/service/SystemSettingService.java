package com.stockwatcher.service;

import com.stockwatcher.domain.AppUser;
import com.stockwatcher.domain.SystemSetting;
import com.stockwatcher.domain.UserSetting;
import com.stockwatcher.dto.SystemSettingRequest;
import com.stockwatcher.dto.SystemSettingResponse;
import com.stockwatcher.repository.SystemSettingRepository;
import com.stockwatcher.repository.UserSettingRepository;
import com.stockwatcher.security.CurrentUserService;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Service
public class SystemSettingService {
    private final SystemSettingRepository repository;
    private final UserSettingRepository userSettingRepository;
    private final CurrentUserService currentUserService;

    public SystemSettingService(
            SystemSettingRepository repository,
            UserSettingRepository userSettingRepository,
            CurrentUserService currentUserService
    ) {
        this.repository = repository;
        this.userSettingRepository = userSettingRepository;
        this.currentUserService = currentUserService;
    }

    public List<SystemSettingResponse> list() {
        AppUser owner = currentUserService.requireUser();
        Map<String, SettingView> merged = new LinkedHashMap<>();
        repository.findAllByOrderByKeyAsc()
                .forEach(setting -> merged.put(setting.getKey(), new SettingView(
                        setting.getKey(),
                        setting.getValue(),
                        setting.getDescription(),
                        setting.getCreatedAt(),
                        setting.getUpdatedAt()
                )));
        userSettingRepository.findAllByOwnerOrderByKeyAsc(owner)
                .forEach(setting -> merged.put(setting.getKey(), new SettingView(
                        setting.getKey(),
                        setting.getValue(),
                        firstNonBlank(setting.getDescription(), descriptionFor(setting.getKey(), merged)),
                        setting.getCreatedAt(),
                        setting.getUpdatedAt()
                )));
        return merged.values().stream()
                .map(setting -> new SystemSettingResponse(
                        setting.key(),
                        visibleValue(setting.key(), setting.value()),
                        setting.description(),
                        setting.createdAt(),
                        setting.updatedAt()
                ))
                .toList();
    }

    public String value(String key, String fallback) {
        Optional<String> userValue = userValue(key);
        if (userValue.isPresent()) {
            return userValue.get();
        }
        return repository.findById(key)
                .map(SystemSetting::getValue)
                .filter(value -> !value.isBlank())
                .orElse(fallback);
    }

    public Optional<String> value(String key) {
        Optional<String> userValue = userValue(key);
        if (userValue.isPresent()) {
            return userValue.filter(value -> !value.isBlank());
        }
        return repository.findById(key).map(SystemSetting::getValue).filter(value -> !value.isBlank());
    }

    @Transactional
    public SystemSettingResponse upsert(String key, SystemSettingRequest request) {
        AppUser owner = currentUserService.requireUser();
        SystemSetting global = repository.findById(key).orElse(null);
        UserSetting setting = userSettingRepository.findByOwnerAndKey(owner, key)
                .orElseGet(() -> new UserSetting(owner, key, request.value(), description(global, request.description())));
        setting.setValue(request.value());
        if (request.description() != null) {
            setting.setDescription(request.description());
        }
        UserSetting saved = userSettingRepository.save(setting);
        String description = firstNonBlank(saved.getDescription(), global == null ? null : global.getDescription());
        return new SystemSettingResponse(
                saved.getKey(),
                visibleValue(saved.getKey(), saved.getValue()),
                description,
                saved.getCreatedAt(),
                saved.getUpdatedAt()
        );
    }

    @Transactional
    public void seed(String key, String value, String description) {
        if (repository.existsById(key)) {
            return;
        }
        repository.save(new SystemSetting(key, value, description));
    }

    private Optional<String> userValue(String key) {
        return currentUserService.currentUser()
                .flatMap(owner -> userSettingRepository.findByOwnerAndKey(owner, key))
                .map(UserSetting::getValue);
    }

    private String description(SystemSetting global, String requested) {
        return requested == null && global != null ? global.getDescription() : requested;
    }

    private String descriptionFor(String key, Map<String, SettingView> settings) {
        SettingView setting = settings.get(key);
        return setting == null ? null : setting.description();
    }

    private String visibleValue(String key, String value) {
        return isSecretKey(key) ? "" : value;
    }

    private boolean isSecretKey(String key) {
        String normalized = key == null ? "" : key.toLowerCase(Locale.ROOT);
        return normalized.contains("apikey")
                || normalized.contains("api_key")
                || normalized.contains("secret")
                || normalized.contains("password")
                || normalized.contains("token");
    }

    private String firstNonBlank(String first, String second) {
        return first == null || first.isBlank() ? second : first;
    }

    private record SettingView(
            String key,
            String value,
            String description,
            Instant createdAt,
            Instant updatedAt
    ) {
    }
}
