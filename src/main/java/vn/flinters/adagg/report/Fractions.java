package vn.flinters.adagg.report;

public final class Fractions {

    private Fractions() {
    }

    /**
     * Compares {@code aNum/aDen} with {@code bNum/bDen} exactly. All arguments must be
     * non-negative and both denominators positive.
     */
    public static int compare(long aNum, long aDen, long bNum, long bDen) {
        // Cross-multiplying two longs can need up to 126 bits, so each product is kept as a
        // 128-bit (high, low) pair; with non-negative inputs the high word never has its sign bit set.
        long hiL = Math.multiplyHigh(aNum, bDen);
        long loL = aNum * bDen;
        long hiR = Math.multiplyHigh(bNum, aDen);
        long loR = bNum * aDen;
        return hiL != hiR ? Long.compare(hiL, hiR) : Long.compareUnsigned(loL, loR);
    }
}
