package com.stockwatcher.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "stock-watcher")
public class AppProperties {
    private final Market market = new Market();
    private final Ai ai = new Ai();
    private final Cors cors = new Cors();
    private final Http http = new Http();

    public Market getMarket() {
        return market;
    }

    public Ai getAi() {
        return ai;
    }

    public Cors getCors() {
        return cors;
    }

    public Http getHttp() {
        return http;
    }

    public static class Market {
        private String yahooChartBaseUrl;
        private String yahooSearchBaseUrl;

        public String getYahooChartBaseUrl() {
            return yahooChartBaseUrl;
        }

        public void setYahooChartBaseUrl(String yahooChartBaseUrl) {
            this.yahooChartBaseUrl = yahooChartBaseUrl;
        }

        public String getYahooSearchBaseUrl() {
            return yahooSearchBaseUrl;
        }

        public void setYahooSearchBaseUrl(String yahooSearchBaseUrl) {
            this.yahooSearchBaseUrl = yahooSearchBaseUrl;
        }
    }

    public static class Ai {
        private String llmBaseUrl;
        private String llmModel;
        private String llmApiKey;
        private long requestTimeoutSeconds = 45;

        public String getLlmBaseUrl() {
            return llmBaseUrl;
        }

        public void setLlmBaseUrl(String llmBaseUrl) {
            this.llmBaseUrl = llmBaseUrl;
        }

        public String getLlmModel() {
            return llmModel;
        }

        public void setLlmModel(String llmModel) {
            this.llmModel = llmModel;
        }

        public String getLlmApiKey() {
            return llmApiKey;
        }

        public void setLlmApiKey(String llmApiKey) {
            this.llmApiKey = llmApiKey;
        }

        public long getRequestTimeoutSeconds() {
            return requestTimeoutSeconds;
        }

        public void setRequestTimeoutSeconds(long requestTimeoutSeconds) {
            this.requestTimeoutSeconds = requestTimeoutSeconds;
        }

        public Duration requestTimeout() {
            return Duration.ofSeconds(requestTimeoutSeconds);
        }
    }

    public static class Cors {
        private String allowedOrigins;

        public String getAllowedOrigins() {
            return allowedOrigins;
        }

        public void setAllowedOrigins(String allowedOrigins) {
            this.allowedOrigins = allowedOrigins;
        }
    }

    public static class Http {
        private String userAgent = "StockWatcher";

        public String getUserAgent() {
            return userAgent;
        }

        public void setUserAgent(String userAgent) {
            this.userAgent = userAgent;
        }
    }
}
