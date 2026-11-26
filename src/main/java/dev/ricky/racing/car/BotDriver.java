package dev.ricky.racing.car;

import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import dev.ricky.racing.track.TrackScene;

import java.util.List;

public final class BotDriver {
    private final ArcadeCar car;
    private final TrackScene track;
    private final float paceMultiplier;
    private final List<ArcadeCar> traffic;
    private final float recoveryLaneOffset;
    private int targetWaypoint;
    private float offRoadSeconds;
    private float stuckSeconds;

    public BotDriver(ArcadeCar car, TrackScene track, int initialWaypoint) {
        this(car, track, initialWaypoint, 1.14f, List.of(), 0f);
    }

    public BotDriver(ArcadeCar car, TrackScene track, int initialWaypoint,
                     float paceMultiplier) {
        this(car, track, initialWaypoint, paceMultiplier, List.of(), 0f);
    }

    public BotDriver(ArcadeCar car, TrackScene track, int initialWaypoint,
                     float paceMultiplier, List<ArcadeCar> traffic,
                     float recoveryLaneOffset) {
        this.car = car;
        this.track = track;
        this.targetWaypoint = Math.floorMod(initialWaypoint, track.waypointCount());
        this.paceMultiplier = FastMath.clamp(paceMultiplier, 1f, 1.25f);
        this.traffic = traffic;
        this.recoveryLaneOffset = recoveryLaneOffset;
    }

    public void update(float timeStep) {
        TrackScene.RoadSample road = track.closestRoad(car.position());
        float roadHalfWidth = track.definition().roadWidth * 0.5f;
        boolean onRoad = road.distance() <= roadHalfWidth * 1.25f;
        if (onRoad) {
            offRoadSeconds = 0f;
        } else {
            offRoadSeconds += timeStep;
            targetWaypoint = Math.floorMod(road.segmentIndex() + 2, track.waypointCount());
        }

        Vector3f target = track.waypoint(targetWaypoint);
        Vector3f toTarget = target.subtract(car.position());
        if (onRoad && toTarget.lengthSquared() > 22500f) {
            targetWaypoint = Math.floorMod(road.segmentIndex() + 2, track.waypointCount());
            target = track.waypoint(targetWaypoint);
            toTarget = target.subtract(car.position());
        }
        if (toTarget.lengthSquared() < 64f) {
            targetWaypoint = (targetWaypoint + 1) % track.waypointCount();
            target = track.waypoint(targetWaypoint);
            toTarget = target.subtract(car.position());
        }

        int lookAhead = car.speedKph() > 190f ? 3 : car.speedKph() > 100f ? 2 : 1;
        Vector3f steeringTarget = track.waypoint(targetWaypoint + lookAhead);
        Vector3f desired = steeringTarget.subtract(car.position()).normalizeLocal();
        Vector3f forward = car.forward();
        float cross = forward.z * desired.x - forward.x * desired.z;
        float steering = FastMath.clamp(cross * 2.25f, -1f, 1f);

        float trafficThrottleLimit = 1f;
        Vector3f right = new Vector3f(forward.z, 0f, -forward.x);
        for (ArcadeCar other : traffic) {
            if (other == car) continue;
            Vector3f relative = other.position().subtract(car.position());
            float forwardDistance = relative.dot(forward);
            float lateralDistance = relative.dot(right);
            if (forwardDistance > 0.4f && forwardDistance < 15f
                    && Math.abs(lateralDistance) < 2.7f) {
                float urgency = 1f - forwardDistance / 15f;
                // Kendaraan di kanan dihindari ke kiri dan sebaliknya. Jika tepat
                // di tengah, lane recovery menentukan sisi yang konsisten.
                float passSide = Math.abs(lateralDistance) < 0.18f
                        ? (recoveryLaneOffset >= 0f ? -1f : 1f)
                        : (lateralDistance > 0f ? 1f : -1f);
                steering += passSide * urgency * 0.82f;
                trafficThrottleLimit = Math.min(trafficThrottleLimit,
                        FastMath.clamp(forwardDistance / 10f, 0.18f, 0.82f));
            }
        }
        steering = FastMath.clamp(steering, -1f, 1f);

        // Gunakan titik terlambat di depan sebagai batas kecepatan agar AI dapat
        // mengerem sebelum hairpin, lalu beri pace boost pada seluruh racing line.
        float targetSpeedKph = Float.POSITIVE_INFINITY;
        for (int offset = 0; offset <= 4; offset++) {
            targetSpeedKph = Math.min(targetSpeedKph,
                    track.targetSpeed(targetWaypoint + offset) * 3.6f * paceMultiplier);
        }
        float speedError = targetSpeedKph - car.speedKph();
        float throttle = speedError > 3f ? 1f : speedError < -7f ? -0.42f : 0.32f;
        throttle = Math.min(throttle, trafficThrottleLimit);
        if (!onRoad) throttle = Math.min(throttle, 0.40f);

        if (car.speedKph() < 5f && throttle > 0f) stuckSeconds += timeStep;
        else stuckSeconds = Math.max(0f, stuckSeconds - timeStep * 1.5f);

        if (road.distance() > track.definition().roadWidth * 2.8f
                || offRoadSeconds > 5.5f || stuckSeconds > 4.5f) {
            recoverToTrack(road);
            return;
        }
        car.update(timeStep, throttle, steering, onRoad);
    }

    private void recoverToTrack(TrackScene.RoadSample road) {
        int recoveryWaypoint = Math.floorMod(road.segmentIndex() + 1, track.waypointCount());
        Vector3f position = track.waypoint(recoveryWaypoint);
        Vector3f next = track.waypoint(recoveryWaypoint + 1);
        Vector3f forward = next.subtract(position).normalizeLocal();
        Vector3f right = new Vector3f(forward.z, 0f, -forward.x);
        Vector3f recoveryPosition = position.add(right.mult(recoveryLaneOffset));
        car.teleport(recoveryPosition, FastMath.atan2(forward.x, forward.z));
        targetWaypoint = Math.floorMod(recoveryWaypoint + 2, track.waypointCount());
        offRoadSeconds = 0f;
        stuckSeconds = 0f;
    }
}
