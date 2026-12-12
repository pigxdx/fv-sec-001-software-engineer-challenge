package vn.flinters.adagg.engine.simple;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import vn.flinters.adagg.engine.Aggregator;
import vn.flinters.adagg.input.Column;
import vn.flinters.adagg.input.CsvHeader;
import vn.flinters.adagg.model.AggregationResult;
import vn.flinters.adagg.model.CampaignTotals;
import vn.flinters.adagg.model.RejectReason;
import vn.flinters.adagg.model.RejectStats;

public final class SimpleAggregator implements Aggregator {

    private static final int FIELD_COUNT = 6;

    @Override
    public AggregationResult aggregate(Path input, CsvHeader header) throws IOException {
        Map<String, MutableTotals> map = new HashMap<>();
        RejectStats rejects = new RejectStats();
        long acceptedRows = 0;
        int[] colIdx = header.columnIndex();

        try (InputStream raw = Files.newInputStream(input)) {
            raw.skipNBytes(header.dataOffset());
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(raw, StandardCharsets.UTF_8))) {
                long lineNumber = 1;
                String line;
                while ((line = reader.readLine()) != null) {
                    lineNumber++;
                    if (line.isEmpty()) {
                        continue;
                    }

                    String[] fields = splitByComma(line);
                    if (fields == null) {
                        reject(rejects, RejectReason.WRONG_FIELD_COUNT, lineNumber, line);
                        continue;
                    }

                    String campaignId = fields[colIdx[Column.CAMPAIGN_ID.ordinal()]];
                    if (!isValidCampaignId(campaignId)) {
                        reject(rejects, RejectReason.INVALID_CAMPAIGN_ID, lineNumber, line);
                        continue;
                    }

                    String date = fields[colIdx[Column.DATE.ordinal()]];
                    if (!isValidDate(date)) {
                        reject(rejects, RejectReason.INVALID_DATE, lineNumber, line);
                        continue;
                    }

                    String impressionsStr = fields[colIdx[Column.IMPRESSIONS.ordinal()]];
                    if (!isValidUint15(impressionsStr)) {
                        reject(rejects, RejectReason.INVALID_IMPRESSIONS, lineNumber, line);
                        continue;
                    }

                    String clicksStr = fields[colIdx[Column.CLICKS.ordinal()]];
                    if (!isValidUint15(clicksStr)) {
                        reject(rejects, RejectReason.INVALID_CLICKS, lineNumber, line);
                        continue;
                    }

                    String spendStr = fields[colIdx[Column.SPEND.ordinal()]];
                    if (!isValidSpend(spendStr)) {
                        reject(rejects, RejectReason.INVALID_SPEND, lineNumber, line);
                        continue;
                    }

                    String conversionsStr = fields[colIdx[Column.CONVERSIONS.ordinal()]];
                    if (!isValidUint15(conversionsStr)) {
                        reject(rejects, RejectReason.INVALID_CONVERSIONS, lineNumber, line);
                        continue;
                    }

                    long impressions = Long.parseLong(impressionsStr);
                    long clicks = Long.parseLong(clicksStr);
                    BigDecimal spend = new BigDecimal(spendStr);
                    long conversions = Long.parseLong(conversionsStr);

                    MutableTotals acc = map.computeIfAbsent(campaignId, k -> new MutableTotals());
                    acc.impressions = Math.addExact(acc.impressions, impressions);
                    acc.clicks = Math.addExact(acc.clicks, clicks);
                    acc.spend = acc.spend.add(spend);
                    acc.conversions = Math.addExact(acc.conversions, conversions);
                    acceptedRows++;
                }
            }
        }

        List<CampaignTotals> campaigns = new ArrayList<>(map.size());
        for (Map.Entry<String, MutableTotals> entry : map.entrySet()) {
            MutableTotals acc = entry.getValue();
            long spendMicros = acc.spend.movePointRight(6).longValueExact();
            campaigns.add(new CampaignTotals(
                    entry.getKey(),
                    acc.impressions,
                    acc.clicks,
                    spendMicros,
                    acc.conversions));
        }
        campaigns.sort(Comparator.comparing(CampaignTotals::campaignId));

        return new AggregationResult(List.copyOf(campaigns), acceptedRows, rejects);
    }

    private static void reject(RejectStats rejects, RejectReason reason, long lineNumber, String line) {
        rejects.record(reason, lineNumber, "line", () -> line);
    }

    private static String[] splitByComma(String line) {
        String[] fields = new String[FIELD_COUNT];
        int start = 0;
        int fieldIdx = 0;
        int len = line.length();

        for (int i = 0; i < len; i++) {
            if (line.charAt(i) == ',') {
                if (fieldIdx >= FIELD_COUNT - 1) {
                    return null;
                }
                fields[fieldIdx++] = line.substring(start, i);
                start = i + 1;
            }
        }

        if (fieldIdx != FIELD_COUNT - 1) {
            return null;
        }
        fields[fieldIdx] = line.substring(start);
        return fields;
    }

    private static boolean isValidCampaignId(String s) {
        if (s.isEmpty()) {
            return false;
        }
        int utf8Len = s.getBytes(StandardCharsets.UTF_8).length;
        return utf8Len >= 1 && utf8Len <= 64;
    }

    private static boolean isValidDate(String s) {
        if (s.length() != 10) {
            return false;
        }
        if (s.charAt(4) != '-' || s.charAt(7) != '-') {
            return false;
        }
        for (int i = 0; i < 10; i++) {
            if (i == 4 || i == 7) {
                continue;
            }
            if (!isAsciiDigit(s.charAt(i))) {
                return false;
            }
        }
        int month = (s.charAt(5) - '0') * 10 + (s.charAt(6) - '0');
        int day = (s.charAt(8) - '0') * 10 + (s.charAt(9) - '0');
        return month >= 1 && month <= 12 && day >= 1 && day <= 31;
    }

    private static boolean isValidUint15(String s) {
        int len = s.length();
        if (len < 1 || len > 15) {
            return false;
        }
        for (int i = 0; i < len; i++) {
            if (!isAsciiDigit(s.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isValidSpend(String s) {
        int len = s.length();
        if (len == 0) {
            return false;
        }
        int dot = s.indexOf('.');
        if (dot == -1) {
            if (len > 12) {
                return false;
            }
            for (int i = 0; i < len; i++) {
                if (!isAsciiDigit(s.charAt(i))) {
                    return false;
                }
            }
            return true;
        }
        int intLen = dot;
        int fracLen = len - dot - 1;
        if (intLen < 1 || intLen > 12 || fracLen < 1 || fracLen > 6) {
            return false;
        }
        for (int i = 0; i < dot; i++) {
            if (!isAsciiDigit(s.charAt(i))) {
                return false;
            }
        }
        for (int i = dot + 1; i < len; i++) {
            if (!isAsciiDigit(s.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isAsciiDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static final class MutableTotals {
        long impressions;
        long clicks;
        BigDecimal spend = BigDecimal.ZERO;
        long conversions;
    }
}
