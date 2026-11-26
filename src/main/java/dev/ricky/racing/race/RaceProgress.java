package dev.ricky.racing.race;

import com.jme3.math.Vector3f;
import dev.ricky.racing.car.ArcadeCar;
import dev.ricky.racing.track.TrackScene;

public final class RaceProgress {
    private final ArcadeCar car;
    private final TrackScene track;
    private int nextCheckpoint = 1;
    private int completedLaps;
    private boolean finished;

    public RaceProgress(ArcadeCar car, TrackScene track) {
        this.car = car;
        this.track = track;
    }

    public void update() {
        if (finished) return;
        Vector3f checkpoint = track.waypoint(nextCheckpoint);
        float triggerRadius = Math.max(5f, track.definition().roadWidth * 0.55f);
        if (car.position().distanceSquared(checkpoint) <= triggerRadius * triggerRadius) {
            nextCheckpoint = (nextCheckpoint + 1) % track.waypointCount();
            if (nextCheckpoint == 1) {
                completedLaps++;
                finished = completedLaps >= track.definition().laps;
            }
        }
    }

    public int displayLap() {
        return Math.min(completedLaps + 1, track.definition().laps);
    }

    public boolean finished() {
        return finished;
    }

    public int nextCheckpoint() {
        return nextCheckpoint;
    }

    public float progressScore() {
        float checkpointProgress = nextCheckpoint;
        float distancePenalty = car.position().distance(track.waypoint(nextCheckpoint)) / 1000f;
        return completedLaps * track.waypointCount() + checkpointProgress - distancePenalty;
    }
}
