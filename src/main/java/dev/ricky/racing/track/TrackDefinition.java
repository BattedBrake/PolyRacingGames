package dev.ricky.racing.track;

import java.util.ArrayList;
import java.util.List;

public final class TrackDefinition {
    public String name = "Unnamed Track";
    public int laps = 3;
    public float roadWidth = 12f;
    public float spawnHeadingDegrees = 0f;
    public String style = "circuit";
    public String visualModel = "";
    public String attribution = "";
    public List<Waypoint> waypoints = new ArrayList<>();
    public List<WaterArea> waterAreas = new ArrayList<>();
    public List<TunnelSection> tunnelSections = new ArrayList<>();
    public List<BarrierGap> barrierGaps = new ArrayList<>();

    public void validate() {
        if (name == null || name.isBlank()) {
            name = "Unnamed Track";
        }
        if (laps < 1) {
            throw new IllegalArgumentException("laps minimal 1");
        }
        if (roadWidth < 4f) {
            throw new IllegalArgumentException("roadWidth minimal 4");
        }
        if (style == null || style.isBlank()) {
            style = "circuit";
        }
        if (waypoints == null || waypoints.size() < 4) {
            throw new IllegalArgumentException("Track membutuhkan minimal 4 waypoint");
        }
        if (waterAreas == null) {
            waterAreas = new ArrayList<>();
        }
        if (tunnelSections == null) tunnelSections = new ArrayList<>();
        if (barrierGaps == null) barrierGaps = new ArrayList<>();
        for (int i = 0; i < waypoints.size(); i++) {
            Waypoint point = waypoints.get(i);
            if (point == null) {
                throw new IllegalArgumentException("Waypoint " + i + " kosong");
            }
            if (point.targetSpeed <= 0f) {
                point.targetSpeed = 20f;
            }
        }
    }

    public static final class Waypoint {
        public float x;
        public float y;
        public float z;
        public float targetSpeed = 20f;
        public float bankDegrees;
    }

    public static final class WaterArea {
        public float centerX;
        public float centerZ;
        public float halfWidth = 100f;
        public float halfLength = 100f;
        public float height;
        public float rotationDegrees;
    }

    public static final class TunnelSection {
        public int startIndex;
        public int endIndex;
        public float height = 5.8f;
        public float extraWidth = 1.2f;
    }

    public static final class BarrierGap {
        public int startIndex;
        public int endIndex;
        public int side;
    }
}
