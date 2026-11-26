package dev.ricky.racing;

import com.jme3.app.SimpleApplication;
import com.jme3.font.BitmapText;
import com.jme3.input.KeyInput;
import com.jme3.input.MouseInput;
import com.jme3.input.Joystick;
import com.jme3.input.JoystickAxis;
import com.jme3.input.RawInputListener;
import com.jme3.input.controls.ActionListener;
import com.jme3.input.controls.AnalogListener;
import com.jme3.input.controls.JoyAxisTrigger;
import com.jme3.input.controls.JoyButtonTrigger;
import com.jme3.input.controls.KeyTrigger;
import com.jme3.input.controls.MouseAxisTrigger;
import com.jme3.input.controls.MouseButtonTrigger;
import com.jme3.input.event.JoyAxisEvent;
import com.jme3.input.event.JoyButtonEvent;
import com.jme3.input.event.KeyInputEvent;
import com.jme3.input.event.MouseButtonEvent;
import com.jme3.input.event.MouseMotionEvent;
import com.jme3.input.event.TouchEvent;
import com.jme3.light.AmbientLight;
import com.jme3.light.DirectionalLight;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.VertexBuffer;
import com.jme3.scene.shape.Quad;
import com.jme3.system.AppSettings;
import com.jme3.util.BufferUtils;
import dev.ricky.racing.car.ArcadeCar;
import dev.ricky.racing.car.BotDriver;
import dev.ricky.racing.car.CarDefinition;
import dev.ricky.racing.car.CarLoader;
import dev.ricky.racing.race.RaceProgress;
import dev.ricky.racing.track.TrackDefinition;
import dev.ricky.racing.track.TrackLoader;
import dev.ricky.racing.track.TrackScene;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

public final class RacingGame extends SimpleApplication implements ActionListener, AnalogListener {
    private enum Mode { MENU, RACING }
    private enum CameraMode { THIRD_PERSON, COCKPIT }
    private enum MenuPage { TRACK, CAR, OPTIONS }

    private static final float MINIMAP_SIZE = 210f;
    private static final float MINIMAP_MARGIN = 24f;
    private static final int MAX_BOTS = 10;

    private Path trackPath;
    private Path carPath;
    private final boolean[] controls = new boolean[4];
    private float controllerThrottle;
    private float controllerBrake;
    private float controllerSteerLeft;
    private float controllerSteerRight;
    private float controllerLookX;
    private float controllerLookY;
    private boolean controllerBrakeButton;
    private boolean menuStickHorizontalLatched;
    private boolean menuStickVerticalLatched;
    private int connectedControllerCount;
    private final List<String> connectedControllerNames = new ArrayList<>();
    private final Set<Integer> rawXboxControllerIds = new HashSet<>();
    private final List<BotDriver> botDrivers = new ArrayList<>();
    private final List<ArcadeCar> cars = new ArrayList<>();
    private final List<RaceProgress> progress = new ArrayList<>();
    private final List<TrackChoice> trackChoices = new ArrayList<>();
    private final List<CarChoice> carChoices = new ArrayList<>();

    private Mode mode = Mode.MENU;
    private MenuPage menuPage = MenuPage.TRACK;
    private int botCount = 3;
    private boolean nightMode;
    private TrackScene track;
    private ArcadeCar player;
    private RaceProgress playerProgress;
    private Node raceRoot;
    private BitmapText menuText;
    private BitmapText hudText;
    private Node minimapNode;
    private final Map<ArcadeCar, Geometry> minimapMarkers = new IdentityHashMap<>();
    private float minimapMinX;
    private float minimapMinZ;
    private float minimapScale;
    private float minimapOffsetX;
    private float minimapOffsetY;
    private CameraMode cameraMode = CameraMode.THIRD_PERSON;
    private boolean lookingAround;
    private float orbitYaw;
    private float orbitPitch;
    private float appliedCameraFov = -1f;

    public RacingGame(Path trackPath, Path carPath) {
        this.trackPath = trackPath;
        this.carPath = carPath;
    }

    public static void main(String[] args) {
        Path track = Path.of("tracks", "sample", "track.json");
        Path car = Path.of("cars", "sample", "car.json");
        boolean startAtNight = false;
        for (String arg : args) {
            if (arg.startsWith("--track=")) {
                track = Path.of(arg.substring("--track=".length()));
            }
            if (arg.startsWith("--car=")) {
                car = Path.of(arg.substring("--car=".length()));
            }
            if (arg.equals("--night")) {
                startAtNight = true;
            }
        }

        RacingGame game = new RacingGame(track, car);
        game.nightMode = startAtNight;
        AppSettings settings = new AppSettings(true);
        settings.setTitle("Java Racing Foundation");
        settings.setResolution(1280, 720);
        settings.setVSync(true);
        settings.setUseJoysticks(true);
        game.setSettings(settings);
        game.setShowSettings(false);
        game.start();
    }

    @Override
    public void simpleInitApp() {
        flyCam.setEnabled(false);
        viewPort.setBackgroundColor(new ColorRGBA(0.52f, 0.72f, 0.9f, 1f));
        cam.setFrustumNear(0.08f);
        cam.setFrustumFar(5000f);
        discoverTracks();
        discoverCars();
        setupInput();
        setupText();
        showMenu();
    }

    private void setupInput() {
        map("accelerate", KeyInput.KEY_W, KeyInput.KEY_UP);
        map("brake", KeyInput.KEY_S, KeyInput.KEY_DOWN);
        map("left", KeyInput.KEY_A, KeyInput.KEY_LEFT);
        map("right", KeyInput.KEY_D, KeyInput.KEY_RIGHT);
        map("reset", KeyInput.KEY_R);
        map("start", KeyInput.KEY_RETURN);
        map("menu", KeyInput.KEY_ESCAPE);
        map("bot-cycle", KeyInput.KEY_B);
        map("car-cycle", KeyInput.KEY_M);
        map("night-toggle", KeyInput.KEY_N);
        map("camera-toggle", KeyInput.KEY_C);
        inputManager.addMapping("look-around", new MouseButtonTrigger(MouseInput.BUTTON_RIGHT));
        inputManager.addMapping("look-left", new MouseAxisTrigger(MouseInput.AXIS_X, true));
        inputManager.addMapping("look-right", new MouseAxisTrigger(MouseInput.AXIS_X, false));
        inputManager.addMapping("look-up", new MouseAxisTrigger(MouseInput.AXIS_Y, false));
        inputManager.addMapping("look-down", new MouseAxisTrigger(MouseInput.AXIS_Y, true));
        inputManager.addListener(this, "look-around", "look-left", "look-right", "look-up", "look-down");
        for (int i = 0; i < 9; i++) {
            map("track-" + (i + 1), KeyInput.KEY_1 + i);
        }
        setupControllers();
    }

    private void setupControllers() {
        Joystick[] joysticks = inputManager.getJoysticks();
        if (joysticks == null) return;
        for (Joystick joystick : joysticks) {
            if (joystick == null) continue;
            connectedControllerCount++;
            connectedControllerNames.add(joystick.getName());
            System.out.printf("Controller %d: %s (%d axes, %d buttons)%n",
                    joystick.getJoyId(), joystick.getName(), joystick.getAxisCount(),
                    joystick.getButtonCount());
            for (JoystickAxis axis : joystick.getAxes()) {
                System.out.printf("  axis id=%d logical=%s name=%s analog=%s deadZone=%.3f%n",
                        axis.getAxisId(), axis.getLogicalId(), axis.getName(), axis.isAnalog(),
                        axis.getDeadZone());
            }
            boolean glfwXboxLayout = joystick.getName().toLowerCase().contains("xbox")
                    && joystick.getAxisCount() >= 6;
            if (glfwXboxLayout) rawXboxControllerIds.add(joystick.getJoyId());
            JoystickAxis steering = glfwXboxLayout
                    ? controllerAxisById(joystick, 0) : joystick.getXAxis();
            if (steering != null && !glfwXboxLayout) {
                addControllerAxis("pad-steer-right", joystick, steering, false);
                addControllerAxis("pad-steer-left", joystick, steering, true);
            }

            JoystickAxis rightTrigger = glfwXboxLayout
                    ? controllerAxisById(joystick, 5)
                    : joystick.getAxis(JoystickAxis.RIGHT_TRIGGER);
            JoystickAxis leftTrigger = glfwXboxLayout
                    ? controllerAxisById(joystick, 4)
                    : joystick.getAxis(JoystickAxis.LEFT_TRIGGER);
            if (rightTrigger != null && leftTrigger != null && !glfwXboxLayout) {
                addControllerAxis("pad-accelerate", joystick, rightTrigger, false);
                addControllerAxis("pad-brake", joystick, leftTrigger, false);
            } else if (!glfwXboxLayout) {
                // Beberapa DirectInput controller melaporkan kedua trigger sebagai
                // satu sumbu Z: RT negatif dan LT positif.
                JoystickAxis combinedTriggers = joystick.getAxis(JoystickAxis.Z_AXIS);
                if (combinedTriggers != null) {
                    addControllerAxis("pad-accelerate", joystick, combinedTriggers, true);
                    addControllerAxis("pad-brake", joystick, combinedTriggers, false);
                }
            }

            JoystickAxis povX = glfwXboxLayout ? null : joystick.getPovXAxis();
            if (povX != null) {
                addControllerAxis("pad-next", joystick, povX, false);
                addControllerAxis("pad-previous", joystick, povX, true);
            }
            addControllerButton("start", joystick, 0);          // A / Cross
            addControllerButton("menu", joystick, 1);           // B / Circle
            addControllerButton("reset", joystick, 2);          // X / Square
            addControllerButton("camera-toggle", joystick, 3);  // Y / Triangle
            addControllerButton("pad-previous", joystick, 4);   // LB / L1
            addControllerButton("pad-next", joystick, 5);       // RB / R1
            addControllerButton("pad-brake-button", joystick, 5); // R1
        }
        inputManager.addListener(this, "pad-steer-left", "pad-steer-right",
                "pad-accelerate", "pad-brake", "pad-brake-button",
                "pad-previous", "pad-next");
        if (!rawXboxControllerIds.isEmpty()) setupRawXboxAxes();
    }

    private void setupRawXboxAxes() {
        inputManager.addRawInputListener(new RawInputListener() {
            @Override
            public void onJoyAxisEvent(JoyAxisEvent event) {
                if (!rawXboxControllerIds.contains(event.getJoyIndex())) return;
                float raw = FastMath.clamp(event.getRawValue(), -1f, 1f);
                handleControllerMenuAxis(event.getAxis().getAxisId(), raw);
                switch (event.getAxis().getAxisId()) {
                    case 0 -> {
                        float steering = applyControllerDeadZone(raw, 0.12f);
                        controllerSteerLeft = Math.max(0f, -steering);
                        controllerSteerRight = Math.max(0f, steering);
                    }
                    case 4 -> controllerBrake = (raw + 1f) * 0.5f;
                    case 5 -> controllerThrottle = (raw + 1f) * 0.5f;
                    case 2 -> controllerLookX = applyControllerDeadZone(raw, 0.16f);
                    case 3 -> controllerLookY = applyControllerDeadZone(raw, 0.16f);
                    default -> { }
                }
            }

            @Override public void beginInput() { }
            @Override public void endInput() { }
            @Override public void onJoyButtonEvent(JoyButtonEvent event) { }
            @Override public void onMouseMotionEvent(MouseMotionEvent event) { }
            @Override public void onMouseButtonEvent(MouseButtonEvent event) { }
            @Override public void onKeyEvent(KeyInputEvent event) { }
            @Override public void onTouchEvent(TouchEvent event) { }
        });
    }

    private void handleControllerMenuAxis(int axisId, float value) {
        if (mode != Mode.MENU) return;
        if (axisId == 0) {
            if (Math.abs(value) < 0.35f) {
                menuStickHorizontalLatched = false;
            } else if (!menuStickHorizontalLatched && Math.abs(value) > 0.65f) {
                cycleMenuSelection(value > 0f ? 1 : -1);
                menuStickHorizontalLatched = true;
            }
        } else if (axisId == 1) {
            if (Math.abs(value) < 0.35f) {
                menuStickVerticalLatched = false;
            } else if (!menuStickVerticalLatched && Math.abs(value) > 0.65f) {
                cycleMenuSelection(value > 0f ? 1 : -1);
                menuStickVerticalLatched = true;
            }
        }
    }

    private static float applyControllerDeadZone(float value, float deadZone) {
        float magnitude = Math.abs(value);
        if (magnitude <= deadZone) return 0f;
        return Math.copySign((magnitude - deadZone) / (1f - deadZone), value);
    }

    private JoystickAxis controllerAxisById(Joystick joystick, int axisId) {
        for (JoystickAxis axis : joystick.getAxes()) {
            if (axis.getAxisId() == axisId) return axis;
        }
        return null;
    }

    private void addControllerAxis(String mapping, Joystick joystick,
                                   JoystickAxis axis, boolean negative) {
        inputManager.addMapping(mapping,
                new JoyAxisTrigger(joystick.getJoyId(), axis.getAxisId(), negative));
    }

    private void addControllerButton(String mapping, Joystick joystick, int button) {
        if (button >= joystick.getButtonCount()) return;
        inputManager.addMapping(mapping, new JoyButtonTrigger(joystick.getJoyId(), button));
    }

    private void discoverTracks() {
        Path requested = trackPath.toAbsolutePath().normalize();
        try (Stream<Path> folders = Files.list(Path.of("tracks"))) {
            folders.filter(Files::isDirectory)
                    .map(folder -> folder.resolve("track.json"))
                    .filter(Files::isRegularFile)
                    .sorted(Comparator.comparingInt(RacingGame::trackSortOrder)
                            .thenComparing(Path::toString))
                    .limit(9)
                    .forEach(file -> {
                        try {
                            trackChoices.add(new TrackChoice(file, new TrackLoader().load(file).name));
                        } catch (IOException ignored) {
                            // Track rusak tetap ditolak saat start dan tidak memenuhi daftar pilihan.
                        }
                    });
        } catch (IOException ignored) {
            // Path yang diberikan lewat argumen masih dapat digunakan.
        }

        boolean requestedListed = trackChoices.stream()
                .anyMatch(choice -> choice.path().toAbsolutePath().normalize().equals(requested));
        if (!requestedListed && Files.isRegularFile(trackPath) && trackChoices.size() < 9) {
            try {
                trackChoices.add(new TrackChoice(trackPath, new TrackLoader().load(trackPath).name));
            } catch (IOException ignored) {
                // Pesan kesalahan yang lebih lengkap akan tampil ketika balapan dimulai.
            }
        }
        for (TrackChoice choice : trackChoices) {
            if (choice.path().toAbsolutePath().normalize().equals(requested)) {
                trackPath = choice.path();
                break;
            }
        }
    }

    private void discoverCars() {
        Path requested = carPath.toAbsolutePath().normalize();
        try (Stream<Path> folders = Files.list(Path.of("cars"))) {
            folders.filter(Files::isDirectory)
                    .map(folder -> folder.resolve("car.json"))
                    .filter(Files::isRegularFile)
                    .sorted(Comparator.comparingInt(RacingGame::carSortOrder)
                            .thenComparing(Path::toString))
                    .limit(9)
                    .forEach(file -> {
                        try {
                            CarDefinition definition = new CarLoader().load(file);
                            carChoices.add(new CarChoice(file, definition.name,
                                    definition.gearMaxSpeedsKph.length,
                                    definition.maxForwardSpeedKph,
                                    definition.referenceMassKg,
                                    definition.referencePowerHp));
                        } catch (IOException ignored) {
                            // Konfigurasi yang rusak tidak ditampilkan di menu.
                        }
                    });
        } catch (IOException ignored) {
            // Path dari argumen masih tetap bisa digunakan.
        }

        boolean requestedListed = carChoices.stream()
                .anyMatch(choice -> choice.path().toAbsolutePath().normalize().equals(requested));
        if (!requestedListed && Files.isRegularFile(carPath) && carChoices.size() < 9) {
            try {
                CarDefinition definition = new CarLoader().load(carPath);
                carChoices.add(new CarChoice(carPath, definition.name,
                        definition.gearMaxSpeedsKph.length, definition.maxForwardSpeedKph,
                        definition.referenceMassKg, definition.referencePowerHp));
            } catch (IOException ignored) {
                // Kesalahan lengkap ditampilkan ketika balapan dimulai.
            }
        }
        for (CarChoice choice : carChoices) {
            if (choice.path().toAbsolutePath().normalize().equals(requested)) {
                carPath = choice.path();
                break;
            }
        }
    }

    private void map(String name, int... keys) {
        KeyTrigger[] triggers = new KeyTrigger[keys.length];
        for (int i = 0; i < keys.length; i++) triggers[i] = new KeyTrigger(keys[i]);
        inputManager.addMapping(name, triggers);
        inputManager.addListener(this, name);
    }

    private static int trackSortOrder(Path file) {
        String folder = file.getParent() == null ? "" : file.getParent().getFileName().toString();
        return switch (folder.toLowerCase()) {
            case "sample" -> 0;
            case "spa" -> 1;
            case "monaco" -> 2;
            default -> 10;
        };
    }

    private static int carSortOrder(Path file) {
        String folder = file.getParent() == null ? "" : file.getParent().getFileName().toString();
        return switch (folder.toLowerCase()) {
            case "sample" -> 0;
            case "formula" -> 1;
            case "motorcycle" -> 2;
            default -> 10;
        };
    }

    private void setupText() {
        menuText = new BitmapText(guiFont);
        menuText.setSize(28f);
        menuText.setLocalTranslation(55f, settings.getHeight() - 70f, 0f);
        guiNode.attachChild(menuText);

        hudText = new BitmapText(guiFont);
        hudText.setSize(22f);
        hudText.setLocalTranslation(25f, settings.getHeight() - 30f, 0f);
        guiNode.attachChild(hudText);
    }

    private void showMenu() {
        mode = Mode.MENU;
        inputManager.setCursorVisible(true);
        lookingAround = false;
        orbitYaw = 0f;
        orbitPitch = 0f;
        controls[0] = controls[1] = controls[2] = controls[3] = false;
        if (raceRoot != null) raceRoot.removeFromParent();
        if (minimapNode != null) {
            minimapNode.removeFromParent();
            minimapNode = null;
        }
        minimapMarkers.clear();
        viewPort.setBackgroundColor(nightMode
                ? new ColorRGBA(0.002f, 0.004f, 0.012f, 1f)
                : new ColorRGBA(0.52f, 0.72f, 0.9f, 1f));
        hudText.setText("");
        CarChoice selectedCar = carChoices.stream()
                .filter(choice -> choice.path().equals(carPath))
                .findFirst().orElse(null);
        String carDescription = selectedCar == null ? carPath.toString()
                : String.format("%s | %.0f hp | %.0f kg | %d gigi | %.0f km/h",
                selectedCar.name(), selectedCar.powerHp(), selectedCar.massKg(),
                selectedCar.gears(), selectedCar.topSpeedKph());
        switch (menuPage) {
            case TRACK -> {
                StringBuilder tracks = new StringBuilder();
                for (int i = 0; i < trackChoices.size(); i++) {
                    TrackChoice choice = trackChoices.get(i);
                    tracks.append("\n").append(i + 1).append(". ")
                            .append(choice.path().equals(trackPath) ? "> " : "  ")
                            .append(choice.name());
                }
                menuText.setText("JAVA RACING  |  LANGKAH 1/3\n\nPILIH TRACK:" + tracks +
                        "\n\nAngka / joystick kiri / D-pad / bumper = pilih\nENTER / A = lanjut ke pilihan mobil" +
                        controllerStatus());
            }
            case CAR -> {
                StringBuilder carList = new StringBuilder();
                for (int i = 0; i < carChoices.size(); i++) {
                    CarChoice choice = carChoices.get(i);
                    carList.append("\n").append(i + 1).append(". ")
                            .append(choice.path().equals(carPath) ? "> " : "  ")
                            .append(String.format("%s | %.0f hp | %.0f kg | %d gigi | %.0f km/h",
                                    choice.name(), choice.powerHp(), choice.massKg(),
                                    choice.gears(), choice.topSpeedKph()));
                }
                menuText.setText("JAVA RACING  |  LANGKAH 2/3\n\nPILIH MOBIL:" + carList +
                        "\n\nTerpilih: " + carDescription +
                        "\nAngka / joystick kiri / D-pad / bumper = pilih\nESC / B = kembali  |  ENTER / A = lanjut" +
                        controllerStatus());
            }
            case OPTIONS -> menuText.setText("JAVA RACING  |  LANGKAH 3/3\n\nPENGATURAN BALAPAN" +
                    "\n\nTrack: " + selectedTrackName() +
                    "\nMobil: " + carDescription +
                    "\nBot: " + botCount + " (B = ganti)" +
                    "\nWaktu: " + (nightMode ? "MALAM" : "SIANG") + " (N = ganti)" +
                    "\n\nESC / B = kembali  |  ENTER / A = mulai balapan" +
                    "\n\nController: stick kiri setir, R2 gas, R1 rem, stick kanan lihat sekitar" +
                    "\nKeyboard: WASD/panah, C kamera, klik kanan lihat sekitar, R reset" +
                    controllerStatus());
        }
    }

    private String controllerStatus() {
        return connectedControllerCount == 0
                ? "\n\nController: belum terdeteksi (colok lalu restart game)"
                : "\n\nController terdeteksi: " + String.join(", ", connectedControllerNames);
    }

    private String selectedTrackName() {
        return trackChoices.stream().filter(choice -> choice.path().equals(trackPath))
                .map(TrackChoice::name).findFirst().orElse(trackPath.toString());
    }

    private void startRace() {
        TrackDefinition definition;
        CarDefinition carDefinition;
        try {
            definition = new TrackLoader().load(trackPath);
            carDefinition = new CarLoader().load(carPath);
        } catch (IOException exception) {
            menuText.setText("Gagal membuka data game:\n" + exception.getMessage() + "\n\nPerbaiki file lalu tekan ENTER.");
            return;
        }

        if (raceRoot != null) raceRoot.removeFromParent();
        raceRoot = new Node("race");
        rootNode.attachChild(raceRoot);
        botDrivers.clear();
        cars.clear();
        progress.clear();
        track = new TrackScene(definition);
        try {
            raceRoot.attachChild(track.build(assetManager, trackPath, nightMode));
            configureEnvironmentLighting();
        } catch (RuntimeException exception) {
            raceRoot.removeFromParent();
            menuText.setText("Gagal memuat model track:\n" + exception.getMessage());
            return;
        }

        try {
            player = new ArcadeCar(assetManager, "player", new ColorRGBA(0.95f, 0.18f, 0.08f, 1f),
                    carDefinition, carPath);
            raceRoot.attachChild(player.node());
            cars.add(player);
            registerCarLights(player);
            spawnCar(player, 0);
            playerProgress = new RaceProgress(player, track);
            progress.add(playerProgress);

            ColorRGBA[] botColors = {ColorRGBA.Blue, ColorRGBA.Yellow, ColorRGBA.Green,
                    new ColorRGBA(0.7f, 0.2f, 0.85f, 1f), ColorRGBA.Orange};
            for (int i = 0; i < botCount; i++) {
                ArcadeCar bot = new ArcadeCar(assetManager, "bot-" + (i + 1), botColors[i % botColors.length],
                        carDefinition, carPath);
                raceRoot.attachChild(bot.node());
                cars.add(bot);
                registerCarLights(bot);
                spawnCar(bot, i + 1);
                float botPace = 1.12f + (i % 4) * 0.02f;
                float recoveryLane = ((i % 3) - 1) * 1.15f;
                botDrivers.add(new BotDriver(bot, track, 1, botPace, cars, recoveryLane));
                progress.add(new RaceProgress(bot, track));
            }
        } catch (RuntimeException exception) {
            raceRoot.removeFromParent();
            menuText.setText("Gagal memuat model mobil:\n" + exception.getMessage());
            return;
        }

        cameraMode = CameraMode.THIRD_PERSON;
        lookingAround = false;
        orbitYaw = 0f;
        orbitPitch = 0f;
        buildMinimap();
        updateMinimapMarkers();
        updateFollowCamera(0f, true);

        menuText.setText("");
        mode = Mode.RACING;
        inputManager.setCursorVisible(false);
    }

    private void spawnCar(ArcadeCar car, int gridIndex) {
        Vector3f start = track.waypoint(0);
        Vector3f next = track.waypoint(1);
        Vector3f forward = next.subtract(start).normalizeLocal();
        Vector3f right = new Vector3f(forward.z, 0f, -forward.x);
        int row = gridIndex / 2;
        float side = gridIndex == 0 ? 0f : (gridIndex % 2 == 0 ? -1.6f : 1.6f);
        float rowSpacing = Math.max(4.5f, car.gridSpacingLength());
        Vector3f position = start.subtract(forward.mult(row * rowSpacing)).add(right.mult(side));
        float heading = FastMath.atan2(forward.x, forward.z) + track.definition().spawnHeadingDegrees * FastMath.DEG_TO_RAD;
        car.teleport(position, heading);
    }

    private void resetPlayer() {
        int checkpoint = Math.floorMod(playerProgress.nextCheckpoint() - 1, track.waypointCount());
        Vector3f at = track.waypoint(checkpoint);
        Vector3f forward = track.waypoint(checkpoint + 1).subtract(at).normalizeLocal();
        player.teleport(at, FastMath.atan2(forward.x, forward.z));
    }

    @Override
    public void simpleUpdate(float timeStep) {
        if (mode != Mode.RACING) return;
        float throttle = (controls[0] ? 1f : 0f) + (controls[1] ? -1f : 0f)
                + controllerThrottle - Math.max(controllerBrake,
                controllerBrakeButton ? 1f : 0f);
        throttle = FastMath.clamp(throttle, -1f, 1f);
        // Pada sistem koordinat jMonkeyEngine, yaw positif terlihat sebagai belok kiri
        // dari kamera belakang yang kita gunakan.
        float steering = (controls[2] ? 1f : 0f) + (controls[3] ? -1f : 0f)
                + controllerSteerLeft - controllerSteerRight;
        steering = FastMath.clamp(steering, -1f, 1f);
        boolean onRoad = track.distanceFromRoad(player.position()) <= track.definition().roadWidth * 0.65f;
        player.update(timeStep, throttle, steering, onRoad);
        botDrivers.forEach(bot -> bot.update(timeStep));
        resolveCarCollisions();
        resolveTrackBarriers();
        alignCarsToTrack();
        updateControllerOrbit(timeStep);
        updateFollowCamera(timeStep, false);
        updateMinimapMarkers();
        progress.forEach(RaceProgress::update);

        List<RaceProgress> ranking = new ArrayList<>(progress);
        ranking.sort(Comparator.comparing(RaceProgress::progressScore).reversed());
        int position = ranking.indexOf(playerProgress) + 1;
        String finish = playerProgress.finished() ? "  FINISH!" : "";
        String viewName = cameraMode == CameraMode.COCKPIT ? "Cockpit" : "Third person";
        float controllerSteering = controllerSteerLeft - controllerSteerRight;
        float controllerBraking = Math.max(controllerBrake, controllerBrakeButton ? 1f : 0f);
        String controllerInput = connectedControllerCount == 0 ? "" : String.format(
                "\nPAD  STEER %+.2f  |  GAS %.2f  |  REM %.2f",
                controllerSteering, controllerThrottle, controllerBraking);
        hudText.setText(String.format("%s  |  Lap %d/%d  |  Posisi %d/%d  |  Gigi %s  |  %d RPM  |  %.0f km/h%s\nKamera: %s%s",
                track.definition().name, playerProgress.displayLap(), track.definition().laps,
                position, ranking.size(), player.displayedGear(), player.engineRpm(), player.speedKph(),
                finish, viewName, controllerInput));
    }

    private void updateControllerOrbit(float timeStep) {
        if (cameraMode != CameraMode.THIRD_PERSON) return;
        orbitYaw -= controllerLookX * 4.35f * timeStep;
        orbitPitch -= controllerLookY * 2.35f * timeStep;
        orbitYaw = FastMath.clamp(orbitYaw, -FastMath.PI, FastMath.PI);
        orbitPitch = FastMath.clamp(orbitPitch, -0.52f, 0.96f);
    }

    private void resolveCarCollisions() {
        // Dua iterasi cukup stabil untuk grid kecil tanpa biaya physics engine penuh.
        for (int iteration = 0; iteration < 2; iteration++) {
            for (int i = 0; i < cars.size(); i++) {
                for (int j = i + 1; j < cars.size(); j++) {
                    cars.get(i).resolveCollision(cars.get(j));
                }
            }
        }
    }

    private void resolveTrackBarriers() {
        boolean solidBarriers = "street".equalsIgnoreCase(track.definition().style)
                || "speedway".equalsIgnoreCase(track.definition().style);
        if (!solidBarriers) return;
        float roadHalfWidth = track.definition().roadWidth * 0.5f;
        for (ArcadeCar car : cars) {
            TrackScene.RoadSample road = track.closestRoad(car.position());
            float allowedDistance = Math.max(0.5f, roadHalfWidth - car.barrierClearance());
            if (track.hasBarrier(road, car.position())) {
                car.resolveBarrier(road.point(), allowedDistance);
            }
        }
    }

    private void alignCarsToTrack() {
        for (ArcadeCar car : cars) {
            TrackScene.SurfaceSample surface = track.surfaceAt(car.position());
            car.alignToSurface(surface.height(), surface.direction(), surface.normal());
            car.updateLightTransforms();
        }
    }

    private void registerCarLights(ArcadeCar car) {
        car.setNightMode(nightMode);
        car.lights().forEach(raceRoot::addLight);
    }

    private void configureEnvironmentLighting() {
        viewPort.setBackgroundColor(nightMode
                ? new ColorRGBA(0.002f, 0.004f, 0.012f, 1f)
                : new ColorRGBA(0.52f, 0.72f, 0.9f, 1f));
        AmbientLight ambient = new AmbientLight();
        ambient.setColor(nightMode
                ? new ColorRGBA(0.008f, 0.010f, 0.018f, 1f)
                : new ColorRGBA(0.58f, 0.60f, 0.62f, 1f));
        raceRoot.addLight(ambient);
        if (!nightMode) {
            DirectionalLight sun = new DirectionalLight();
            sun.setColor(new ColorRGBA(1.15f, 1.08f, 0.92f, 1f));
            sun.setDirection(new Vector3f(-0.45f, -1f, -0.25f).normalizeLocal());
            raceRoot.addLight(sun);
        }
    }

    private void updateFollowCamera(float timeStep, boolean snap) {
        Vector3f desiredPosition;
        Vector3f lookTarget;
        float cameraResponse;

        if (cameraMode == CameraMode.COCKPIT) {
            applyCameraFov(player.cockpitFovDegrees());
            // Cockpit harus menempel persis ke mobil. Smoothing posisi membuat kamera
            // tertinggal dan masuk ke bodi ketika mobil melaju kencang.
            desiredPosition = player.cockpitCameraPosition();
            Vector3f forward3d = player.node().getWorldRotation().mult(Vector3f.UNIT_Z).normalizeLocal();
            lookTarget = desiredPosition.add(forward3d.mult(30f));
            cam.setLocation(desiredPosition);
            cam.lookAt(lookTarget, Vector3f.UNIT_Y);
            return;
        } else {
            applyCameraFov(player.thirdPersonFovDegrees());
            boolean controllerOrbitActive = Math.abs(controllerLookX) > 0.04f
                    || Math.abs(controllerLookY) > 0.04f;
            if (!lookingAround && !controllerOrbitActive && !snap) {
                float returnAmount = 1f - (float) Math.exp(-4.2f * timeStep);
                orbitYaw = FastMath.interpolateLinear(returnAmount, orbitYaw, 0f);
                orbitPitch = FastMath.interpolateLinear(returnAmount, orbitPitch, 0f);
            }
            Vector3f orbitDirection = new Quaternion()
                    .fromAngleAxis(orbitYaw, Vector3f.UNIT_Y)
                    .mult(player.forward());
            float horizontalDistance = player.thirdPersonDistance() * FastMath.cos(orbitPitch);
            float cameraHeight = player.thirdPersonHeight()
                    + FastMath.sin(orbitPitch) * player.thirdPersonDistance() * 0.9f;
            desiredPosition = player.position()
                    .subtract(orbitDirection.mult(horizontalDistance))
                    .addLocal(0f, cameraHeight, 0f);
            lookTarget = player.position().addLocal(0f, player.thirdPersonLookHeight(), 0f);
            cameraResponse = lookingAround || controllerOrbitActive ? 15f : 6f;
        }

        if (snap) {
            cam.setLocation(desiredPosition);
        } else {
            float smoothing = 1f - (float) Math.exp(-cameraResponse * timeStep);
            cam.getLocation().interpolateLocal(desiredPosition, smoothing);
        }
        cam.lookAt(lookTarget, Vector3f.UNIT_Y);
    }

    private void applyCameraFov(float verticalFovDegrees) {
        if (Math.abs(appliedCameraFov - verticalFovDegrees) < 0.01f) return;
        float aspect = (float) cam.getWidth() / Math.max(1, cam.getHeight());
        cam.setFrustumPerspective(verticalFovDegrees, aspect, 0.08f, 5000f);
        appliedCameraFov = verticalFovDegrees;
    }

    private void buildMinimap() {
        if (minimapNode != null) minimapNode.removeFromParent();
        minimapMarkers.clear();
        minimapNode = new Node("minimap");
        minimapNode.setLocalTranslation(settings.getWidth() - MINIMAP_SIZE - MINIMAP_MARGIN,
                settings.getHeight() - MINIMAP_SIZE - MINIMAP_MARGIN, 0f);
        guiNode.attachChild(minimapNode);

        Geometry background = new Geometry("minimap-background", new Quad(MINIMAP_SIZE, MINIMAP_SIZE));
        background.setMaterial(guiMaterial(new ColorRGBA(0.008f, 0.012f, 0.018f, 0.72f), true));
        background.setQueueBucket(RenderQueue.Bucket.Gui);
        minimapNode.attachChild(background);

        float maxX = Float.NEGATIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;
        minimapMinX = Float.POSITIVE_INFINITY;
        minimapMinZ = Float.POSITIVE_INFINITY;
        for (int i = 0; i < track.waypointCount(); i++) {
            Vector3f point = track.waypoint(i);
            minimapMinX = Math.min(minimapMinX, point.x);
            maxX = Math.max(maxX, point.x);
            minimapMinZ = Math.min(minimapMinZ, point.z);
            maxZ = Math.max(maxZ, point.z);
        }
        float usableSize = MINIMAP_SIZE - 20f;
        float spanX = Math.max(1f, maxX - minimapMinX);
        float spanZ = Math.max(1f, maxZ - minimapMinZ);
        minimapScale = usableSize / Math.max(spanX, spanZ);
        minimapOffsetX = 10f + (usableSize - spanX * minimapScale) * 0.5f;
        minimapOffsetY = 10f + (usableSize - spanZ * minimapScale) * 0.5f;

        Vector3f[] outline = new Vector3f[track.waypointCount() + 1];
        for (int i = 0; i <= track.waypointCount(); i++) {
            Vector3f point = track.waypoint(i);
            outline[i] = minimapPoint(point, 1f);
        }
        Mesh outlineMesh = new Mesh();
        outlineMesh.setMode(Mesh.Mode.LineStrip);
        outlineMesh.setBuffer(VertexBuffer.Type.Position, 3, BufferUtils.createFloatBuffer(outline));
        outlineMesh.setLineWidth(4f);
        outlineMesh.updateBound();
        Geometry trackOutline = new Geometry("minimap-track", outlineMesh);
        trackOutline.setMaterial(guiMaterial(new ColorRGBA(0.88f, 0.90f, 0.94f, 1f), false));
        trackOutline.setQueueBucket(RenderQueue.Bucket.Gui);
        minimapNode.attachChild(trackOutline);

        ColorRGBA[] markerColors = {new ColorRGBA(1f, 0.12f, 0.05f, 1f), ColorRGBA.Cyan,
                ColorRGBA.Yellow, ColorRGBA.Green, new ColorRGBA(0.82f, 0.35f, 1f, 1f), ColorRGBA.Orange};
        for (int i = 0; i < cars.size(); i++) {
            float size = i == 0 ? 9f : 6f;
            Geometry marker = new Geometry("minimap-car-" + i, new Quad(size, size));
            marker.setMaterial(guiMaterial(markerColors[i % markerColors.length], false));
            marker.setQueueBucket(RenderQueue.Bucket.Gui);
            minimapNode.attachChild(marker);
            minimapMarkers.put(cars.get(i), marker);
        }
    }

    private void updateMinimapMarkers() {
        if (minimapNode == null) return;
        for (Map.Entry<ArcadeCar, Geometry> entry : minimapMarkers.entrySet()) {
            Geometry marker = entry.getValue();
            Vector3f point = minimapPoint(entry.getKey().position(), 3f);
            float halfSize = entry.getKey() == player ? 4.5f : 3f;
            marker.setLocalTranslation(point.x - halfSize, point.y - halfSize, point.z);
        }
    }

    private Vector3f minimapPoint(Vector3f worldPoint, float depth) {
        return new Vector3f(minimapOffsetX + (worldPoint.x - minimapMinX) * minimapScale,
                minimapOffsetY + (worldPoint.z - minimapMinZ) * minimapScale, depth);
    }

    private Material guiMaterial(ColorRGBA color, boolean transparent) {
        Material material = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
        material.setColor("Color", color);
        material.getAdditionalRenderState().setDepthTest(false);
        material.getAdditionalRenderState().setDepthWrite(false);
        if (transparent) {
            material.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Alpha);
        }
        return material;
    }

    @Override
    public void onAction(String name, boolean pressed, float timePerFrame) {
        switch (name) {
            case "accelerate" -> controls[0] = pressed;
            case "brake" -> controls[1] = pressed;
            case "left" -> controls[2] = pressed;
            case "right" -> controls[3] = pressed;
            case "pad-steer-left" -> { if (!pressed) controllerSteerLeft = 0f; }
            case "pad-steer-right" -> { if (!pressed) controllerSteerRight = 0f; }
            case "pad-accelerate" -> { if (!pressed) controllerThrottle = 0f; }
            case "pad-brake" -> { if (!pressed) controllerBrake = 0f; }
            case "pad-brake-button" -> controllerBrakeButton = pressed;
            case "reset" -> { if (pressed && mode == Mode.RACING) resetPlayer(); }
            case "camera-toggle" -> {
                if (pressed && mode == Mode.RACING) {
                    cameraMode = cameraMode == CameraMode.THIRD_PERSON
                            ? CameraMode.COCKPIT : CameraMode.THIRD_PERSON;
                    lookingAround = false;
                    orbitYaw = 0f;
                    orbitPitch = 0f;
                    updateFollowCamera(0f, true);
                } else if (pressed && mode == Mode.MENU && menuPage == MenuPage.OPTIONS) {
                    nightMode = !nightMode;
                    showMenu();
                }
            }
            case "pad-previous" -> {
                if (pressed && mode == Mode.MENU) cycleMenuSelection(-1);
            }
            case "pad-next" -> {
                if (pressed && mode == Mode.MENU) cycleMenuSelection(1);
            }
            case "look-around" -> lookingAround = pressed && mode == Mode.RACING
                    && cameraMode == CameraMode.THIRD_PERSON;
            case "start" -> {
                if (pressed && mode == Mode.MENU) {
                    switch (menuPage) {
                        case TRACK -> { menuPage = MenuPage.CAR; showMenu(); }
                        case CAR -> { menuPage = MenuPage.OPTIONS; showMenu(); }
                        case OPTIONS -> startRace();
                    }
                }
            }
            case "menu" -> {
                if (pressed && mode == Mode.RACING) {
                    menuPage = MenuPage.OPTIONS;
                    showMenu();
                } else if (pressed && mode == Mode.MENU) {
                    switch (menuPage) {
                        case TRACK -> { }
                        case CAR -> { menuPage = MenuPage.TRACK; showMenu(); }
                        case OPTIONS -> { menuPage = MenuPage.CAR; showMenu(); }
                    }
                }
            }
            default -> {
                if (pressed && mode == Mode.MENU && menuPage == MenuPage.OPTIONS
                        && name.equals("bot-cycle")) {
                    botCount = (botCount + 1) % (MAX_BOTS + 1);
                    showMenu();
                }
                if (pressed && mode == Mode.MENU && menuPage == MenuPage.CAR
                        && name.equals("car-cycle") && !carChoices.isEmpty()) {
                    int current = -1;
                    for (int i = 0; i < carChoices.size(); i++) {
                        if (carChoices.get(i).path().equals(carPath)) current = i;
                    }
                    carPath = carChoices.get((current + 1) % carChoices.size()).path();
                    showMenu();
                }
                if (pressed && mode == Mode.MENU && menuPage == MenuPage.OPTIONS
                        && name.equals("night-toggle")) {
                    nightMode = !nightMode;
                    showMenu();
                }
                if (pressed && mode == Mode.MENU && name.startsWith("track-")) {
                    int selection = Integer.parseInt(name.substring("track-".length())) - 1;
                    if (menuPage == MenuPage.TRACK
                            && selection >= 0 && selection < trackChoices.size()) {
                        trackPath = trackChoices.get(selection).path();
                        showMenu();
                    } else if (menuPage == MenuPage.CAR
                            && selection >= 0 && selection < carChoices.size()) {
                        carPath = carChoices.get(selection).path();
                        showMenu();
                    }
                }
            }
        }
    }

    private void cycleMenuSelection(int direction) {
        switch (menuPage) {
            case TRACK -> {
                if (trackChoices.isEmpty()) return;
                int current = 0;
                for (int i = 0; i < trackChoices.size(); i++) {
                    if (trackChoices.get(i).path().equals(trackPath)) current = i;
                }
                trackPath = trackChoices.get(Math.floorMod(current + direction,
                        trackChoices.size())).path();
            }
            case CAR -> {
                if (carChoices.isEmpty()) return;
                int current = 0;
                for (int i = 0; i < carChoices.size(); i++) {
                    if (carChoices.get(i).path().equals(carPath)) current = i;
                }
                carPath = carChoices.get(Math.floorMod(current + direction,
                        carChoices.size())).path();
            }
            case OPTIONS -> botCount = Math.floorMod(botCount + direction, MAX_BOTS + 1);
        }
        showMenu();
    }

    @Override
    public void onAnalog(String name, float value, float timePerFrame) {
        switch (name) {
            case "pad-steer-left" -> controllerSteerLeft = value;
            case "pad-steer-right" -> controllerSteerRight = value;
            case "pad-accelerate" -> controllerThrottle = value;
            case "pad-brake" -> controllerBrake = value;
            default -> { }
        }
        if (mode != Mode.RACING || cameraMode != CameraMode.THIRD_PERSON || !lookingAround) return;
        float sensitivity = 2.6f;
        switch (name) {
            case "look-left" -> orbitYaw += value * sensitivity;
            case "look-right" -> orbitYaw -= value * sensitivity;
            case "look-up" -> orbitPitch += value * sensitivity;
            case "look-down" -> orbitPitch -= value * sensitivity;
            default -> { }
        }
        orbitYaw = FastMath.clamp(orbitYaw, -FastMath.PI, FastMath.PI);
        orbitPitch = FastMath.clamp(orbitPitch, -0.52f, 0.96f);
    }

    private record TrackChoice(Path path, String name) { }
    private record CarChoice(Path path, String name, int gears, float topSpeedKph,
                             float massKg, float powerHp) { }
}
