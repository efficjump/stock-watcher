package com.stockwatcher.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockwatcher.domain.IndicatorDefinition;
import com.stockwatcher.dto.IndicatorDefinitionRequest;
import com.stockwatcher.dto.IndicatorDefinitionResponse;
import com.stockwatcher.repository.IndicatorDefinitionRepository;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

@Service
public class IndicatorDefinitionService {
    private final IndicatorDefinitionRepository repository;
    private final DtoMapper mapper;
    private final ObjectMapper objectMapper;

    public IndicatorDefinitionService(
            IndicatorDefinitionRepository repository,
            DtoMapper mapper,
            ObjectMapper objectMapper
    ) {
        this.repository = repository;
        this.mapper = mapper;
        this.objectMapper = objectMapper;
    }

    public List<IndicatorDefinitionResponse> list() {
        return repository.findAllByOrderByCategoryAscNameAsc().stream().map(mapper::indicatorDefinition).toList();
    }

    @Transactional
    public IndicatorDefinitionResponse create(IndicatorDefinitionRequest request) {
        String code = normalizeCode(request.code());
        repository.findByCode(code).ifPresent(existing -> {
            throw new IllegalArgumentException("이미 등록된 지표 코드입니다: " + code);
        });
        IndicatorDefinition definition = new IndicatorDefinition();
        apply(definition, request);
        return mapper.indicatorDefinition(repository.save(definition));
    }

    @Transactional
    public IndicatorDefinitionResponse update(Long id, IndicatorDefinitionRequest request) {
        IndicatorDefinition definition = repository.findById(id).orElseThrow(() -> new IllegalArgumentException("지표를 찾을 수 없습니다."));
        apply(definition, request);
        return mapper.indicatorDefinition(repository.save(definition));
    }

    @Transactional
    public void seed(String code, String name, String category, String description, String defaultParamsJson) {
        String normalizedCode = normalizeCode(code);
        if (repository.findByCode(normalizedCode).isPresent()) {
            return;
        }
        IndicatorDefinition definition = new IndicatorDefinition();
        definition.setCode(normalizedCode);
        definition.setName(name);
        definition.setCategory(category);
        definition.setDescription(description);
        definition.setDefaultParamsJson(validateJson(defaultParamsJson));
        definition.setEnabled(true);
        repository.save(definition);
    }

    private void apply(IndicatorDefinition definition, IndicatorDefinitionRequest request) {
        definition.setCode(normalizeCode(request.code()));
        definition.setName(request.name().trim());
        definition.setCategory(blankToDefault(request.category(), "TECHNICAL"));
        definition.setDescription(blankToDefault(request.description(), ""));
        definition.setDefaultParamsJson(validateJson(blankToDefault(request.defaultParamsJson(), "{}")));
        if (request.enabled() != null) {
            definition.setEnabled(request.enabled());
        }
    }

    private String validateJson(String value) {
        try {
            objectMapper.readTree(value);
            return value;
        } catch (Exception exception) {
            throw new IllegalArgumentException("파라미터는 올바른 JSON이어야 합니다.");
        }
    }

    private String normalizeCode(String code) {
        return code.trim().toUpperCase(Locale.ROOT);
    }

    private String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
