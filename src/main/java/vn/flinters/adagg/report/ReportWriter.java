package vn.flinters.adagg.report;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import vn.flinters.adagg.model.CampaignTotals;

public final class ReportWriter {

    public static final String HEADER =
            "campaign_id,total_impressions,total_clicks,total_spend,total_conversions,CTR,CPA";

    private ReportWriter() {
    }

    public static String formatRow(CampaignTotals t) {
        BigDecimal spend = BigDecimal.valueOf(t.spendMicros(), 6);
        String spendStr = spend.setScale(2, RoundingMode.HALF_UP).toPlainString();
        String ctrStr = t.impressions() == 0
                ? ""
                : BigDecimal.valueOf(t.clicks())
                        .divide(BigDecimal.valueOf(t.impressions()), 4, RoundingMode.HALF_UP)
                        .toPlainString();
        String cpaStr = t.conversions() == 0
                ? ""
                : spend.divide(BigDecimal.valueOf(t.conversions()), 2, RoundingMode.HALF_UP)
                        .toPlainString();

        return escapeCsv(t.campaignId()) + ','
                + t.impressions() + ','
                + t.clicks() + ','
                + spendStr + ','
                + t.conversions() + ','
                + ctrStr + ','
                + cpaStr;
    }

    public static void write(Path file, List<CampaignTotals> rows) throws IOException {
        StringBuilder sb = new StringBuilder(HEADER.length() + 1 + rows.size() * 64);
        sb.append(HEADER).append('\n');
        for (CampaignTotals row : rows) {
            sb.append(formatRow(row)).append('\n');
        }
        Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
    }

    private static String escapeCsv(String field) {
        boolean needsQuoting = false;
        for (int i = 0; i < field.length(); i++) {
            char c = field.charAt(i);
            if (c == '"' || c == ',' || c == '\n' || c == '\r') {
                needsQuoting = true;
                break;
            }
        }
        if (!needsQuoting) {
            return field;
        }
        StringBuilder sb = new StringBuilder(field.length() + 4);
        sb.append('"');
        for (int i = 0; i < field.length(); i++) {
            char c = field.charAt(i);
            if (c == '"') {
                sb.append('"');
            }
            sb.append(c);
        }
        sb.append('"');
        return sb.toString();
    }
}
