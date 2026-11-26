package dev.ricky.racing.track;

import com.jme3.asset.AssetManager;
import com.jme3.asset.plugins.FileLocator;
import com.jme3.material.Material;
import com.jme3.light.PointLight;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.VertexBuffer;
import com.jme3.scene.shape.Box;
import com.jme3.scene.shape.Sphere;
import com.jme3.util.BufferUtils;
import jme3tools.optimize.GeometryBatchFactory;

import java.nio.file.Path;
import java.util.List;
import java.util.Random;

public final class TrackScene {
    private static final float ROAD_SURFACE_OFFSET = 0.35f;
    private static final float KERB_WIDTH = 0.9f;

    private final TrackDefinition definition;
    private final Node root = new Node("track");

    public TrackScene(TrackDefinition definition) {
        this.definition = definition;
    }

    public Node build(AssetManager assets, Path trackFile, boolean night) {
        boolean street = "street".equalsIgnoreCase(definition.style);
        boolean speedway = "speedway".equalsIgnoreCase(definition.style);
        Material road = litMaterial(assets, new ColorRGBA(0.18f, 0.20f, 0.23f, 1f));
        Material surroundings = litMaterial(assets, street
                ? new ColorRGBA(0.24f, 0.25f, 0.27f, 1f)
                : new ColorRGBA(0.16f, 0.34f, 0.14f, 1f));
        Material line = litMaterial(assets, ColorRGBA.White);

        float minX = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;
        for (TrackDefinition.Waypoint point : definition.waypoints) {
            minX = Math.min(minX, point.x);
            maxX = Math.max(maxX, point.x);
            minY = Math.min(minY, point.y);
            minZ = Math.min(minZ, point.z);
            maxZ = Math.max(maxZ, point.z);
        }
        float groundHalfX = Math.max(120f, (maxX - minX) * 0.5f + 140f);
        float groundHalfZ = Math.max(120f, (maxZ - minZ) * 0.5f + 140f);
        Geometry ground = new Geometry("ground", new Box(groundHalfX, 0.1f, groundHalfZ));
        ground.setMaterial(surroundings);
        ground.setLocalTranslation((minX + maxX) * 0.5f, minY - 2.2f, (minZ + maxZ) * 0.5f);
        root.attachChild(ground);
        root.attachChild(buildWater(assets));

        Geometry shoulders = new Geometry("grass-shoulders",
                buildRibbon(definition.roadWidth * 0.5f + 12f, -0.22f));
        shoulders.setMaterial(surroundings);
        root.attachChild(shoulders);

        Geometry terrainSkirt = new Geometry("terrain-fill",
                buildTerrainSkirt(definition.roadWidth * 0.5f + 12f, minY - 2f));
        terrainSkirt.setMaterial(surroundings);
        root.attachChild(terrainSkirt);
        if (street) {
            root.attachChild(buildSolidFoundations(assets,
                    definition.roadWidth * 0.5f + 6f, minY - 2f));
        }

        Geometry roadSurface = new Geometry("road-surface",
                buildRibbon(definition.roadWidth * 0.5f, ROAD_SURFACE_OFFSET));
        roadSurface.setMaterial(road);
        root.attachChild(roadSurface);

        Geometry kerbs = new Geometry("red-white-kerbs", buildKerbs(night));
        kerbs.setMaterial(vertexColorMaterial(assets));
        root.attachChild(kerbs);

        root.attachChild(street ? buildStreetScenery(assets, night)
                : speedway ? buildSpeedwayScenery(assets) : buildTrees(assets));
        root.attachChild(buildTunnels(assets, night));
        if (street) root.attachChild(buildStreetLights(assets, night));

        List<TrackDefinition.Waypoint> points = definition.waypoints;
        Vector3f start = vector(points.get(0));
        Vector3f next = vector(points.get(1));
        Vector3f direction = next.subtract(start).normalizeLocal();
        Geometry startLine = new Geometry("start-line", new Box(definition.roadWidth * 0.48f, 0.04f, 0.45f));
        startLine.setMaterial(line);
        startLine.setLocalTranslation(start.add(0f, ROAD_SURFACE_OFFSET + 0.08f, 0f));
        startLine.setLocalRotation(new Quaternion().lookAt(direction,
                bankedNormal(direction, points.get(0).bankDegrees)));
        root.attachChild(startLine);

        attachOptionalModel(assets, trackFile);
        return root;
    }

    private void attachOptionalModel(AssetManager assets, Path trackFile) {
        if (definition.visualModel == null || definition.visualModel.isBlank()) {
            return;
        }
        Path folder = trackFile.toAbsolutePath().normalize().getParent();
        assets.registerLocator(folder.toString(), FileLocator.class);
        Spatial model = assets.loadModel(definition.visualModel.replace('\\', '/'));
        model.setName("imported-track-model");
        root.attachChild(model);
    }

    public Vector3f waypoint(int index) {
        return vector(definition.waypoints.get(Math.floorMod(index, definition.waypoints.size())));
    }

    public float targetSpeed(int index) {
        return definition.waypoints.get(Math.floorMod(index, definition.waypoints.size())).targetSpeed;
    }

    public int waypointCount() {
        return definition.waypoints.size();
    }

    public TrackDefinition definition() {
        return definition;
    }

    public float distanceFromRoad(Vector3f position) {
        return closestRoad(position).distance();
    }

    public RoadSample closestRoad(Vector3f position) {
        float closestSquared = Float.POSITIVE_INFINITY;
        Vector3f closestPoint = waypoint(0);
        for (int i = 0; i < waypointCount(); i++) {
            Vector3f a = waypoint(i);
            Vector3f b = waypoint(i + 1);
            float abX = b.x - a.x;
            float abZ = b.z - a.z;
            float lengthSquared = abX * abX + abZ * abZ;
            float t = lengthSquared == 0f ? 0f
                    : ((position.x - a.x) * abX + (position.z - a.z) * abZ) / lengthSquared;
            t = FastMath.clamp(t, 0f, 1f);
            float x = a.x + t * abX;
            float z = a.z + t * abZ;
            float dx = position.x - x;
            float dz = position.z - z;
            float distanceSquared = dx * dx + dz * dz;
            if (distanceSquared < closestSquared) {
                closestSquared = distanceSquared;
                closestPoint = new Vector3f(x, FastMath.interpolateLinear(t, a.y, b.y), z);
            }
        }
        int closestSegment = 0;
        closestSquared = Float.POSITIVE_INFINITY;
        for (int i = 0; i < waypointCount(); i++) {
            float distance = distanceToSegment2D(position, waypoint(i), waypoint(i + 1));
            if (distance * distance < closestSquared) {
                closestSquared = distance * distance;
                closestSegment = i;
            }
        }
        return new RoadSample(closestPoint, FastMath.sqrt(closestSquared), closestSegment);
    }

    public boolean hasBarrier(RoadSample road, Vector3f position) {
        Vector3f a = waypoint(road.segmentIndex());
        Vector3f b = waypoint(road.segmentIndex() + 1);
        Vector3f direction = b.subtract(a);
        direction.y = 0f;
        direction.normalizeLocal();
        Vector3f right = new Vector3f(direction.z, 0f, -direction.x);
        int side = position.subtract(road.point()).dot(right) >= 0f ? 1 : -1;
        if ("speedway".equalsIgnoreCase(definition.style)) {
            return side == 1;
        }
        return !isBarrierGap(road.segmentIndex(), side);
    }

    public SurfaceSample surfaceAt(Vector3f position) {
        float closest = Float.POSITIVE_INFINITY;
        float height = waypoint(0).y;
        Vector3f direction = Vector3f.UNIT_Z.clone();
        Vector3f normal = Vector3f.UNIT_Y.clone();
        for (int i = 0; i < waypointCount(); i++) {
            Vector3f a = waypoint(i);
            Vector3f b = waypoint(i + 1);
            float abX = b.x - a.x;
            float abZ = b.z - a.z;
            float lengthSquared = abX * abX + abZ * abZ;
            float t = lengthSquared == 0f ? 0f :
                    ((position.x - a.x) * abX + (position.z - a.z) * abZ) / lengthSquared;
            t = FastMath.clamp(t, 0f, 1f);
            float dx = position.x - (a.x + t * abX);
            float dz = position.z - (a.z + t * abZ);
            float distanceSquared = dx * dx + dz * dz;
            if (distanceSquared < closest) {
                closest = distanceSquared;
                height = FastMath.interpolateLinear(t, a.y, b.y);
                direction = b.subtract(a).normalizeLocal();
                Vector3f planarDirection = new Vector3f(direction.x, 0f, direction.z).normalizeLocal();
                Vector3f right = new Vector3f(planarDirection.z, 0f, -planarDirection.x);
                float lateralDistance = dx * right.x + dz * right.z;
                float bankDegrees = FastMath.interpolateLinear(t,
                        definition.waypoints.get(i).bankDegrees,
                        definition.waypoints.get((i + 1) % waypointCount()).bankDegrees);
                height += FastMath.tan(bankDegrees * FastMath.DEG_TO_RAD) * lateralDistance;
                normal = bankedNormal(direction, bankDegrees);
            }
        }
        return new SurfaceSample(height + ROAD_SURFACE_OFFSET, direction, normal);
    }

    private Mesh buildKerbs(boolean night) {
        int count = waypointCount();
        Vector3f[] vertices = new Vector3f[count * 8];
        float[] colors = new float[count * 8 * 4];
        int[] indices = new int[count * 12];
        float roadEdge = definition.roadWidth * 0.5f;

        for (int i = 0; i < count; i++) {
            Vector3f a = waypoint(i);
            Vector3f b = waypoint(i + 1);
            Vector3f direction = b.subtract(a);
            direction.y = 0f;
            direction.normalizeLocal();
            Vector3f right = new Vector3f(direction.z, 0f, -direction.x);
            float bankA = definition.waypoints.get(i).bankDegrees;
            float bankB = definition.waypoints.get((i + 1) % count).bankDegrees;
            vertices[i * 8] = bankedEdge(a, right, roadEdge, bankA, ROAD_SURFACE_OFFSET + 0.025f);
            vertices[i * 8 + 1] = bankedEdge(a, right, roadEdge + KERB_WIDTH, bankA,
                    ROAD_SURFACE_OFFSET + 0.025f);
            vertices[i * 8 + 2] = bankedEdge(b, right, roadEdge, bankB, ROAD_SURFACE_OFFSET + 0.025f);
            vertices[i * 8 + 3] = bankedEdge(b, right, roadEdge + KERB_WIDTH, bankB,
                    ROAD_SURFACE_OFFSET + 0.025f);
            vertices[i * 8 + 4] = bankedEdge(a, right, -roadEdge, bankA, ROAD_SURFACE_OFFSET + 0.025f);
            vertices[i * 8 + 5] = bankedEdge(a, right, -roadEdge - KERB_WIDTH, bankA,
                    ROAD_SURFACE_OFFSET + 0.025f);
            vertices[i * 8 + 6] = bankedEdge(b, right, -roadEdge, bankB, ROAD_SURFACE_OFFSET + 0.025f);
            vertices[i * 8 + 7] = bankedEdge(b, right, -roadEdge - KERB_WIDTH, bankB,
                    ROAD_SURFACE_OFFSET + 0.025f);

            ColorRGBA color = i % 2 == 0 ? ColorRGBA.Red : ColorRGBA.White;
            float brightness = night ? 0.22f : 1f;
            for (int vertex = 0; vertex < 8; vertex++) {
                int colorIndex = (i * 8 + vertex) * 4;
                colors[colorIndex] = color.r * brightness;
                colors[colorIndex + 1] = color.g * brightness;
                colors[colorIndex + 2] = color.b * brightness;
                colors[colorIndex + 3] = 1f;
            }

            int vertex = i * 8;
            int index = i * 12;
            int[] segmentIndices = {
                    vertex, vertex + 2, vertex + 1,
                    vertex + 1, vertex + 2, vertex + 3,
                    vertex + 4, vertex + 5, vertex + 6,
                    vertex + 5, vertex + 7, vertex + 6
            };
            System.arraycopy(segmentIndices, 0, indices, index, segmentIndices.length);
        }

        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, BufferUtils.createFloatBuffer(vertices));
        mesh.setBuffer(VertexBuffer.Type.Color, 4, BufferUtils.createFloatBuffer(colors));
        mesh.setBuffer(VertexBuffer.Type.Index, 3, BufferUtils.createIntBuffer(indices));
        mesh.updateBound();
        return mesh;
    }

    private Mesh buildTerrainSkirt(float halfWidth, float baseY) {
        int count = waypointCount();
        Vector3f[] vertices = new Vector3f[count * 8];
        Vector3f[] normals = new Vector3f[count * 8];
        int[] indices = new int[count * 12];
        for (int i = 0; i < count; i++) {
            Vector3f a = waypoint(i);
            Vector3f b = waypoint(i + 1);
            Vector3f direction = b.subtract(a);
            direction.y = 0f;
            direction.normalizeLocal();
            Vector3f right = new Vector3f(direction.z, 0f, -direction.x);
            Vector3f leftNormal = right.negate();
            Vector3f rightNormal = right.clone();
            float bankA = definition.waypoints.get(i).bankDegrees;
            float bankB = definition.waypoints.get((i + 1) % count).bankDegrees;

            vertices[i * 8] = bankedEdge(a, right, halfWidth, bankA, -0.22f);
            vertices[i * 8 + 1] = bankedEdge(b, right, halfWidth, bankB, -0.22f);
            vertices[i * 8 + 2] = new Vector3f(vertices[i * 8].x, baseY, vertices[i * 8].z);
            vertices[i * 8 + 3] = new Vector3f(vertices[i * 8 + 1].x, baseY, vertices[i * 8 + 1].z);
            vertices[i * 8 + 4] = bankedEdge(a, right, -halfWidth, bankA, -0.22f);
            vertices[i * 8 + 5] = bankedEdge(b, right, -halfWidth, bankB, -0.22f);
            vertices[i * 8 + 6] = new Vector3f(vertices[i * 8 + 4].x, baseY, vertices[i * 8 + 4].z);
            vertices[i * 8 + 7] = new Vector3f(vertices[i * 8 + 5].x, baseY, vertices[i * 8 + 5].z);
            for (int n = 0; n < 4; n++) normals[i * 8 + n] = rightNormal.clone();
            for (int n = 4; n < 8; n++) normals[i * 8 + n] = leftNormal.clone();

            int vertex = i * 8;
            int index = i * 12;
            int[] segmentIndices = {
                    vertex, vertex + 2, vertex + 1,
                    vertex + 1, vertex + 2, vertex + 3,
                    vertex + 4, vertex + 5, vertex + 6,
                    vertex + 5, vertex + 7, vertex + 6
            };
            System.arraycopy(segmentIndices, 0, indices, index, segmentIndices.length);
        }
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, BufferUtils.createFloatBuffer(vertices));
        mesh.setBuffer(VertexBuffer.Type.Normal, 3, BufferUtils.createFloatBuffer(normals));
        mesh.setBuffer(VertexBuffer.Type.Index, 3, BufferUtils.createIntBuffer(indices));
        mesh.updateBound();
        return mesh;
    }

    private Node buildTrees(AssetManager assets) {
        Node trees = new Node("batched-low-poly-trees");
        Material trunkMaterial = litMaterial(assets, new ColorRGBA(0.20f, 0.10f, 0.045f, 1f));
        Material leavesMaterial = litMaterial(assets, new ColorRGBA(0.055f, 0.22f, 0.075f, 1f));
        Random random = new Random(24037L);
        float minimumDistance = definition.roadWidth * 0.5f + 18f;

        for (int i = 0; i < waypointCount(); i += 2) {
            Vector3f previous = waypoint(i - 1);
            Vector3f current = waypoint(i);
            Vector3f next = waypoint(i + 1);
            Vector3f direction = next.subtract(previous);
            direction.y = 0f;
            direction.normalizeLocal();
            Vector3f right = new Vector3f(direction.z, 0f, -direction.x);
            for (int side : new int[]{-1, 1}) {
                float distance = minimumDistance + random.nextFloat() * 30f;
                float along = (random.nextFloat() - 0.5f) * 24f;
                Vector3f position = current.add(right.mult(distance * side)).addLocal(direction.mult(along));
                float scale = 0.75f + random.nextFloat() * 0.7f;
                float trunkHeight = 3.8f * scale;

                Geometry trunk = new Geometry("tree-trunk", new Box(0.38f * scale,
                        trunkHeight * 0.5f, 0.38f * scale));
                trunk.setMaterial(trunkMaterial);
                trunk.setLocalTranslation(position.x, current.y + trunkHeight * 0.5f, position.z);
                trees.attachChild(trunk);

                Geometry leaves = new Geometry("tree-leaves", new Sphere(4, 6, 2.35f * scale));
                leaves.setMaterial(leavesMaterial);
                leaves.setLocalTranslation(position.x, current.y + trunkHeight + 1.5f * scale, position.z);
                trees.attachChild(leaves);
            }
        }
        GeometryBatchFactory.optimize(trees);
        return trees;
    }

    private Node buildSpeedwayScenery(AssetManager assets) {
        Node scenery = new Node("batched-speedway-scenery");
        Material wallMaterial = litMaterial(assets, new ColorRGBA(0.82f, 0.84f, 0.86f, 1f));
        Material fenceMaterial = litMaterial(assets, new ColorRGBA(0.16f, 0.18f, 0.20f, 1f));
        Material standMaterial = litMaterial(assets, new ColorRGBA(0.18f, 0.28f, 0.48f, 1f));
        Material seatMaterial = litMaterial(assets, new ColorRGBA(0.72f, 0.18f, 0.14f, 1f));
        float wallDistance = definition.roadWidth * 0.5f + 1.0f;

        for (int i = 0; i < waypointCount(); i++) {
            Vector3f current = waypoint(i);
            Vector3f next = waypoint(i + 1);
            Vector3f direction = next.subtract(current);
            direction.y = 0f;
            float segmentLength = direction.length();
            if (segmentLength < 0.01f) continue;
            direction.normalizeLocal();
            Vector3f right = new Vector3f(direction.z, 0f, -direction.x);
            Quaternion rotation = new Quaternion().lookAt(direction, Vector3f.UNIT_Y);
            float bankDegrees = (definition.waypoints.get(i).bankDegrees
                    + definition.waypoints.get((i + 1) % waypointCount()).bankDegrees) * 0.5f;
            Vector3f midpoint = current.add(next).multLocal(0.5f)
                    .addLocal(right.mult(wallDistance));
            midpoint.y += bankHeight(wallDistance, bankDegrees);

            Geometry wall = new Geometry("speedway-outer-wall",
                    new Box(0.28f, 0.72f, segmentLength * 0.5f + 0.08f));
            wall.setMaterial(wallMaterial);
            wall.setLocalTranslation(midpoint.x,
                    midpoint.y + ROAD_SURFACE_OFFSET + 0.72f, midpoint.z);
            wall.setLocalRotation(rotation);
            scenery.attachChild(wall);

            Geometry fence = new Geometry("speedway-catch-fence",
                    new Box(0.06f, 1.3f, segmentLength * 0.5f + 0.08f));
            fence.setMaterial(fenceMaterial);
            fence.setLocalTranslation(midpoint.x,
                    midpoint.y + ROAD_SURFACE_OFFSET + 2.72f, midpoint.z);
            fence.setLocalRotation(rotation);
            scenery.attachChild(fence);

            if (i % 8 == 0) {
                float standDistance = wallDistance + 25f;
                Vector3f standPosition = current.add(right.mult(standDistance));
                standPosition.y += bankHeight(standDistance, definition.waypoints.get(i).bankDegrees);
                Node stand = new Node("low-poly-grandstand");
                stand.setLocalTranslation(standPosition.x, current.y - 0.1f, standPosition.z);
                stand.setLocalRotation(rotation);

                Geometry base = new Geometry("grandstand-base", new Box(9f, 5.5f, 26f));
                base.setMaterial(standMaterial);
                base.setLocalTranslation(0f, 5.5f, 0f);
                stand.attachChild(base);

                for (int tier = 0; tier < 4; tier++) {
                    Geometry seats = new Geometry("grandstand-seats",
                            new Box(0.75f, 0.28f, 25.4f));
                    seats.setMaterial(tier % 2 == 0 ? seatMaterial : wallMaterial);
                    seats.setLocalTranslation(-9.7f - tier * 1.1f, 3.0f + tier * 2.0f, 0f);
                    stand.attachChild(seats);
                }
                scenery.attachChild(stand);
            }
        }
        GeometryBatchFactory.optimize(scenery);
        return scenery;
    }

    private Node buildSolidFoundations(AssetManager assets, float halfWidth, float baseY) {
        Node foundations = new Node("solid-street-foundations");
        Material earth = litMaterial(assets, new ColorRGBA(0.26f, 0.23f, 0.19f, 1f));
        for (int i = 0; i < waypointCount(); i++) {
            Vector3f a = waypoint(i);
            Vector3f b = waypoint(i + 1);
            Vector3f direction = b.subtract(a);
            direction.y = 0f;
            float length = direction.length();
            if (length < 0.01f) continue;
            direction.normalizeLocal();
            float topY = Math.min(a.y, b.y) - 0.24f;
            float segmentBaseY = baseY;
            float lowerRoadY = lowerRoadBelowSegment(i, a, b, halfWidth);
            if (Float.isFinite(lowerRoadY)) {
                segmentBaseY = Math.max(segmentBaseY, lowerRoadY + 6.2f);
            }
            if (topY <= segmentBaseY + 0.16f) continue;
            float halfHeight = (topY - segmentBaseY) * 0.5f;
            Vector3f midpoint = a.add(b).multLocal(0.5f);
            Geometry foundation = new Geometry("solid-earth-segment",
                    new Box(halfWidth, halfHeight, length * 0.5f + 0.45f));
            foundation.setMaterial(earth);
            foundation.setLocalTranslation(midpoint.x, segmentBaseY + halfHeight, midpoint.z);
            foundation.setLocalRotation(new Quaternion().lookAt(direction, Vector3f.UNIT_Y));
            foundations.attachChild(foundation);
        }
        GeometryBatchFactory.optimize(foundations);
        return foundations;
    }

    private float lowerRoadBelowSegment(int segmentIndex, Vector3f a, Vector3f b, float halfWidth) {
        float highestLowerRoad = Float.NEGATIVE_INFINITY;
        float upperY = Math.min(a.y, b.y);
        for (int j = 0; j < waypointCount(); j++) {
            int separation = Math.abs(j - segmentIndex);
            separation = Math.min(separation, waypointCount() - separation);
            if (separation < 8) continue;
            Vector3f candidate = waypoint(j);
            if (candidate.y >= upperY - 2.2f) continue;
            if (distanceToSegment2D(candidate, a, b) <= halfWidth + definition.roadWidth * 0.5f) {
                highestLowerRoad = Math.max(highestLowerRoad, candidate.y + ROAD_SURFACE_OFFSET);
            }
        }
        return highestLowerRoad;
    }

    private Node buildWater(AssetManager assets) {
        Node waterRoot = new Node("low-poly-water");
        Material waterMaterial = litMaterial(assets, new ColorRGBA(0.025f, 0.22f, 0.38f, 1f));
        waterMaterial.setColor("Specular", new ColorRGBA(0.65f, 0.78f, 0.86f, 1f));
        waterMaterial.setFloat("Shininess", 64f);
        Material highlightMaterial = litMaterial(assets, new ColorRGBA(0.12f, 0.46f, 0.62f, 1f));

        int areaIndex = 0;
        for (TrackDefinition.WaterArea area : definition.waterAreas) {
            if (area.halfWidth <= 0f || area.halfLength <= 0f) continue;
            Node waterArea = new Node("water-area-" + areaIndex++);
            waterArea.setLocalTranslation(area.centerX, area.height, area.centerZ);
            waterArea.setLocalRotation(new Quaternion().fromAngleAxis(
                    area.rotationDegrees * FastMath.DEG_TO_RAD, Vector3f.UNIT_Y));

            Geometry surface = new Geometry("water-surface",
                    new Box(area.halfWidth, 0.045f, area.halfLength));
            surface.setMaterial(waterMaterial);
            waterArea.attachChild(surface);

            for (int stripe = -2; stripe <= 2; stripe++) {
                float stripeWidth = area.halfWidth * (0.20f + 0.035f * (stripe + 2));
                Geometry highlight = new Geometry("water-highlight",
                        new Box(stripeWidth, 0.012f, 0.22f));
                highlight.setMaterial(highlightMaterial);
                highlight.setLocalTranslation(area.halfWidth * 0.12f * stripe, 0.065f,
                        area.halfLength * stripe / 3.2f);
                waterArea.attachChild(highlight);
            }
            waterRoot.attachChild(waterArea);
        }
        return waterRoot;
    }

    private Node buildStreetScenery(AssetManager assets, boolean night) {
        Node scenery = new Node("batched-street-scenery");
        Material barrierMaterial = litMaterial(assets, new ColorRGBA(0.74f, 0.76f, 0.78f, 1f));
        Material barrierRed = litMaterial(assets, new ColorRGBA(0.78f, 0.035f, 0.025f, 1f));
        Material barrierWhite = litMaterial(assets, new ColorRGBA(0.92f, 0.92f, 0.88f, 1f));
        Material railMaterial = litMaterial(assets, new ColorRGBA(0.22f, 0.24f, 0.26f, 1f));
        Material roofMaterial = litMaterial(assets, new ColorRGBA(0.15f, 0.16f, 0.18f, 1f));
        Material windowMaterial = litMaterial(assets, night
                ? new ColorRGBA(1.0f, 0.68f, 0.22f, 1f)
                : new ColorRGBA(0.12f, 0.23f, 0.31f, 1f));
        if (night) windowMaterial.setColor("GlowColor", new ColorRGBA(0.85f, 0.42f, 0.08f, 1f));
        Material[] buildingMaterials = {
                litMaterial(assets, new ColorRGBA(0.55f, 0.52f, 0.47f, 1f)),
                litMaterial(assets, new ColorRGBA(0.66f, 0.61f, 0.52f, 1f)),
                litMaterial(assets, new ColorRGBA(0.45f, 0.49f, 0.54f, 1f)),
                litMaterial(assets, new ColorRGBA(0.68f, 0.66f, 0.61f, 1f))
        };
        Random random = new Random(1929L);
        float barrierDistance = definition.roadWidth * 0.5f + 1.05f;

        for (int i = 0; i < waypointCount(); i++) {
            Vector3f current = waypoint(i);
            Vector3f next = waypoint(i + 1);
            Vector3f direction = next.subtract(current);
            direction.y = 0f;
            float segmentLength = direction.length();
            if (segmentLength < 0.01f) continue;
            direction.normalizeLocal();
            Vector3f right = new Vector3f(direction.z, 0f, -direction.x);
            Quaternion rotation = new Quaternion().lookAt(direction, Vector3f.UNIT_Y);

            for (int side : new int[]{-1, 1}) {
                if (isBarrierGap(i, side)) continue;
                Geometry barrier = new Geometry("street-barrier", new Box(0.22f, 0.52f,
                        Math.max(0.5f, segmentLength * 0.5f)));
                barrier.setMaterial(barrierMaterial);
                Vector3f midpoint = current.add(next).multLocal(0.5f)
                        .addLocal(right.mult(barrierDistance * side));
                barrier.setLocalTranslation(midpoint.x, midpoint.y + ROAD_SURFACE_OFFSET + 0.52f, midpoint.z);
                barrier.setLocalRotation(rotation);
                scenery.attachChild(barrier);

                Geometry panel = new Geometry("red-white-barrier-panel",
                        new Box(0.028f, 0.28f, Math.max(0.45f, segmentLength * 0.46f)));
                panel.setMaterial((i / 2) % 2 == 0 ? barrierRed : barrierWhite);
                Vector3f panelPosition = midpoint.add(right.mult(-side * 0.245f));
                panel.setLocalTranslation(panelPosition.x,
                        midpoint.y + ROAD_SURFACE_OFFSET + 0.59f, panelPosition.z);
                panel.setLocalRotation(rotation);
                scenery.attachChild(panel);

                Geometry rail = new Geometry("barrier-top-rail",
                        new Box(0.13f, 0.07f, Math.max(0.5f, segmentLength * 0.5f)));
                rail.setMaterial(railMaterial);
                rail.setLocalTranslation(midpoint.x,
                        midpoint.y + ROAD_SURFACE_OFFSET + 1.08f, midpoint.z);
                rail.setLocalRotation(rotation);
                scenery.attachChild(rail);
            }

            if (i % 4 == 0) {
                for (int side : new int[]{-1, 1}) {
                    float halfWidth = 5f + random.nextFloat() * 5f;
                    float halfDepth = 4f + random.nextFloat() * 5f;
                    float halfHeight = 6f + random.nextFloat() * 12f;
                    float setback = barrierDistance + 8f + halfDepth + random.nextFloat() * 7f;
                    Vector3f position = current.add(right.mult(setback * side));
                    float clearance = definition.roadWidth * 0.5f + Math.max(halfWidth, halfDepth) + 2f;
                    if (distanceFromRoad(position) < clearance || isInsideWaterArea(position)) continue;

                    Node building = new Node("low-poly-building");
                    building.setLocalTranslation(position.x, current.y - 0.1f, position.z);
                    building.setLocalRotation(rotation);
                    Geometry body = new Geometry("building-body",
                            new Box(halfWidth, halfHeight, halfDepth));
                    body.setMaterial(buildingMaterials[random.nextInt(buildingMaterials.length)]);
                    body.setLocalTranslation(0f, halfHeight, 0f);
                    building.attachChild(body);

                    Geometry roof = new Geometry("building-roof",
                            new Box(halfWidth + 0.35f, 0.24f, halfDepth + 0.35f));
                    roof.setMaterial(roofMaterial);
                    roof.setLocalTranslation(0f, halfHeight * 2f + 0.24f, 0f);
                    building.attachChild(roof);

                    int windowRows = Math.max(2, Math.min(7, (int) (halfHeight / 2.3f)));
                    for (int row = 0; row < windowRows; row++) {
                        Geometry windows = new Geometry("building-window-strip",
                                new Box(0.045f, 0.30f, halfDepth * 0.72f));
                        windows.setMaterial(windowMaterial);
                        windows.setLocalTranslation(-side * (halfWidth + 0.055f),
                                2.1f + row * 2.25f, 0f);
                        building.attachChild(windows);
                    }
                    scenery.attachChild(building);
                }
            }
        }
        GeometryBatchFactory.optimize(scenery);
        return scenery;
    }

    private Node buildTunnels(AssetManager assets, boolean night) {
        Node tunnels = new Node("track-tunnels");
        Material concrete = litMaterial(assets, new ColorRGBA(0.20f, 0.21f, 0.23f, 1f));
        Material innerWall = litMaterial(assets, new ColorRGBA(0.46f, 0.47f, 0.45f, 1f));
        Material lamp = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        lamp.setColor("Color", night
                ? new ColorRGBA(1.8f, 1.55f, 0.85f, 1f)
                : new ColorRGBA(0.88f, 0.84f, 0.68f, 1f));

        for (TrackDefinition.TunnelSection section : definition.tunnelSections) {
            for (int i = section.startIndex; i <= section.endIndex; i++) {
                Vector3f a = waypoint(i);
                Vector3f b = waypoint(i + 1);
                Vector3f direction = b.subtract(a);
                direction.y = 0f;
                float length = direction.length();
                if (length < 0.01f) continue;
                direction.normalizeLocal();
                Vector3f right = new Vector3f(direction.z, 0f, -direction.x);
                Vector3f midpoint = a.add(b).multLocal(0.5f);
                Quaternion rotation = new Quaternion().lookAt(direction, Vector3f.UNIT_Y);
                float halfWidth = definition.roadWidth * 0.5f + section.extraWidth;

                Geometry roof = new Geometry("tunnel-roof",
                        new Box(halfWidth + 0.7f, 0.28f, length * 0.5f + 0.25f));
                roof.setMaterial(concrete);
                roof.setLocalTranslation(midpoint.x,
                        midpoint.y + ROAD_SURFACE_OFFSET + section.height, midpoint.z);
                roof.setLocalRotation(rotation);
                tunnels.attachChild(roof);

                for (int side : new int[]{-1, 1}) {
                    Geometry wall = new Geometry("tunnel-wall",
                            new Box(0.32f, section.height * 0.5f, length * 0.5f + 0.25f));
                    wall.setMaterial(innerWall);
                    Vector3f wallPosition = midpoint.add(right.mult(halfWidth * side));
                    wall.setLocalTranslation(wallPosition.x,
                            midpoint.y + ROAD_SURFACE_OFFSET + section.height * 0.5f, wallPosition.z);
                    wall.setLocalRotation(rotation);
                    tunnels.attachChild(wall);
                }

                if ((i - section.startIndex) % 3 == 1) {
                    Geometry ceilingLamp = new Geometry("tunnel-ceiling-light",
                            new Box(1.2f, 0.035f, 0.22f));
                    ceilingLamp.setMaterial(lamp);
                    ceilingLamp.setLocalTranslation(midpoint.x,
                            midpoint.y + ROAD_SURFACE_OFFSET + section.height - 0.34f, midpoint.z);
                    ceilingLamp.setLocalRotation(rotation);
                    tunnels.attachChild(ceilingLamp);
                }
                if (night && (i - section.startIndex) % 5 == 2) {
                    PointLight tunnelLight = new PointLight();
                    tunnelLight.setColor(new ColorRGBA(1.35f, 1.12f, 0.68f, 1f));
                    tunnelLight.setRadius(32f);
                    tunnelLight.setPosition(new Vector3f(midpoint.x,
                            midpoint.y + ROAD_SURFACE_OFFSET + section.height - 0.65f,
                            midpoint.z));
                    root.addLight(tunnelLight);
                }
            }
        }
        GeometryBatchFactory.optimize(tunnels);
        return tunnels;
    }

    private Node buildStreetLights(AssetManager assets, boolean night) {
        Node lamps = new Node("street-lights");
        Material poleMaterial = litMaterial(assets, new ColorRGBA(0.12f, 0.13f, 0.15f, 1f));
        Material bulbMaterial = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        bulbMaterial.setColor("Color", night
                ? new ColorRGBA(1.9f, 1.55f, 0.72f, 1f)
                : new ColorRGBA(0.72f, 0.70f, 0.62f, 1f));

        float roadsideDistance = definition.roadWidth * 0.5f + 2.55f;
        float lampHeight = 6.4f;
        for (int i = 0; i < waypointCount(); i += 5) {
            Vector3f previous = waypoint(i - 1);
            Vector3f current = waypoint(i);
            Vector3f next = waypoint(i + 1);
            Vector3f direction = next.subtract(previous);
            direction.y = 0f;
            direction.normalizeLocal();
            Vector3f right = new Vector3f(direction.z, 0f, -direction.x);
            int side = (i / 5) % 2 == 0 ? 1 : -1;
            Vector3f base = current.add(right.mult(roadsideDistance * side));
            Quaternion rotation = new Quaternion().lookAt(direction, Vector3f.UNIT_Y);

            Geometry pole = new Geometry("street-light-pole", new Box(0.095f, lampHeight * 0.5f, 0.095f));
            pole.setMaterial(poleMaterial);
            pole.setLocalTranslation(base.x, current.y + ROAD_SURFACE_OFFSET + lampHeight * 0.5f, base.z);
            lamps.attachChild(pole);

            Geometry arm = new Geometry("street-light-arm", new Box(0.72f, 0.075f, 0.075f));
            arm.setMaterial(poleMaterial);
            Vector3f armPosition = base.add(right.mult(-side * 0.67f));
            arm.setLocalTranslation(armPosition.x,
                    current.y + ROAD_SURFACE_OFFSET + lampHeight, armPosition.z);
            arm.setLocalRotation(rotation);
            lamps.attachChild(arm);

            Vector3f bulbPosition = base.add(right.mult(-side * 1.32f));
            bulbPosition.y = current.y + ROAD_SURFACE_OFFSET + lampHeight - 0.18f;
            Geometry bulb = new Geometry("street-light-bulb", new Box(0.34f, 0.10f, 0.24f));
            bulb.setMaterial(bulbMaterial);
            bulb.setLocalTranslation(bulbPosition);
            bulb.setLocalRotation(rotation);
            lamps.attachChild(bulb);

            // Hanya separuh tiang memakai PointLight sungguhan. Tiang lain tetap
            // terlihat menyala, sehingga kota padat tetapi biaya render terkendali.
            if (night && i % 10 == 0) {
                PointLight streetLight = new PointLight();
                streetLight.setColor(new ColorRGBA(1.45f, 1.18f, 0.65f, 1f));
                streetLight.setRadius(72f);
                streetLight.setPosition(bulbPosition.add(0f, -0.45f, 0f));
                root.addLight(streetLight);
            }
        }
        GeometryBatchFactory.optimize(lamps);
        return lamps;
    }

    private boolean isBarrierGap(int segmentIndex, int side) {
        for (TrackDefinition.BarrierGap gap : definition.barrierGaps) {
            if (side == gap.side && segmentIndex >= gap.startIndex && segmentIndex <= gap.endIndex) {
                return true;
            }
        }
        return false;
    }

    private boolean isInsideWaterArea(Vector3f point) {
        for (TrackDefinition.WaterArea area : definition.waterAreas) {
            float angle = -area.rotationDegrees * FastMath.DEG_TO_RAD;
            float dx = point.x - area.centerX;
            float dz = point.z - area.centerZ;
            float localX = FastMath.cos(angle) * dx - FastMath.sin(angle) * dz;
            float localZ = FastMath.sin(angle) * dx + FastMath.cos(angle) * dz;
            if (Math.abs(localX) <= area.halfWidth && Math.abs(localZ) <= area.halfLength) {
                return true;
            }
        }
        return false;
    }

    private Mesh buildRibbon(float halfWidth, float verticalOffset) {
        int count = waypointCount();
        Vector3f[] vertices = new Vector3f[count * 2];
        Vector3f[] normals = new Vector3f[count * 2];
        float[] textureCoordinates = new float[count * 4];
        int[] indices = new int[count * 6];

        float accumulatedDistance = 0f;
        for (int i = 0; i < count; i++) {
            Vector3f previous = waypoint(i - 1);
            Vector3f current = waypoint(i);
            Vector3f next = waypoint(i + 1);
            Vector3f planarDirection = next.subtract(previous);
            planarDirection.y = 0f;
            planarDirection.normalizeLocal();
            Vector3f right = new Vector3f(planarDirection.z, 0f, -planarDirection.x);
            Vector3f offset = right.mult(halfWidth);
            float bankDegrees = definition.waypoints.get(i).bankDegrees;
            vertices[i * 2] = current.subtract(offset).addLocal(0f,
                    verticalOffset - bankHeight(halfWidth, bankDegrees), 0f);
            vertices[i * 2 + 1] = current.add(offset).addLocal(0f,
                    verticalOffset + bankHeight(halfWidth, bankDegrees), 0f);
            Vector3f normal = bankedNormal(next.subtract(previous).normalizeLocal(), bankDegrees);
            normals[i * 2] = normal.clone();
            normals[i * 2 + 1] = normal.clone();
            if (i > 0) accumulatedDistance += current.distance(waypoint(i - 1));
            textureCoordinates[i * 4] = 0f;
            textureCoordinates[i * 4 + 1] = accumulatedDistance / 10f;
            textureCoordinates[i * 4 + 2] = 1f;
            textureCoordinates[i * 4 + 3] = accumulatedDistance / 10f;

            int nextIndex = (i + 1) % count;
            int index = i * 6;
            indices[index] = i * 2;
            indices[index + 1] = nextIndex * 2;
            indices[index + 2] = i * 2 + 1;
            indices[index + 3] = i * 2 + 1;
            indices[index + 4] = nextIndex * 2;
            indices[index + 5] = nextIndex * 2 + 1;
        }

        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, BufferUtils.createFloatBuffer(vertices));
        mesh.setBuffer(VertexBuffer.Type.Normal, 3, BufferUtils.createFloatBuffer(normals));
        mesh.setBuffer(VertexBuffer.Type.TexCoord, 2, BufferUtils.createFloatBuffer(textureCoordinates));
        mesh.setBuffer(VertexBuffer.Type.Index, 3, BufferUtils.createIntBuffer(indices));
        mesh.updateBound();
        return mesh;
    }

    private static float distanceToSegment2D(Vector3f p, Vector3f a, Vector3f b) {
        float abX = b.x - a.x;
        float abZ = b.z - a.z;
        float lengthSquared = abX * abX + abZ * abZ;
        if (lengthSquared == 0f) {
            return p.distance(a);
        }
        float t = ((p.x - a.x) * abX + (p.z - a.z) * abZ) / lengthSquared;
        t = FastMath.clamp(t, 0f, 1f);
        float dx = p.x - (a.x + t * abX);
        float dz = p.z - (a.z + t * abZ);
        return FastMath.sqrt(dx * dx + dz * dz);
    }

    private static float bankHeight(float lateralDistance, float bankDegrees) {
        return FastMath.tan(bankDegrees * FastMath.DEG_TO_RAD) * lateralDistance;
    }

    private static Vector3f bankedEdge(Vector3f center, Vector3f right, float lateralDistance,
                                       float bankDegrees, float verticalOffset) {
        return center.add(right.mult(lateralDistance)).addLocal(0f,
                verticalOffset + bankHeight(lateralDistance, bankDegrees), 0f);
    }

    private static Vector3f bankedNormal(Vector3f direction, float bankDegrees) {
        Vector3f forward = direction.normalize();
        Vector3f planar = new Vector3f(forward.x, 0f, forward.z).normalizeLocal();
        Vector3f right = new Vector3f(planar.z, 0f, -planar.x);
        Vector3f slopeNormal = forward.cross(right).normalizeLocal();
        return slopeNormal.subtract(right.mult(FastMath.tan(bankDegrees * FastMath.DEG_TO_RAD)))
                .normalizeLocal();
    }

    private static Vector3f vector(TrackDefinition.Waypoint point) {
        return new Vector3f(point.x, point.y, point.z);
    }

    private static Material litMaterial(AssetManager assets, ColorRGBA color) {
        Material material = new Material(assets, "Common/MatDefs/Light/Lighting.j3md");
        material.setBoolean("UseMaterialColors", true);
        material.setColor("Diffuse", color);
        material.setColor("Ambient", color.mult(0.55f));
        material.setColor("Specular", new ColorRGBA(0.08f, 0.08f, 0.08f, 1f));
        material.setFloat("Shininess", 8f);
        return material;
    }

    private static Material vertexColorMaterial(AssetManager assets) {
        Material material = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        material.setBoolean("VertexColor", true);
        return material;
    }

    public record SurfaceSample(float height, Vector3f direction, Vector3f normal) { }
    public record RoadSample(Vector3f point, float distance, int segmentIndex) { }
}
