package com.stockwatcher.service;

import com.stockwatcher.domain.RecommendationAction;

public record RecommendationThresholds(
        double strongSell,
        double sell,
        double watchSell,
        double watchBuy,
        double buy,
        double strongBuy,
        double strongConfidence
) {
    public int level(double score) {
        if (score <= strongSell) {
            return 1;
        }
        if (score <= sell) {
            return 2;
        }
        if (score < buy) {
            return 3;
        }
        if (score < strongBuy) {
            return 4;
        }
        return 5;
    }

    public RecommendationAction action(double score) {
        return switch (level(score)) {
            case 1 -> RecommendationAction.STRONG_SELL;
            case 2 -> RecommendationAction.SELL;
            case 4 -> RecommendationAction.BUY;
            case 5 -> RecommendationAction.STRONG_BUY;
            default -> RecommendationAction.HOLD;
        };
    }

    public String recommendationText(double score) {
        if (score >= strongBuy) {
            return "강한 매수";
        }
        if (score >= buy) {
            return "매수";
        }
        if (score >= watchBuy) {
            return "매수 관심";
        }
        if (score <= strongSell) {
            return "강한 매도";
        }
        if (score <= sell) {
            return "매도";
        }
        if (score <= watchSell) {
            return "매도 주의";
        }
        return "중립";
    }

    public String nowAction(double score, double confidence) {
        if (score >= strongBuy && confidence >= strongConfidence) {
            return "BUY_NOW";
        }
        if (score >= buy) {
            return "BUY_ON_PULLBACK";
        }
        if (score >= watchBuy) {
            return "BUY_WATCH";
        }
        if (score <= strongSell && confidence >= strongConfidence) {
            return "SELL_NOW";
        }
        if (score <= sell) {
            return "SELL_OR_AVOID";
        }
        if (score <= watchSell) {
            return "SELL_WATCH";
        }
        return "WAIT";
    }

    public String actionLabel(String action) {
        return switch (action) {
            case "BUY_NOW" -> "지금 매수 우위";
            case "BUY_ON_PULLBACK" -> "눌림 매수 대기";
            case "BUY_WATCH" -> "매수 관심";
            case "SELL_WATCH" -> "매도 주의";
            case "SELL_OR_AVOID" -> "매수 보류/비중 축소";
            case "SELL_NOW" -> "지금 매도 우위";
            default -> "관망";
        };
    }

    public String marketBias(double score) {
        if (score >= strongBuy) {
            return "상승 우위";
        }
        if (score >= buy) {
            return "상승 관찰";
        }
        if (score >= watchBuy) {
            return "상승 관심";
        }
        if (score <= strongSell) {
            return "하락 우위";
        }
        if (score <= sell) {
            return "하락 관찰";
        }
        if (score <= watchSell) {
            return "하락 주의";
        }
        return "중립";
    }

    public boolean isTradeSignal(double score) {
        return score >= buy || score <= sell;
    }

    public boolean isBullishSignal(double score) {
        return score >= watchBuy;
    }

    public boolean isBearishSignal(double score) {
        return score <= watchSell;
    }
}
