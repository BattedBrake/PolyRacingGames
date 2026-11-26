package dev.ricky.racing.car;

import com.jme3.asset.AssetManager;
import com.jme3.asset.plugins.FileLocator;
import com.jme3.light.Light;
import com.jme3.light.PointLight;
import com.jme3.light.SpotLight;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.shape.Box;
import com.jme3.scene.shape.Cylinder;
import com.jme3.scene.shape.Sphere;

import java.nio.file.Path;
import java.util.List;

public final class ArcadeCar {
    private final Node node;
    private final Node visualRoot = new Node("vehicle-visual");
    private final boolean motorcycle;
    private final float collisionHalfWidth;
    private final float collisionHalfLength;
    private final float collisionBounciness;
    private final float acceleration;
    private final float brakingForce;
    private final float coastDrag;
    private final float maxForwardSpeed;
    private final float maxReverseSpeed;
    private final float offRoadSpeedFactor;
    private final float lowSpeedSteeringRate;
    private final float highSpeedSteeringRate;
    private final float idleRpm;
    private final float minimumPowerRpm;
    private final float maximumRpm;
    private final float[] gearMaxSpeedsKph;
    private final float[] gearAccelerationMultipliers;
    private final Vector3f cockpitCameraOffset;
    private final float thirdPersonDistance;
    private final float thirdPersonHeight;
    private final float thirdPersonLookHeight;
    private final float thirdPersonFovDegrees;
    private final float cockpitFovDegrees;
    private final Vector3f collisionVelocity = new Vector3f();
    private final SpotLight headlight = new SpotLight();
    private final PointLight brakeGlow = new PointLight();
    private Geometry leftHeadLamp;
    private Geometry rightHeadLamp;
    private Material tailMaterial;
    private boolean braking;
    private boolean nightMode;
    private float speed;
    private float heading;
    private int gear;
    private float engineRpm = 900f;
    private float visualLean;

    public ArcadeCar(AssetManager assets, String name, ColorRGBA color,
                     CarDefinition definition, Path definitionFile) {
        node = new Node(name);
        node.attachChild(visualRoot);
        motorcycle = "motorcycle".equalsIgnoreCase(definition.bodyStyle);
        collisionHalfWidth = definition.collisionWidth * 0.5f;
        collisionHalfLength = definition.collisionLength * 0.5f;
        collisionBounciness = definition.collisionBounciness;
        acceleration = definition.acceleration;
        brakingForce = definition.braking;
        coastDrag = definition.coastDrag;
        maxForwardSpeed = definition.maxForwardSpeedKph / 3.6f;
        maxReverseSpeed = -definition.maxReverseSpeedKph / 3.6f;
        offRoadSpeedFactor = definition.offRoadSpeedFactor;
        lowSpeedSteeringRate = definition.lowSpeedSteeringRate;
        highSpeedSteeringRate = definition.highSpeedSteeringRate;
        idleRpm = definition.idleRpm;
        minimumPowerRpm = definition.minimumPowerRpm;
        maximumRpm = definition.maximumRpm;
        gearMaxSpeedsKph = definition.gearMaxSpeedsKph.clone();
        gearAccelerationMultipliers = definition.gearAccelerationMultipliers.clone();
        cockpitCameraOffset = new Vector3f(0f, definition.cockpitHeight,
                definition.cockpitForwardOffset);
        thirdPersonDistance = definition.thirdPersonDistance;
        thirdPersonHeight = definition.thirdPersonHeight;
        thirdPersonLookHeight = definition.thirdPersonLookHeight;
        thirdPersonFovDegrees = definition.thirdPersonFovDegrees;
        cockpitFovDegrees = definition.cockpitFovDegrees;
        engineRpm = idleRpm;
        if (definition.visualModel == null || definition.visualModel.isBlank()) {
            buildPrimitiveModel(assets, color, definition.bodyStyle);
        } else {
            Path folder = definitionFile.toAbsolutePath().normalize().getParent();
            assets.registerLocator(folder.toString(), FileLocator.class);
            Spatial model = assets.loadModel(definition.visualModel.replace('\\', '/'));
            model.setName("imported-car-model");
            model.setLocalScale(definition.scale);
            model.rotate(0f, definition.rotationYDegrees * FastMath.DEG_TO_RAD, 0f);
            model.move(0f, definition.verticalOffset, 0f);
            visualRoot.attachChild(model);
        }
        buildLightRig(assets);
    }

    private void buildPrimitiveModel(AssetManager assets, ColorRGBA color, String bodyStyle) {
        switch (bodyStyle.toLowerCase()) {
            case "formula" -> buildFormulaModel(assets, color);
            case "motorcycle" -> buildMotorcycleModel(assets, color);
            default -> buildTouringModel(assets, color);
        }
    }

    private void buildTouringModel(AssetManager assets, ColorRGBA color) {
        Material bodyMaterial = material(assets, color);
        Material dark = material(assets, new ColorRGBA(0.035f, 0.04f, 0.05f, 1f));

        Material carbon = material(assets, new ColorRGBA(0.075f, 0.08f, 0.085f, 1f));
        Material glass = material(assets, new ColorRGBA(0.055f, 0.11f, 0.16f, 1f));

        Geometry body = new Geometry("dtm-widebody", new Box(1.02f, 0.25f, 1.82f));
        body.setMaterial(bodyMaterial);
        body.setLocalTranslation(0f, 0.52f, 0f);
        visualRoot.attachChild(body);

        Geometry hood = new Geometry("dtm-hood", new Box(0.88f, 0.14f, 0.72f));
        hood.setMaterial(bodyMaterial);
        hood.setLocalTranslation(0f, 0.78f, 1.08f);
        hood.rotate(-0.055f, 0f, 0f);
        visualRoot.attachChild(hood);

        Geometry cabin = new Geometry("dtm-cabin", new Box(0.69f, 0.32f, 0.66f));
        cabin.setMaterial(glass);
        cabin.setLocalTranslation(0f, 1.03f, -0.22f);
        visualRoot.attachChild(cabin);

        Geometry roof = new Geometry("dtm-roof", new Box(0.62f, 0.075f, 0.54f));
        roof.setMaterial(bodyMaterial);
        roof.setLocalTranslation(0f, 1.40f, -0.25f);
        visualRoot.attachChild(roof);

        Geometry splitter = new Geometry("dtm-front-splitter", new Box(1.12f, 0.045f, 0.31f));
        splitter.setMaterial(carbon);
        splitter.setLocalTranslation(0f, 0.25f, 2.02f);
        visualRoot.attachChild(splitter);

        Geometry grille = new Geometry("dtm-front-grille", new Box(0.52f, 0.18f, 0.045f));
        grille.setMaterial(dark);
        grille.setLocalTranslation(0f, 0.52f, 1.86f);
        visualRoot.attachChild(grille);

        Geometry diffuser = new Geometry("dtm-rear-diffuser", new Box(0.92f, 0.09f, 0.31f));
        diffuser.setMaterial(carbon);
        diffuser.setLocalTranslation(0f, 0.29f, -1.91f);
        visualRoot.attachChild(diffuser);

        for (float x : new float[]{-1.05f, 1.05f}) {
            Geometry skirt = new Geometry("dtm-side-skirt", new Box(0.07f, 0.09f, 1.55f));
            skirt.setMaterial(carbon);
            skirt.setLocalTranslation(x, 0.29f, -0.02f);
            visualRoot.attachChild(skirt);

            Geometry mirror = new Geometry("dtm-mirror", new Box(0.14f, 0.08f, 0.19f));
            mirror.setMaterial(bodyMaterial);
            mirror.setLocalTranslation(x * 0.82f, 1.12f, 0.28f);
            visualRoot.attachChild(mirror);
        }

        Geometry wing = new Geometry("dtm-rear-wing", new Box(0.94f, 0.055f, 0.20f));
        wing.setMaterial(carbon);
        wing.setLocalTranslation(0f, 1.17f, -1.82f);
        visualRoot.attachChild(wing);
        for (float x : new float[]{-0.58f, 0.58f}) {
            Geometry support = new Geometry("dtm-wing-support", new Box(0.045f, 0.30f, 0.045f));
            support.setMaterial(carbon);
            support.setLocalTranslation(x, 0.87f, -1.76f);
            visualRoot.attachChild(support);
        }

        for (float x : new float[]{-1.04f, 1.04f}) {
            for (float z : new float[]{-1.28f, 1.28f}) {
                Geometry wheel = new Geometry("dtm-wheel", new Cylinder(14, 14, 0.30f, 0.39f, true));
                wheel.setMaterial(dark);
                wheel.rotate(0f, FastMath.HALF_PI, 0f);
                wheel.setLocalTranslation(x, 0.39f, z);
                visualRoot.attachChild(wheel);

                Geometry rim = new Geometry("dtm-rim", new Cylinder(12, 12, 0.306f, 0.23f, true));
                rim.setMaterial(carbon);
                rim.rotate(0f, FastMath.HALF_PI, 0f);
                rim.setLocalTranslation(x * 1.012f, 0.39f, z);
                visualRoot.attachChild(rim);
            }
        }
    }

    private void buildMotorcycleModel(AssetManager assets, ColorRGBA color) {
        Material body = material(assets, color);
        Material dark = material(assets, new ColorRGBA(0.025f, 0.028f, 0.032f, 1f));
        Material metal = material(assets, new ColorRGBA(0.34f, 0.36f, 0.38f, 1f));
        Material suit = material(assets, new ColorRGBA(0.08f, 0.10f, 0.13f, 1f));
        Material visor = material(assets, new ColorRGBA(0.025f, 0.08f, 0.12f, 1f));

        for (float z : new float[]{-0.78f, 0.82f}) {
            Geometry wheel = new Geometry("motorcycle-wheel",
                    new Cylinder(16, 16, 0.115f, z > 0f ? 0.34f : 0.36f, true));
            wheel.setMaterial(dark);
            wheel.rotate(0f, FastMath.HALF_PI, 0f);
            wheel.setLocalTranslation(0f, z > 0f ? 0.36f : 0.37f, z);
            visualRoot.attachChild(wheel);

            Geometry rim = new Geometry("motorcycle-rim",
                    new Cylinder(12, 12, 0.122f, 0.21f, true));
            rim.setMaterial(metal);
            rim.rotate(0f, FastMath.HALF_PI, 0f);
            rim.setLocalTranslation(0f, z > 0f ? 0.36f : 0.37f, z);
            visualRoot.attachChild(rim);
        }

        Geometry frame = new Geometry("motorcycle-frame", new Box(0.20f, 0.18f, 0.62f));
        frame.setMaterial(metal);
        frame.setLocalTranslation(0f, 0.64f, -0.05f);
        visualRoot.attachChild(frame);

        Geometry fairing = new Geometry("motorcycle-fairing", new Box(0.30f, 0.33f, 0.53f));
        fairing.setMaterial(body);
        fairing.setLocalTranslation(0f, 0.78f, 0.34f);
        fairing.rotate(-0.10f, 0f, 0f);
        visualRoot.attachChild(fairing);

        Geometry tail = new Geometry("motorcycle-tail", new Box(0.21f, 0.13f, 0.42f));
        tail.setMaterial(body);
        tail.setLocalTranslation(0f, 0.91f, -0.57f);
        tail.rotate(0.14f, 0f, 0f);
        visualRoot.attachChild(tail);

        Geometry tank = new Geometry("motorcycle-tank", new Sphere(8, 10, 0.34f));
        tank.setMaterial(body);
        tank.setLocalScale(1f, 0.82f, 1.18f);
        tank.setLocalTranslation(0f, 1.04f, 0.02f);
        visualRoot.attachChild(tank);

        Geometry windscreen = new Geometry("motorcycle-windscreen", new Box(0.22f, 0.23f, 0.035f));
        windscreen.setMaterial(visor);
        windscreen.setLocalTranslation(0f, 1.18f, 0.72f);
        windscreen.rotate(-0.32f, 0f, 0f);
        visualRoot.attachChild(windscreen);

        for (float x : new float[]{-0.18f, 0.18f}) {
            Geometry fork = new Geometry("motorcycle-fork", new Box(0.035f, 0.38f, 0.035f));
            fork.setMaterial(metal);
            fork.setLocalTranslation(x, 0.66f, 0.73f);
            fork.rotate(-0.18f, 0f, 0f);
            visualRoot.attachChild(fork);
        }

        Geometry riderTorso = new Geometry("rider-torso", new Box(0.24f, 0.32f, 0.18f));
        riderTorso.setMaterial(suit);
        riderTorso.setLocalTranslation(0f, 1.35f, -0.05f);
        riderTorso.rotate(-0.48f, 0f, 0f);
        visualRoot.attachChild(riderTorso);

        Geometry helmet = new Geometry("rider-helmet", new Sphere(8, 10, 0.22f));
        helmet.setMaterial(visor);
        helmet.setLocalTranslation(0f, 1.61f, 0.22f);
        visualRoot.attachChild(helmet);

        for (float x : new float[]{-0.27f, 0.27f}) {
            Geometry handlebar = new Geometry("motorcycle-handlebar", new Box(0.16f, 0.025f, 0.025f));
            handlebar.setMaterial(metal);
            handlebar.setLocalTranslation(x * 0.54f, 1.12f, 0.49f);
            visualRoot.attachChild(handlebar);
        }
    }

    private void buildFormulaModel(AssetManager assets, ColorRGBA color) {
        Material bodyMaterial = material(assets, color);
        Material dark = material(assets, new ColorRGBA(0.025f, 0.028f, 0.032f, 1f));
        Material carbon = material(assets, new ColorRGBA(0.07f, 0.075f, 0.08f, 1f));

        Geometry monocoque = new Geometry("formula-monocoque", new Box(0.36f, 0.22f, 1.42f));
        monocoque.setMaterial(bodyMaterial);
        monocoque.setLocalTranslation(0f, 0.48f, -0.12f);
        visualRoot.attachChild(monocoque);

        Geometry nose = new Geometry("formula-nose", new Box(0.18f, 0.13f, 0.92f));
        nose.setMaterial(bodyMaterial);
        nose.setLocalTranslation(0f, 0.39f, 1.82f);
        visualRoot.attachChild(nose);

        for (float x : new float[]{-0.61f, 0.61f}) {
            Geometry sidePod = new Geometry("formula-sidepod", new Box(0.27f, 0.20f, 0.72f));
            sidePod.setMaterial(bodyMaterial);
            sidePod.setLocalTranslation(x, 0.43f, -0.34f);
            visualRoot.attachChild(sidePod);
        }

        Geometry cockpit = new Geometry("formula-cockpit", new Box(0.29f, 0.18f, 0.45f));
        cockpit.setMaterial(dark);
        cockpit.setLocalTranslation(0f, 0.72f, -0.36f);
        visualRoot.attachChild(cockpit);

        Geometry steeringWheel = new Geometry("formula-steering-wheel", new Box(0.24f, 0.14f, 0.045f));
        steeringWheel.setMaterial(carbon);
        steeringWheel.setLocalTranslation(0f, 0.91f, 0.08f);
        steeringWheel.rotate(-0.20f, 0f, 0f);
        visualRoot.attachChild(steeringWheel);

        Geometry frontWing = new Geometry("formula-front-wing", new Box(1.02f, 0.055f, 0.20f));
        frontWing.setMaterial(carbon);
        frontWing.setLocalTranslation(0f, 0.26f, 2.57f);
        visualRoot.attachChild(frontWing);

        Geometry rearWing = new Geometry("formula-rear-wing", new Box(0.91f, 0.075f, 0.18f));
        rearWing.setMaterial(carbon);
        rearWing.setLocalTranslation(0f, 1.02f, -2.23f);
        visualRoot.attachChild(rearWing);
        Geometry rearWingSupport = new Geometry("formula-rear-wing-support", new Box(0.07f, 0.38f, 0.07f));
        rearWingSupport.setMaterial(carbon);
        rearWingSupport.setLocalTranslation(0f, 0.68f, -2.12f);
        visualRoot.attachChild(rearWingSupport);

        for (float x : new float[]{-0.92f, 0.92f}) {
            for (float z : new float[]{-1.48f, 1.42f}) {
                Geometry wheel = new Geometry("formula-open-wheel",
                        new Cylinder(14, 14, 0.30f, 0.39f, true));
                wheel.setMaterial(dark);
                wheel.rotate(0f, FastMath.HALF_PI, 0f);
                wheel.setLocalTranslation(x, 0.39f, z);
                visualRoot.attachChild(wheel);
            }
        }
    }

    private void buildLightRig(AssetManager assets) {
        Material headMaterial = unshadedMaterial(assets, new ColorRGBA(1.4f, 1.3f, 0.85f, 1f));
        tailMaterial = unshadedMaterial(assets, new ColorRGBA(0.38f, 0.01f, 0.01f, 1f));
        float lampX = collisionHalfWidth * 0.56f;
        float frontZ = collisionHalfLength + 0.04f;
        float rearZ = -collisionHalfLength - 0.04f;

        leftHeadLamp = lampGeometry("headlight-left", headMaterial, -lampX, 0.68f, frontZ);
        rightHeadLamp = lampGeometry("headlight-right", headMaterial, lampX, 0.68f, frontZ);
        node.attachChild(leftHeadLamp);
        node.attachChild(rightHeadLamp);
        node.attachChild(lampGeometry("tail-left", tailMaterial, -lampX, 0.62f, rearZ));
        node.attachChild(lampGeometry("tail-right", tailMaterial, lampX, 0.62f, rearZ));

        headlight.setColor(new ColorRGBA(1.35f, 1.25f, 0.88f, 1f));
        headlight.setSpotRange(115f);
        headlight.setSpotInnerAngle(12f * FastMath.DEG_TO_RAD);
        headlight.setSpotOuterAngle(28f * FastMath.DEG_TO_RAD);
        brakeGlow.setColor(new ColorRGBA(2.2f, 0.015f, 0.01f, 1f));
        brakeGlow.setRadius(11f);
        setNightMode(false);
    }

    private Geometry lampGeometry(String name, Material lampMaterial, float x, float y, float z) {
        Geometry lamp = new Geometry(name, new Box(0.20f, 0.11f, 0.055f));
        lamp.setMaterial(lampMaterial);
        lamp.setLocalTranslation(x, y, z);
        return lamp;
    }

    public void update(float timeStep, float throttle, float steering, boolean onRoad) {
        throttle = FastMath.clamp(throttle, -1f, 1f);
        steering = FastMath.clamp(steering, -1f, 1f);
        braking = throttle < -0.05f && speed > 0.5f;
        updateAutomaticTransmission(throttle);

        if (throttle > 0f) {
            speed += acceleration * accelerationMultiplierForGear() * throttle * timeStep;
        } else if (throttle < 0f) {
            speed += brakingForce * throttle * timeStep;
        } else {
            speed = approach(speed, 0f, coastDrag * timeStep);
        }

        float maxSpeed = onRoad ? maxForwardSpeed : maxForwardSpeed * offRoadSpeedFactor;
        speed = FastMath.clamp(speed, maxReverseSpeed, maxSpeed);
        updateAutomaticTransmission(throttle);
        float steeringStrength = FastMath.clamp(Math.abs(speed) / 7f, 0.16f, 1f);
        float speedRatio = FastMath.clamp(Math.abs(speed) / maxForwardSpeed, 0f, 1f);
        float steeringRate = FastMath.interpolateLinear(speedRatio,
                lowSpeedSteeringRate, highSpeedSteeringRate);
        heading += steering * steeringStrength * steeringRate * timeStep
                * Math.signum(speed == 0f ? 1f : speed);

        float leanTarget = motorcycle
                ? steering * FastMath.clamp(Math.abs(speed) / 18f, 0f, 1f) * 0.52f : 0f;
        visualLean = FastMath.interpolateLinear(
                FastMath.clamp(timeStep * 6.5f, 0f, 1f), visualLean, leanTarget);
        visualRoot.setLocalRotation(new Quaternion().fromAngleAxis(visualLean, Vector3f.UNIT_Z));

        collisionVelocity.multLocal(Math.max(0f, 1f - 2.4f * timeStep));
        Vector3f forward = forward();
        Vector3f worldVelocity = forward.mult(speed).addLocal(collisionVelocity);
        node.move(worldVelocity.multLocal(timeStep));
        node.setLocalRotation(new Quaternion().fromAngleAxis(heading, Vector3f.UNIT_Y));
    }

    public void teleport(Vector3f position, float newHeading) {
        node.setLocalTranslation(position.add(0f, 0.05f, 0f));
        heading = newHeading;
        speed = 0f;
        collisionVelocity.set(Vector3f.ZERO);
        gear = 0;
        engineRpm = idleRpm;
        visualLean = 0f;
        visualRoot.setLocalRotation(Quaternion.IDENTITY);
        node.setLocalRotation(new Quaternion().fromAngleAxis(heading, Vector3f.UNIT_Y));
    }

    public Node node() {
        return node;
    }

    public Vector3f position() {
        return node.getLocalTranslation();
    }

    public Vector3f forward() {
        return new Vector3f(FastMath.sin(heading), 0f, FastMath.cos(heading));
    }

    public float speedKph() {
        return Math.abs(speed) * 3.6f;
    }

    public String displayedGear() {
        if (gear < 0) return "R";
        if (gear == 0) return "N";
        return Integer.toString(gear);
    }

    public int engineRpm() {
        return Math.round(engineRpm);
    }

    public float barrierClearance() {
        return collisionHalfWidth;
    }

    public float gridSpacingLength() {
        return collisionHalfLength * 2f + 0.8f;
    }

    public Vector3f cockpitCameraPosition() {
        return node.localToWorld(cockpitCameraOffset, null);
    }

    public float thirdPersonDistance() {
        return thirdPersonDistance;
    }

    public float thirdPersonHeight() {
        return thirdPersonHeight;
    }

    public float thirdPersonLookHeight() {
        return thirdPersonLookHeight;
    }

    public float thirdPersonFovDegrees() {
        return thirdPersonFovDegrees;
    }

    public float cockpitFovDegrees() {
        return cockpitFovDegrees;
    }

    public void resolveBarrier(Vector3f closestRoadPoint, float allowedDistance) {
        Vector3f outward = position().subtract(closestRoadPoint);
        outward.y = 0f;
        float distance = outward.length();
        if (distance <= allowedDistance || distance < 0.001f) return;
        outward.divideLocal(distance);

        // Kembalikan seluruh hitbox ke sisi dalam barrier, lalu pantulkan hanya
        // komponen kecepatan yang mengarah keluar agar tabrakan miring tetap natural.
        node.move(outward.mult(-(distance - allowedDistance + 0.03f)));
        float outwardSpeed = worldVelocity().dot(outward);
        if (outwardSpeed > 0f) {
            collisionVelocity.addLocal(outward.mult(-(1f + collisionBounciness) * outwardSpeed));
            float impact = Math.abs(forward().dot(outward));
            speed *= FastMath.clamp(1f - impact * 0.58f, 0.38f, 0.92f);
            limitMagnitude(collisionVelocity, 30f);
        }
    }

    public List<Light> lights() {
        return List.of(headlight, brakeGlow);
    }

    public void setNightMode(boolean nightMode) {
        this.nightMode = nightMode;
        headlight.setEnabled(nightMode);
        brakeGlow.setEnabled(nightMode && braking);
        leftHeadLamp.setCullHint(nightMode ? Spatial.CullHint.Inherit : Spatial.CullHint.Always);
        rightHeadLamp.setCullHint(nightMode ? Spatial.CullHint.Inherit : Spatial.CullHint.Always);
        updateLampColors();
    }

    public void updateLightTransforms() {
        Vector3f forward3d = node.getWorldRotation().mult(Vector3f.UNIT_Z).normalizeLocal();
        Vector3f headPosition = node.localToWorld(new Vector3f(0f, 0.72f,
                collisionHalfLength + 0.2f), null);
        Vector3f rearPosition = node.localToWorld(new Vector3f(0f, 0.58f,
                -collisionHalfLength - 0.15f), null);
        headlight.setPosition(headPosition);
        headlight.setDirection(forward3d);
        brakeGlow.setPosition(rearPosition);
        brakeGlow.setEnabled(nightMode && braking);
        updateLampColors();
    }

    private void updateLampColors() {
        ColorRGBA color;
        if (braking) color = new ColorRGBA(2.4f, 0.01f, 0.005f, 1f);
        else if (nightMode) color = new ColorRGBA(0.72f, 0.01f, 0.008f, 1f);
        else color = new ColorRGBA(0.30f, 0.006f, 0.006f, 1f);
        tailMaterial.setColor("Color", color);
    }

    public void alignToSurface(float surfaceHeight, Vector3f surfaceDirection, Vector3f surfaceNormal) {
        node.setLocalTranslation(node.getLocalTranslation().x, surfaceHeight + 0.05f,
                node.getLocalTranslation().z);
        Vector3f carForward = forward();
        Vector3f carSurfaceForward = carForward.subtract(
                surfaceNormal.mult(carForward.dot(surfaceNormal))).normalizeLocal();
        if (carSurfaceForward.lengthSquared() < 0.001f) {
            carSurfaceForward = surfaceDirection.clone().normalizeLocal();
        }
        node.setLocalRotation(new Quaternion().lookAt(carSurfaceForward, surfaceNormal));
    }

    public boolean resolveCollision(ArcadeCar other) {
        Vector3f centerDelta = position().subtract(other.position());
        centerDelta.y = 0f;
        Vector3f thisForward = forward();
        Vector3f thisRight = right();
        Vector3f otherForward = other.forward();
        Vector3f otherRight = other.right();
        Vector3f[] axes = {thisForward, thisRight, otherForward, otherRight};

        float minimumOverlap = Float.POSITIVE_INFINITY;
        Vector3f collisionNormal = null;
        for (Vector3f axis : axes) {
            float thisProjection = projectionRadius(axis, thisForward, thisRight,
                    collisionHalfLength, collisionHalfWidth);
            float otherProjection = projectionRadius(axis, otherForward, otherRight,
                    other.collisionHalfLength, other.collisionHalfWidth);
            float overlap = thisProjection + otherProjection - Math.abs(centerDelta.dot(axis));
            if (overlap <= 0f) return false;
            if (overlap < minimumOverlap) {
                minimumOverlap = overlap;
                collisionNormal = centerDelta.dot(axis) >= 0f ? axis.clone() : axis.mult(-1f);
            }
        }

        float correction = (minimumOverlap + 0.01f) * 0.52f;
        node.move(collisionNormal.mult(correction));
        other.node.move(collisionNormal.mult(-correction));

        Vector3f relativeVelocity = worldVelocity().subtract(other.worldVelocity());
        float closingSpeed = relativeVelocity.dot(collisionNormal);
        if (closingSpeed < 0f) {
            float restitution = Math.min(collisionBounciness, other.collisionBounciness);
            float impulseMagnitude = -(1f + restitution) * closingSpeed * 0.5f;
            Vector3f impulse = collisionNormal.mult(impulseMagnitude);
            collisionVelocity.addLocal(impulse);
            other.collisionVelocity.subtractLocal(impulse);
            limitMagnitude(collisionVelocity, 42f);
            limitMagnitude(other.collisionVelocity, 42f);
            speed *= 0.9f;
            other.speed *= 0.9f;
        }
        return true;
    }

    private Vector3f right() {
        Vector3f forward = forward();
        return new Vector3f(forward.z, 0f, -forward.x);
    }

    private Vector3f worldVelocity() {
        return forward().mult(speed).addLocal(collisionVelocity);
    }

    private static float projectionRadius(Vector3f axis, Vector3f forward, Vector3f right,
                                          float halfLength, float halfWidth) {
        return halfLength * Math.abs(axis.dot(forward)) + halfWidth * Math.abs(axis.dot(right));
    }

    private static void limitMagnitude(Vector3f vector, float maximum) {
        if (vector.lengthSquared() > maximum * maximum) {
            vector.normalizeLocal().multLocal(maximum);
        }
    }

    private void updateAutomaticTransmission(float throttle) {
        float signedSpeedKph = speed * 3.6f;
        if (signedSpeedKph < -1f) {
            gear = -1;
            engineRpm = idleRpm + FastMath.clamp(Math.abs(signedSpeedKph)
                    / Math.abs(maxReverseSpeed * 3.6f), 0f, 1f) * (maximumRpm - idleRpm);
            return;
        }
        if (Math.abs(signedSpeedKph) <= 1f && Math.abs(throttle) < 0.05f) {
            gear = 0;
            engineRpm = idleRpm;
            return;
        }

        float speedKph = Math.max(0f, signedSpeedKph);
        int gearIndex = 0;
        while (gearIndex < gearMaxSpeedsKph.length - 1
                && speedKph >= gearMaxSpeedsKph[gearIndex]) gearIndex++;
        gear = gearIndex + 1;
        float upper = gearMaxSpeedsKph[gearIndex];
        float lower = gearIndex == 0 ? 0f : gearMaxSpeedsKph[gearIndex - 1] * 0.78f;
        float rangeProgress = FastMath.clamp((speedKph - lower) / (upper - lower), 0f, 1f);
        engineRpm = minimumPowerRpm + rangeProgress * (maximumRpm - minimumPowerRpm);
    }

    private float accelerationMultiplierForGear() {
        if (gear <= 0 || gear > gearAccelerationMultipliers.length) return 1f;
        return gearAccelerationMultipliers[gear - 1];
    }

    private static float approach(float value, float target, float amount) {
        if (value < target) return Math.min(value + amount, target);
        return Math.max(value - amount, target);
    }

    private static Material material(AssetManager assets, ColorRGBA color) {
        Material material = new Material(assets, "Common/MatDefs/Light/Lighting.j3md");
        material.setBoolean("UseMaterialColors", true);
        material.setColor("Diffuse", color);
        material.setColor("Ambient", color.mult(0.42f));
        material.setColor("Specular", new ColorRGBA(0.25f, 0.25f, 0.25f, 1f));
        material.setFloat("Shininess", 24f);
        return material;
    }

    private static Material unshadedMaterial(AssetManager assets, ColorRGBA color) {
        Material material = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        material.setColor("Color", color);
        return material;
    }
}
