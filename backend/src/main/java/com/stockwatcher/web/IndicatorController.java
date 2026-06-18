package com.stockwatcher.web;

import com.stockwatcher.dto.IndicatorDefinitionRequest;
import com.stockwatcher.dto.IndicatorDefinitionResponse;
import com.stockwatcher.service.IndicatorDefinitionService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/indicators")
public class IndicatorController {
    private final IndicatorDefinitionService service;

    public IndicatorController(IndicatorDefinitionService service) {
        this.service = service;
    }

    @GetMapping
    public List<IndicatorDefinitionResponse> list() {
        return service.list();
    }

    @PostMapping
    public IndicatorDefinitionResponse create(@Valid @RequestBody IndicatorDefinitionRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    public IndicatorDefinitionResponse update(
            @PathVariable Long id,
            @Valid @RequestBody IndicatorDefinitionRequest request
    ) {
        return service.update(id, request);
    }
}
