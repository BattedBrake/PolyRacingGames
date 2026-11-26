package dev.ricky.racing.car;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CarLoaderTest {
    @Test
    void loadsSampleCar() throws Exception {
        CarDefinition car = new CarLoader().load(Path.of("cars", "sample", "car.json"));
        assertEquals("DTM / GT3 Low Poly", car.name);
        assertEquals(2.08f, car.collisionWidth);
        assertEquals(4.35f, car.collisionLength);
        assertEquals(0.62f, car.collisionBounciness);
        assertEquals(6, car.gearMaxSpeedsKph.length);
        assertEquals(295f, car.maxForwardSpeedKph);
    }

    @Test
    void loadsMotorcycleWithCompactHitbox() throws Exception {
        CarDefinition vehicle = new CarLoader().load(Path.of("cars", "motorcycle", "car.json"));
        assertEquals("Moto Sport 1000 Low Poly", vehicle.name);
        assertEquals("motorcycle", vehicle.bodyStyle);
        assertEquals(0.82f, vehicle.collisionWidth);
        assertEquals(6, vehicle.gearMaxSpeedsKph.length);
        assertEquals(299f, vehicle.maxForwardSpeedKph);
        assertEquals(14200f, vehicle.maximumRpm);
    }

    @Test
    void loadsFormulaCarWithEightGears() throws Exception {
        CarDefinition car = new CarLoader().load(Path.of("cars", "formula", "car.json"));
        assertEquals("Formula 2026 Low Poly", car.name);
        assertEquals("formula", car.bodyStyle);
        assertEquals(8, car.gearMaxSpeedsKph.length);
        assertEquals(335f, car.maxForwardSpeedKph);
        assertEquals(15000f, car.maximumRpm);
        assertEquals(3.9f, car.thirdPersonDistance);
        assertEquals(30f, car.thirdPersonFovDegrees);
    }
}
