package dev.ricky.racing.track;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrackLoaderTest {
    @Test
    void loadsSampleTrack() throws Exception {
        TrackDefinition track = new TrackLoader().load(Path.of("tracks", "sample", "track.json"));
        assertEquals("Daytona International Speedway Low Poly", track.name);
        assertEquals(3, track.laps);
        assertEquals("speedway", track.style);
        assertEquals(1, track.waterAreas.size());
        assertTrue(track.waypoints.size() >= 260);
        float maximumBanking = track.waypoints.stream()
                .map(point -> point.bankDegrees).max(Float::compare).orElseThrow();
        assertTrue(maximumBanking >= 30.5f, "Turn Daytona harus memiliki banking sekitar 31 derajat");
        assertTrue(track.waypoints.get(0).bankDegrees >= 17.5f,
                "Garis start pada tri-oval harus memiliki banking sekitar 18 derajat");

        double length = 0.0;
        for (int i = 0; i < track.waypoints.size(); i++) {
            TrackDefinition.Waypoint a = track.waypoints.get(i);
            TrackDefinition.Waypoint b = track.waypoints.get((i + 1) % track.waypoints.size());
            length += Math.hypot(b.x - a.x, b.z - a.z);
        }
        assertTrue(length > 4000.0 && length < 4050.0,
                "Panjang tri-oval harus mendekati 2,5 mil");
    }

    @Test
    void loadsElevatedSpaTrack() throws Exception {
        TrackDefinition track = new TrackLoader().load(Path.of("tracks", "spa", "track.json"));
        float minimum = track.waypoints.stream().map(point -> point.y).min(Float::compare).orElseThrow();
        float maximum = track.waypoints.stream().map(point -> point.y).max(Float::compare).orElseThrow();
        assertEquals("Spa-Francorchamps Low Poly", track.name);
        assertTrue(track.waypoints.size() >= 190);
        assertTrue(maximum - minimum >= 95f);

        // Tikungan tajam pertama sesudah garis start adalah La Source. Dengan
        // handedness X/Z jMonkeyEngine yang dipakai game, tanda positif berarti kanan.
        float strongestTurn = Float.NEGATIVE_INFINITY;
        for (int i = 1; i < 12; i++) {
            TrackDefinition.Waypoint a = track.waypoints.get(i - 1);
            TrackDefinition.Waypoint b = track.waypoints.get(i);
            TrackDefinition.Waypoint c = track.waypoints.get(i + 1);
            float firstX = b.x - a.x;
            float firstZ = b.z - a.z;
            float secondX = c.x - b.x;
            float secondZ = c.z - b.z;
            strongestTurn = Math.max(strongestTurn, firstX * secondZ - firstZ * secondX);
        }
        assertTrue(strongestTurn > 900f, "La Source harus berbelok ke kanan");
    }

    @Test
    void loadsMonacoStreetTrackInRacingDirection() throws Exception {
        TrackDefinition track = new TrackLoader().load(Path.of("tracks", "monaco", "track.json"));
        float minimum = track.waypoints.stream().map(point -> point.y).min(Float::compare).orElseThrow();
        float maximum = track.waypoints.stream().map(point -> point.y).max(Float::compare).orElseThrow();
        assertEquals("Monaco Street Circuit Low Poly", track.name);
        assertEquals("street", track.style);
        assertEquals(2, track.waterAreas.size());
        assertEquals(1, track.tunnelSections.size());
        assertEquals(2, track.barrierGaps.size());
        assertTrue(track.waypoints.size() >= 220);
        assertTrue(maximum - minimum >= 40f);

        // Garis start bergerak ke utara menuju Sainte-Devote, lalu tikungan
        // tajam pertama membelok ke sisi timur (kanan dari arah mobil).
        assertTrue(track.waypoints.get(1).z > track.waypoints.get(0).z);
        float strongestRightTurn = Float.NEGATIVE_INFINITY;
        for (int i = 1; i < 25; i++) {
            TrackDefinition.Waypoint a = track.waypoints.get(i - 1);
            TrackDefinition.Waypoint b = track.waypoints.get(i);
            TrackDefinition.Waypoint c = track.waypoints.get(i + 1);
            float firstX = b.x - a.x;
            float firstZ = b.z - a.z;
            float secondX = c.x - b.x;
            float secondZ = c.z - b.z;
            strongestRightTurn = Math.max(strongestRightTurn,
                    firstX * secondZ - firstZ * secondX);
        }
        assertTrue(strongestRightTurn > 100f, "Sainte-Devote harus berbelok ke kanan");
    }
}
