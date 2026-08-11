package com.tingyao.ai.newapi.domain.channel.disable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 状态码范围解析器
 * 对齐 Go setting/operation_setting/status_code_ranges.go 的 ParseHTTPStatusCodeRanges + shouldMatchStatusCodeRanges
 * 支持 "401" 单值、"500-503" 范围、逗号（含中文逗号）分隔
 */
public final class StatusCodeRangeParser {

    private static final int MIN_STATUS = 100;
    private static final int MAX_STATUS = 599;

    private StatusCodeRangeParser() {
    }

    public static List<StatusCodeRange> parse(String input) {
        if (input == null) {
            return List.of();
        }
        String normalized = input.trim().replace('，', ',');
        if (normalized.isEmpty()) {
            return List.of();
        }
        List<StatusCodeRange> ranges = new ArrayList<>();
        List<String> invalidTokens = new ArrayList<>();
        for (String rawSegment : normalized.split(",")) {
            String segment = rawSegment.trim();
            if (segment.isEmpty()) {
                continue;
            }
            StatusCodeRange range = parseToken(segment);
            if (range == null) {
                invalidTokens.add(segment);
                continue;
            }
            ranges.add(range);
        }
        if (!invalidTokens.isEmpty()) {
            throw new StatusCodeRangeParseException(invalidTokens);
        }
        if (ranges.isEmpty()) {
            return List.of();
        }
        // 排序 + 合并相邻区间，便于后续二分或短路判断
        Collections.sort(ranges);
        List<StatusCodeRange> merged = new ArrayList<>();
        StatusCodeRange current = ranges.getFirst();
        for (int index = 1; index < ranges.size(); index++) {
            StatusCodeRange next = ranges.get(index);
            if (next.start() <= current.end() + 1) {
                current = new StatusCodeRange(current.start(), Math.max(current.end(), next.end()));
            } else {
                merged.add(current);
                current = next;
            }
        }
        merged.add(current);
        return merged;
    }

    public static boolean matches(List<StatusCodeRange> ranges, int code) {
        if (code < MIN_STATUS || code > MAX_STATUS) {
            return false;
        }
        for (StatusCodeRange range : ranges) {
            if (code < range.start()) {
                return false;
            }
            if (code <= range.end()) {
                return true;
            }
        }
        return false;
    }

    private static StatusCodeRange parseToken(String rawToken) {
        String token = rawToken.replace(" ", "");
        try {
            if (token.contains("-")) {
                String[] parts = token.split("-", -1);
                if (parts.length != 2 || parts[0].isEmpty() || parts[1].isEmpty()) {
                    return null;
                }
                int start = Integer.parseInt(parts[0]);
                int end = Integer.parseInt(parts[1]);
                if (start > end || start < MIN_STATUS || end > MAX_STATUS) {
                    return null;
                }
                return new StatusCodeRange(start, end);
            }
            int code = Integer.parseInt(token);
            if (code < MIN_STATUS || code > MAX_STATUS) {
                return null;
            }
            return new StatusCodeRange(code, code);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    /**
     * 状态码闭区间 [start, end]
     */
    public static final class StatusCodeRange implements Comparable<StatusCodeRange> {

        private final int start;
        private final int end;

        public StatusCodeRange(int start, int end) {
            this.start = start;
            this.end = end;
        }

        public int start() {
            return start;
        }

        public int end() {
            return end;
        }

        @Override
        public int compareTo(StatusCodeRange other) {
            int cmp = Integer.compare(this.start, other.start);
            return cmp != 0 ? cmp : Integer.compare(this.end, other.end);
        }
    }
}
