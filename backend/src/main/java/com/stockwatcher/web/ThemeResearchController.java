package com.stockwatcher.web;

import com.stockwatcher.dto.ThemeResearchRunResponse;
import com.stockwatcher.dto.ThemeWatchRequest;
import com.stockwatcher.dto.ThemeWatchResponse;
import com.stockwatcher.service.ThemeResearchService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/themes")
public class ThemeResearchController {
    private final ThemeResearchService themeResearchService;

    public ThemeResearchController(ThemeResearchService themeResearchService) {
        this.themeResearchService = themeResearchService;
    }

    @GetMapping
    public List<ThemeWatchResponse> list() {
        return themeResearchService.list();
    }

    @GetMapping("/{id}")
    public ThemeWatchResponse get(@PathVariable Long id) {
        return themeResearchService.get(id);
    }

    @PostMapping
    public ThemeWatchResponse create(@Valid @RequestBody ThemeWatchRequest request) {
        return themeResearchService.create(request);
    }

    @PutMapping("/{id}")
    public ThemeWatchResponse update(@PathVariable Long id, @Valid @RequestBody ThemeWatchRequest request) {
        return themeResearchService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id) {
        themeResearchService.delete(id);
    }

    @PostMapping("/{id}/analysis")
    public ThemeResearchRunResponse analyze(
            @PathVariable Long id,
            @RequestParam(defaultValue = "true") boolean includeAi
    ) {
        return themeResearchService.analyze(id, includeAi);
    }

    @GetMapping("/{id}/analysis/history")
    public List<ThemeResearchRunResponse> history(@PathVariable Long id) {
        return themeResearchService.history(id);
    }
}
