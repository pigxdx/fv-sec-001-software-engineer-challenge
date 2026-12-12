package vn.flinters.adagg.model;

public record RejectedRow(long position, String positionKind, RejectReason reason, String content) {
}
