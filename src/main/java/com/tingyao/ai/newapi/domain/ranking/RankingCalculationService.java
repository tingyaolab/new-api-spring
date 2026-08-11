package com.tingyao.ai.newapi.domain.ranking;

import com.tingyao.ai.newapi.domain.ranking.model.RankingModelMetadata;
import com.tingyao.ai.newapi.domain.ranking.model.RankingPeriod;
import com.tingyao.ai.newapi.domain.ranking.model.RankingVendorAggregate;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.projection.RankingQuotaBucketRow;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.projection.RankingQuotaTotalRow;
import com.tingyao.ai.newapi.web.dto.ranking.ModelHistoryModelView;
import com.tingyao.ai.newapi.web.dto.ranking.ModelHistoryPointView;
import com.tingyao.ai.newapi.web.dto.ranking.ModelHistoryView;
import com.tingyao.ai.newapi.web.dto.ranking.RankedModelView;
import com.tingyao.ai.newapi.web.dto.ranking.RankedVendorView;
import com.tingyao.ai.newapi.web.dto.ranking.RankingMoverView;
import com.tingyao.ai.newapi.web.dto.ranking.RankingsView;
import com.tingyao.ai.newapi.web.dto.ranking.VendorShareHistoryView;
import com.tingyao.ai.newapi.web.dto.ranking.VendorSharePointView;
import com.tingyao.ai.newapi.web.dto.ranking.VendorShareVendorView;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** 按 Go 排行榜规则组装六类响应数据。 */
@Service
public class RankingCalculationService {

    private static final int LEADERBOARD_LIMIT = 20;
    private static final int HISTORY_LIMIT = 10;
    private static final int VENDOR_LIMIT = 5;
    private static final int MOVER_LIMIT = 6;
    private static final String OTHERS = "Others";
    private static final String UNKNOWN_VENDOR = "Unknown";

    public RankingsView build(List<RankingQuotaTotalRow> currentTotals,
                              List<RankingQuotaBucketRow> currentBuckets,
                              List<RankingQuotaTotalRow> previousTotals,
                              Map<String, RankingModelMetadata> metadata,
                              RankingPeriod period) {
        // 上期排名与用量同时参与排名变化和同比增长计算。
        long totalTokens = sumTokens(currentTotals);
        Map<String, Integer> previousRanks = buildPreviousRanks(previousTotals);
        Map<String, Long> previousTokens = buildTokenMap(previousTotals);

        List<RankedModelView> allModels = buildModels(
                currentTotals, totalTokens, previousRanks, previousTokens, metadata);
        List<RankedVendorView> vendors = buildVendors(
                currentTotals, previousTotals, totalTokens, metadata);
        List<RankingMoverView> movers = buildMovers(allModels, true);
        List<RankingMoverView> droppers = buildMovers(allModels, false);
        ModelHistoryView modelHistory = buildModelHistory(currentBuckets, currentTotals, metadata, period);
        VendorShareHistoryView vendorHistory = buildVendorHistory(
                currentBuckets, vendors, totalTokens, metadata, period);

        return new RankingsView(
                limit(allModels, LEADERBOARD_LIMIT),
                vendors,
                movers,
                droppers,
                modelHistory,
                vendorHistory
        );
    }

    private List<RankedModelView> buildModels(List<RankingQuotaTotalRow> totals,
                                              long totalTokens,
                                              Map<String, Integer> previousRanks,
                                              Map<String, Long> previousTokens,
                                              Map<String, RankingModelMetadata> metadata) {
        List<RankedModelView> result = new ArrayList<>();
        for (int index = 0; index < totals.size(); index++) {
            RankingQuotaTotalRow row = totals.get(index);
            long tokens = value(row.getTotalTokens());
            RankingModelMetadata modelMetadata = metadata(row.getModelName(), metadata);
            result.add(new RankedModelView(
                    index + 1,
                    previousRanks.get(row.getModelName()),
                    row.getModelName(),
                    modelMetadata.getVendor(),
                    modelMetadata.getVendorIcon(),
                    "all",
                    tokens,
                    ratio(tokens, totalTokens),
                    growth(tokens, previousTokens.getOrDefault(row.getModelName(), 0L))
            ));
        }
        return result;
    }

    private List<RankedVendorView> buildVendors(List<RankingQuotaTotalRow> currentTotals,
                                                List<RankingQuotaTotalRow> previousTotals,
                                                long totalTokens,
                                                Map<String, RankingModelMetadata> metadata) {
        // 当前与上期数据汇入同一供应商聚合，避免两次映射结果不一致。
        Map<String, RankingVendorAggregate> aggregates = new LinkedHashMap<>();
        for (RankingQuotaTotalRow row : currentTotals) {
            RankingModelMetadata modelMetadata = metadata(row.getModelName(), metadata);
            RankingVendorAggregate aggregate = aggregates.computeIfAbsent(
                    modelMetadata.getVendor(),
                    ignored -> new RankingVendorAggregate(
                            modelMetadata.getVendor(), modelMetadata.getVendorIcon())
            );
            aggregate.addCurrent(row.getModelName(), value(row.getTotalTokens()), modelMetadata.getVendorIcon());
        }
        for (RankingQuotaTotalRow row : previousTotals) {
            RankingModelMetadata modelMetadata = metadata(row.getModelName(), metadata);
            RankingVendorAggregate aggregate = aggregates.computeIfAbsent(
                    modelMetadata.getVendor(),
                    ignored -> new RankingVendorAggregate(
                            modelMetadata.getVendor(), modelMetadata.getVendorIcon())
            );
            aggregate.addPrevious(value(row.getTotalTokens()));
        }

        List<RankingVendorAggregate> sortedAggregates = new ArrayList<>(aggregates.values());
        sortedAggregates.removeIf(aggregate -> aggregate.getTotalTokens() <= 0);
        sortedAggregates.sort(Comparator.comparingLong(RankingVendorAggregate::getTotalTokens)
                .reversed()
                .thenComparing(RankingVendorAggregate::getName));

        List<RankedVendorView> result = new ArrayList<>();
        for (int index = 0; index < sortedAggregates.size(); index++) {
            RankingVendorAggregate aggregate = sortedAggregates.get(index);
            result.add(new RankedVendorView(
                    index + 1,
                    aggregate.getName(),
                    aggregate.getIcon(),
                    aggregate.getTotalTokens(),
                    ratio(aggregate.getTotalTokens(), totalTokens),
                    growth(aggregate.getTotalTokens(), aggregate.getPreviousTokens()),
                    aggregate.getModels().size(),
                    aggregate.getTopModel()
            ));
        }
        return result;
    }

    private List<RankingMoverView> buildMovers(List<RankedModelView> models, boolean rising) {
        List<RankingMoverView> result = new ArrayList<>();
        for (RankedModelView model : models) {
            // 新入榜模型没有上期排名，不进入涨跌榜。
            if (model.getPreviousRank() == null) {
                continue;
            }
            int delta = model.getPreviousRank() - model.getRank();
            if ((rising && delta <= 0) || (!rising && delta >= 0)) {
                continue;
            }
            result.add(new RankingMoverView(
                    model.getModelName(), model.getVendor(), model.getVendorIcon(),
                    delta, model.getRank(), model.getGrowthPct()));
        }
        Comparator<RankingMoverView> comparator = Comparator.comparingInt(RankingMoverView::getRankDelta);
        if (rising) {
            comparator = comparator.reversed()
                    .thenComparing(Comparator.comparingDouble(RankingMoverView::getGrowthPct).reversed());
        } else {
            comparator = comparator.thenComparingDouble(RankingMoverView::getGrowthPct);
        }
        result.sort(comparator);
        return limit(result, MOVER_LIMIT);
    }

    private ModelHistoryView buildModelHistory(List<RankingQuotaBucketRow> buckets,
                                               List<RankingQuotaTotalRow> totals,
                                               Map<String, RankingModelMetadata> metadata,
                                               RankingPeriod period) {
        // 历史图只保留 Top 10，其余模型合并为 Others。
        Set<String> topModels = new LinkedHashSet<>();
        List<ModelHistoryModelView> models = new ArrayList<>();
        long otherTotal = 0;
        for (int index = 0; index < totals.size(); index++) {
            RankingQuotaTotalRow row = totals.get(index);
            if (index < HISTORY_LIMIT) {
                topModels.add(row.getModelName());
                models.add(new ModelHistoryModelView(
                        row.getModelName(), metadata(row.getModelName(), metadata).getVendor(),
                        value(row.getTotalTokens())));
            } else {
                otherTotal += value(row.getTotalTokens());
            }
        }
        if (otherTotal > 0) {
            models.add(new ModelHistoryModelView(OTHERS, "Various", otherTotal));
        }

        Map<Long, Map<String, Long>> tokensByBucket = new LinkedHashMap<>();
        Set<Long> sortedBuckets = new TreeSet<>();
        for (RankingQuotaBucketRow row : buckets) {
            long bucket = value(row.getBucket());
            String modelName = topModels.contains(row.getModelName()) ? row.getModelName() : OTHERS;
            sortedBuckets.add(bucket);
            tokensByBucket.computeIfAbsent(bucket, ignored -> new LinkedHashMap<>())
                    .merge(modelName, value(row.getTokens()), Long::sum);
        }

        List<ModelHistoryPointView> points = new ArrayList<>();
        for (Long bucket : sortedBuckets) {
            for (ModelHistoryModelView model : models) {
                long tokens = tokensByBucket.get(bucket).getOrDefault(model.getName(), 0L);
                if (tokens > 0) {
                    points.add(new ModelHistoryPointView(
                            formatTimestamp(bucket), formatLabel(bucket, period),
                            model.getName(), model.getVendor(), tokens));
                }
            }
        }
        return new ModelHistoryView(points, models, sortedBuckets.size());
    }

    private VendorShareHistoryView buildVendorHistory(List<RankingQuotaBucketRow> buckets,
                                                       List<RankedVendorView> rankedVendors,
                                                       long totalTokens,
                                                       Map<String, RankingModelMetadata> metadata,
                                                       RankingPeriod period) {
        // 供应商份额图只保留 Top 5，其余供应商合并为 Others。
        Set<String> topVendors = new LinkedHashSet<>();
        List<VendorShareVendorView> vendors = new ArrayList<>();
        long otherTotal = 0;
        for (int index = 0; index < rankedVendors.size(); index++) {
            RankedVendorView vendor = rankedVendors.get(index);
            if (index < VENDOR_LIMIT) {
                topVendors.add(vendor.getVendor());
                vendors.add(new VendorShareVendorView(
                        vendor.getVendor(), vendor.getTotalTokens(), vendor.getShare()));
            } else {
                otherTotal += vendor.getTotalTokens();
            }
        }
        if (otherTotal > 0) {
            vendors.add(new VendorShareVendorView(OTHERS, otherTotal, ratio(otherTotal, totalTokens)));
        }

        Map<Long, Map<String, Long>> tokensByBucket = new LinkedHashMap<>();
        Map<Long, Long> totalsByBucket = new LinkedHashMap<>();
        Set<Long> sortedBuckets = new TreeSet<>();
        for (RankingQuotaBucketRow row : buckets) {
            long bucket = value(row.getBucket());
            String vendor = metadata(row.getModelName(), metadata).getVendor();
            String displayedVendor = topVendors.contains(vendor) ? vendor : OTHERS;
            long tokens = value(row.getTokens());
            sortedBuckets.add(bucket);
            tokensByBucket.computeIfAbsent(bucket, ignored -> new LinkedHashMap<>())
                    .merge(displayedVendor, tokens, Long::sum);
            totalsByBucket.merge(bucket, tokens, Long::sum);
        }

        List<VendorSharePointView> points = new ArrayList<>();
        for (Long bucket : sortedBuckets) {
            for (VendorShareVendorView vendor : vendors) {
                long tokens = tokensByBucket.get(bucket).getOrDefault(vendor.getName(), 0L);
                if (tokens > 0) {
                    points.add(new VendorSharePointView(
                            formatTimestamp(bucket), formatLabel(bucket, period), vendor.getName(),
                            ratio(tokens, totalsByBucket.getOrDefault(bucket, 0L)), tokens));
                }
            }
        }
        return new VendorShareHistoryView(points, vendors, sortedBuckets.size());
    }

    private Map<String, Integer> buildPreviousRanks(List<RankingQuotaTotalRow> rows) {
        Map<String, Integer> result = new LinkedHashMap<>();
        for (int index = 0; index < rows.size(); index++) {
            result.put(rows.get(index).getModelName(), index + 1);
        }
        return result;
    }

    private Map<String, Long> buildTokenMap(List<RankingQuotaTotalRow> rows) {
        Map<String, Long> result = new LinkedHashMap<>();
        for (RankingQuotaTotalRow row : rows) {
            result.put(row.getModelName(), value(row.getTotalTokens()));
        }
        return result;
    }

    private long sumTokens(List<RankingQuotaTotalRow> rows) {
        long total = 0;
        for (RankingQuotaTotalRow row : rows) {
            total += value(row.getTotalTokens());
        }
        return total;
    }

    private RankingModelMetadata metadata(String modelName, Map<String, RankingModelMetadata> metadata) {
        return metadata.getOrDefault(modelName, new RankingModelMetadata(UNKNOWN_VENDOR, ""));
    }

    private double ratio(long value, long total) {
        if (value <= 0 || total <= 0) {
            return 0;
        }
        return round((double) value / total);
    }

    private double growth(long current, long previous) {
        // Go 将上期为零且本期有流量定义为增长 100%。
        if (previous <= 0) {
            return current > 0 ? 100 : 0;
        }
        return round(((double) (current - previous) / previous) * 100);
    }

    private double round(double value) {
        return BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_UP).doubleValue();
    }

    private String formatTimestamp(long bucket) {
        return DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochSecond(bucket).atOffset(ZoneOffset.UTC));
    }

    private String formatLabel(long bucket, RankingPeriod period) {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern(period.getLabelPattern(), Locale.ENGLISH);
        return formatter.format(Instant.ofEpochSecond(bucket).atZone(ZoneId.systemDefault()));
    }

    private long value(Long value) {
        return value == null ? 0 : value;
    }

    private <T> List<T> limit(List<T> rows, int limit) {
        if (rows.size() <= limit) {
            return rows;
        }
        return new ArrayList<>(rows.subList(0, limit));
    }
}
