package com.stockwatcher.web;

import com.stockwatcher.dto.SystemSettingRequest;
import com.stockwatcher.dto.SystemSettingResponse;
import com.stockwatcher.service.SystemSettingService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/settings")
public class SystemSettingController {
    private final SystemSettingService service;

    public SystemSettingController(SystemSettingService service) {
        this.service = service;
    }

    @GetMapping
    public List<SystemSettingResponse> list() {
        return service.list();
    }

    @PutMapping("/{key}")
    public SystemSettingResponse upsert(
            @PathVariable String key,
            @Valid @RequestBody SystemSettingRequest request
    ) {
        return service.upsert(key, request);
    }
}
