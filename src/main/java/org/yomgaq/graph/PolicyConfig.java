package org.yomgaq.graph;

/** Scenario thresholds, not a legal compliance certificate. */
public final class PolicyConfig {
    public double minWidthM = 0.90;
    public double maxInclinePercent = 8.0;
    public double maxKerbM = 0.03;
    public double maxSnapM = 12.0;
    /** A terminal entrance is assessed for a person entitled to use that destination. */
    public boolean destinationAccessAuthorized = true;
    public double sampleRadiusM = 750.0;
    public int maxSamplePairs = 600;
    public double longDetourRatio = 1.5;
    public double longDetourExtraM = 200.0;
    public long randomSeed = 20261214L;
}
