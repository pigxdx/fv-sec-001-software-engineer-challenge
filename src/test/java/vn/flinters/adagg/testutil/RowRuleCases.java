package vn.flinters.adagg.testutil;

import java.util.List;
import org.junit.jupiter.params.provider.Arguments;
import vn.flinters.adagg.model.RejectReason;

public final class RowRuleCases {

    private RowRuleCases() {
    }

    public static List<Arguments> cases() {
        return List.of(
                // Valid rows
                Arguments.of("CMP001,2025-01-01,12000,300,45.50,12", null),
                Arguments.of("C,2025-12-31,0,0,0,0", null),
                Arguments.of("CMP001,2025-01-01,1,1,7,1", null),
                Arguments.of("CMP001,2025-01-01,1,1,0.123456,1", null),
                Arguments.of("A".repeat(64) + ",2025-01-01,1,1,1,1", null),
                Arguments.of("CMP001,2025-01-01,1,1,999999999999.999999,1", null),

                // WRONG_FIELD_COUNT (checked before all other rules)
                Arguments.of("CMP001,2025-01-01,1,1,1", RejectReason.WRONG_FIELD_COUNT),
                Arguments.of("CMP001,2025-01-01,1,1,1,1,1", RejectReason.WRONG_FIELD_COUNT),
                Arguments.of("CMP001,bad,1,1,1,1,1", RejectReason.WRONG_FIELD_COUNT),

                // INVALID_CAMPAIGN_ID
                Arguments.of(",2025-01-01,1,1,1,1", RejectReason.INVALID_CAMPAIGN_ID),
                Arguments.of("A".repeat(65) + ",2025-01-01,1,1,1,1", RejectReason.INVALID_CAMPAIGN_ID),

                // INVALID_DATE
                Arguments.of("CMP001,2025-13-01,1,1,1,1", RejectReason.INVALID_DATE),
                Arguments.of("CMP001,2025-00-10,1,1,1,1", RejectReason.INVALID_DATE),
                Arguments.of("CMP001,2025-01-32,1,1,1,1", RejectReason.INVALID_DATE),
                Arguments.of("CMP001,2025-01-00,1,1,1,1", RejectReason.INVALID_DATE),
                Arguments.of("CMP001,2025/01/01,1,1,1,1", RejectReason.INVALID_DATE),
                Arguments.of("CMP001,25-01-01,1,1,1,1", RejectReason.INVALID_DATE),

                // INVALID_IMPRESSIONS
                Arguments.of("CMP001,2025-01-01,-1,1,1,1", RejectReason.INVALID_IMPRESSIONS),
                Arguments.of("CMP001,2025-01-01, 1,1,1,1", RejectReason.INVALID_IMPRESSIONS),
                Arguments.of("CMP001,2025-01-01,,1,1,1", RejectReason.INVALID_IMPRESSIONS),
                Arguments.of("CMP001,2025-01-01,1234567890123456,1,1,1", RejectReason.INVALID_IMPRESSIONS),

                // INVALID_CLICKS
                Arguments.of("CMP001,2025-01-01,1,x,1,1", RejectReason.INVALID_CLICKS),

                // INVALID_SPEND
                Arguments.of("CMP001,2025-01-01,1,1,1.,1", RejectReason.INVALID_SPEND),
                Arguments.of("CMP001,2025-01-01,1,1,.5,1", RejectReason.INVALID_SPEND),
                Arguments.of("CMP001,2025-01-01,1,1,1.1234567,1", RejectReason.INVALID_SPEND),
                Arguments.of("CMP001,2025-01-01,1,1,1e3,1", RejectReason.INVALID_SPEND),
                Arguments.of("CMP001,2025-01-01,1,1,1234567890123,1", RejectReason.INVALID_SPEND),

                // INVALID_CONVERSIONS
                Arguments.of("CMP001,2025-01-01,1,1,1,abc", RejectReason.INVALID_CONVERSIONS)
        );
    }
}
