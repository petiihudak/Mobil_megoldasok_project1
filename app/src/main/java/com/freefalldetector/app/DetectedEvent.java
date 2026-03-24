package com.freefalldetector.app;

public class DetectedEvent {

    public enum EventType {
        FREEFALL,
        IMPACT
    }

    private final EventType type;
    private final float acceleration;
    private final long timestamp;
    private final long durationMs;

    public DetectedEvent(EventType type, float acceleration, long timestamp, long durationMs) {
        this.type = type;
        this.acceleration = acceleration;
        this.timestamp = timestamp;
        this.durationMs = durationMs;
    }

    public EventType getType() { return type; }
    public float getAcceleration() { return acceleration; }
    public long getTimestamp() { return timestamp; }
    public long getDurationMs() { return durationMs; }
}
