package com.mehfooz.marketplace;

public class RatingInfo {

    private final double average;
    private final long count;

    public RatingInfo(double average, long count) {
        this.average = average;
        this.count = count;
    }

    public double getAverage() { return average; }
    public long getCount() { return count; }
}