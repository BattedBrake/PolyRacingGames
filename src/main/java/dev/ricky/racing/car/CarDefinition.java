package dev.ricky.racing.car;

public final class CarDefinition {
    public String name = "Car";
    public String bodyStyle = "touring";
    public String visualModel = "";
    public float scale = 1f;
    public float rotationYDegrees;
    public float verticalOffset;
    public float collisionWidth = 1.9f;
    public float collisionLength = 3.7f;
    public float collisionBounciness = 0.62f;
    public float referenceMassKg = 1300f;
    public float referencePowerHp = 585f;
    public float acceleration = 9.5f;
    public float braking = 28f;
    public float coastDrag = 5f;
    public float maxForwardSpeedKph = 295f;
    public float maxReverseSpeedKph = 54f;
    public float offRoadSpeedFactor = 0.38f;
    public float lowSpeedSteeringRate = 1.75f;
    public float highSpeedSteeringRate = 0.52f;
    public float idleRpm = 1100f;
    public float minimumPowerRpm = 2800f;
    public float maximumRpm = 7500f;
    public float cockpitHeight = 1.20f;
    public float cockpitForwardOffset = 0.72f;
    public float thirdPersonDistance = 11f;
    public float thirdPersonHeight = 5.2f;
    public float thirdPersonLookHeight = 1.1f;
    public float thirdPersonFovDegrees = 45f;
    public float cockpitFovDegrees = 50f;
    public float[] gearMaxSpeedsKph = {60f, 110f, 160f, 210f, 255f, 300f};
    public float[] gearAccelerationMultipliers = {1.30f, 1.16f, 1.02f, 0.88f, 0.73f, 0.58f};

    public void validate() {
        if (name == null || name.isBlank()) name = "Car";
        if (bodyStyle == null || bodyStyle.isBlank()) bodyStyle = "touring";
        if (scale <= 0f) throw new IllegalArgumentException("scale harus lebih dari 0");
        if (collisionWidth < 0.5f || collisionWidth > 8f) {
            throw new IllegalArgumentException("collisionWidth harus di antara 0.5 dan 8");
        }
        if (collisionLength < 0.8f || collisionLength > 15f) {
            throw new IllegalArgumentException("collisionLength harus di antara 0.8 dan 15");
        }
        if (collisionBounciness < 0f || collisionBounciness > 1f) {
            throw new IllegalArgumentException("collisionBounciness harus di antara 0 dan 1");
        }
        if (acceleration <= 0f || braking <= 0f || coastDrag < 0f) {
            throw new IllegalArgumentException("Parameter akselerasi dan pengereman mobil tidak valid");
        }
        if (maxForwardSpeedKph < 50f || maxReverseSpeedKph <= 0f) {
            throw new IllegalArgumentException("Kecepatan maksimum mobil tidak valid");
        }
        if (offRoadSpeedFactor <= 0f || offRoadSpeedFactor > 1f) {
            throw new IllegalArgumentException("offRoadSpeedFactor harus di antara 0 dan 1");
        }
        if (gearMaxSpeedsKph == null || gearAccelerationMultipliers == null
                || gearMaxSpeedsKph.length == 0
                || gearMaxSpeedsKph.length != gearAccelerationMultipliers.length) {
            throw new IllegalArgumentException("Data rasio gigi mobil tidak lengkap");
        }
        float previous = 0f;
        for (int i = 0; i < gearMaxSpeedsKph.length; i++) {
            if (gearMaxSpeedsKph[i] <= previous || gearAccelerationMultipliers[i] <= 0f) {
                throw new IllegalArgumentException("Urutan rasio gigi mobil tidak valid pada gigi " + (i + 1));
            }
            previous = gearMaxSpeedsKph[i];
        }
        if (maximumRpm <= minimumPowerRpm || minimumPowerRpm < idleRpm) {
            throw new IllegalArgumentException("Rentang RPM mobil tidak valid");
        }
        if (thirdPersonDistance < 3f || thirdPersonHeight < 1f
                || thirdPersonLookHeight < 0.2f) {
            throw new IllegalArgumentException("Offset kamera third-person tidak valid");
        }
        if (thirdPersonFovDegrees < 20f || thirdPersonFovDegrees > 90f
                || cockpitFovDegrees < 20f || cockpitFovDegrees > 100f) {
            throw new IllegalArgumentException("FOV kamera mobil tidak valid");
        }
    }
}
