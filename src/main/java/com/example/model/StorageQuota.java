package com.example.model;

public record StorageQuota(ByteSize used, ByteSize limit) {
    public double usageRatio() {
        if (!limit.isKnown() || !used.isKnown() || limit.bytes() == 0) {
            return 0.0;
        }
        return Math.min(1.0, (double) used.bytes() / limit.bytes());
    }

    public boolean hasSpaceFor(ByteSize incomingFile) {
        if (!limit.isKnown()) {
            return true;
        }
        if (incomingFile == null || !incomingFile.isKnown() || !used.isKnown()) {
            return false;
        }
        return used.add(incomingFile).compareTo(limit) <= 0;
    }

    public String summary() {
        return used.formatted() + " / " + limit.formatted();
    }
}
