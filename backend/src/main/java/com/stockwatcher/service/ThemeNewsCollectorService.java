package com.stockwatcher.service;

import com.stockwatcher.domain.StockTarget;
import com.stockwatcher.domain.ThemeWatch;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class ThemeNewsCollectorService {
    static final String DEFAULT_NEWS_LOCALE_PROFILES = String.join(";",
            "hl=ko&gl=KR&ceid=KR:ko",
            "hl=en-US&gl=US&ceid=US:en",
            "hl=en-GB&gl=GB&ceid=GB:en"
    );

    private final RestClient restClient;
    private final SystemSettingService settings;

    public ThemeNewsCollectorService(RestClient restClient, SystemSettingService settings) {
        this.restClient = restClient;
        this.settings = settings;
    }

    public List<ThemeNewsArticle> collect(ThemeWatch theme, List<StockTarget> registeredTargets) {
        return collect(theme, registeredTargets, List.of());
    }

    public List<ThemeNewsArticle> collect(
            ThemeWatch theme,
            List<StockTarget> registeredTargets,
            List<String> expandedQueries
    ) {
        List<QueryRequest> queries = buildQueries(theme, registeredTargets, expandedQueries);
        List<String> localeProfiles = localeProfiles();
        Map<String, ThemeNewsArticle> articles = new LinkedHashMap<>();
        int perQuery = intSetting("research.maxArticlesPerQuery", 8, 1, 30);

        for (QueryRequest query : queries) {
            for (String localeProfile : localeProfiles) {
                for (ThemeNewsArticle article : fetch(query, perQuery, localeProfile)) {
                    String key = article.url() == null || article.url().isBlank()
                            ? article.title().toLowerCase(Locale.ROOT)
                            : article.url();
                    articles.putIfAbsent(key, article);
                }
            }
        }

        return List.copyOf(articles.values());
    }

    private List<QueryRequest> buildQueries(
            ThemeWatch theme,
            List<StockTarget> registeredTargets,
            List<String> expandedQueries
    ) {
        String baseQuery = firstNonBlank(theme.getQuery(), theme.getName());
        List<QueryRequest> queries = new ArrayList<>();
        addQuery(queries, baseQuery, null);

        int maxExpandedQueries = intSetting("research.maxExpandedSearchQueries", 8, 0, 50);
        safeList(expandedQueries).stream()
                .limit(maxExpandedQueries)
                .forEach(query -> addQuery(queries, query, null));

        int maxRegistered = intSetting("research.maxRegisteredStockQueries", 20, 0, 200);
        safeList(registeredTargets).stream()
                .filter(StockTarget::isActive)
                .limit(maxRegistered)
                .forEach(target -> addQuery(queries,
                        "%s %s %s".formatted(baseQuery, target.getSymbol(), nullToEmpty(target.getName())).trim(),
                        target.getSymbol()
                ));
        return queries;
    }

    private void addQuery(List<QueryRequest> queries, String text, String matchedSymbol) {
        String normalized = normalizeSearchText(text);
        if (normalized == null) {
            return;
        }
        boolean exists = queries.stream().anyMatch(query -> query.text().equalsIgnoreCase(normalized));
        if (!exists) {
            queries.add(new QueryRequest(normalized, matchedSymbol));
        }
    }

    private List<ThemeNewsArticle> fetch(QueryRequest query, int limit, String localeParams) {
        String baseUrl = settings.value("research.newsSearchBaseUrl", "https://news.google.com/rss/search");
        if (baseUrl == null || baseUrl.isBlank()) {
            return List.of();
        }
        String searchQuery = withSuffix(query.text());
        UriComponentsBuilder builder = UriComponentsBuilder
                .fromUriString(baseUrl)
                .queryParam("q", searchQuery);
        applyLocaleParams(builder, localeParams);

        try {
            String xml = restClient.get()
                    .uri(builder.build().toUriString())
                    .retrieve()
                    .body(String.class);
            if (xml == null || xml.isBlank()) {
                return List.of();
            }
            return parse(xml, limit, query.matchedSymbol());
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private List<ThemeNewsArticle> parse(String xml, int limit, String matchedSymbol) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        Document document = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
        NodeList items = document.getElementsByTagName("item");
        List<ThemeNewsArticle> articles = new ArrayList<>();

        for (int i = 0; i < items.getLength() && articles.size() < limit; i++) {
            Node node = items.item(i);
            if (!(node instanceof Element item)) {
                continue;
            }
            String title = childText(item, "title");
            if (title == null || title.isBlank()) {
                continue;
            }
            articles.add(new ThemeNewsArticle(
                    title,
                    childText(item, "source"),
                    childText(item, "link"),
                    parsePublishedAt(childText(item, "pubDate")),
                    stripHtml(childText(item, "description")),
                    matchedSymbol
            ));
        }
        return articles;
    }

    private String childText(Element element, String tagName) {
        NodeList nodes = element.getElementsByTagName(tagName);
        if (nodes.getLength() == 0) {
            return null;
        }
        String value = nodes.item(0).getTextContent();
        return value == null || value.isBlank() ? null : value.trim();
    }

    private Instant parsePublishedAt(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
        } catch (Exception ignored) {
            return null;
        }
    }

    private String stripHtml(String value) {
        if (value == null) {
            return null;
        }
        String stripped = value
                .replaceAll("<[^>]+>", " ")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replaceAll("\\s+", " ")
                .trim();
        return stripped.isBlank() ? null : stripped;
    }

    private void applyLocaleParams(UriComponentsBuilder builder, String localeParams) {
        for (String pair : localeParams.split("&")) {
            if (pair.isBlank()) {
                continue;
            }
            int separator = pair.indexOf('=');
            if (separator <= 0) {
                continue;
            }
            builder.queryParam(pair.substring(0, separator).trim(), pair.substring(separator + 1).trim());
        }
    }

    private List<String> localeProfiles() {
        List<String> profiles = new ArrayList<>();
        profiles.addAll(parseLocaleProfiles(settings.value("research.newsLocaleParams", "")));
        profiles.addAll(parseLocaleProfiles(settings.value("research.newsLocaleProfiles", DEFAULT_NEWS_LOCALE_PROFILES)));

        Set<String> distinct = new LinkedHashSet<>();
        for (String profile : profiles) {
            distinct.add(profile);
        }
        if (distinct.isEmpty()) {
            distinct.addAll(parseLocaleProfiles(DEFAULT_NEWS_LOCALE_PROFILES));
        }
        int maxProfiles = intSetting("research.maxNewsLocaleProfiles", 5, 1, 20);
        return distinct.stream().limit(maxProfiles).toList();
    }

    private List<String> parseLocaleProfiles(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        List<String> profiles = new ArrayList<>();
        for (String profile : value.split("[;\\r\\n]+")) {
            String trimmed = profile.trim();
            if (!trimmed.isBlank() && trimmed.contains("=")) {
                profiles.add(trimmed);
            }
        }
        return profiles;
    }

    private String withSuffix(String query) {
        String suffix = settings.value("research.newsQuerySuffix", "when:7d");
        if (suffix == null || suffix.isBlank()) {
            return query;
        }
        return "%s %s".formatted(query, suffix.trim());
    }

    private String normalizeSearchText(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.replaceAll("\\s+", " ").trim();
        return normalized.isBlank() ? null : normalized;
    }

    private int intSetting(String key, int fallback, int min, int max) {
        try {
            int value = Integer.parseInt(settings.value(key, String.valueOf(fallback)));
            return Math.max(min, Math.min(max, value));
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private <T> List<T> safeList(List<T> values) {
        return values == null ? List.of() : values;
    }

    private String firstNonBlank(String first, String second) {
        return first == null || first.isBlank() ? second : first;
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private record QueryRequest(String text, String matchedSymbol) {
    }
}
