package vn.flinters.adagg.input;

public enum Column {
    CAMPAIGN_ID("campaign_id"),
    DATE("date"),
    IMPRESSIONS("impressions"),
    CLICKS("clicks"),
    SPEND("spend"),
    CONVERSIONS("conversions");

    private final String headerName;

    Column(String headerName) {
        this.headerName = headerName;
    }

    public String headerName() {
        return headerName;
    }

    public static Column fromHeaderName(String name) {
        for (Column c : values()) {
            if (c.headerName.equals(name)) {
                return c;
            }
        }
        return null;
    }
}
