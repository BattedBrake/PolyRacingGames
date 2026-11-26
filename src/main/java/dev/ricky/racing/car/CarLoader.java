package dev.ricky.racing.car;

import com.google.gson.Gson;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class CarLoader {
    private final Gson gson = new Gson();

    public CarDefinition load(Path file) throws IOException {
        Path normalized = file.toAbsolutePath().normalize();
        if (!Files.isRegularFile(normalized)) {
            throw new IOException("File konfigurasi mobil tidak ditemukan: " + normalized);
        }
        try (Reader reader = Files.newBufferedReader(normalized, StandardCharsets.UTF_8)) {
            CarDefinition definition = gson.fromJson(reader, CarDefinition.class);
            if (definition == null) throw new IOException("File konfigurasi mobil kosong: " + normalized);
            definition.validate();
            return definition;
        } catch (RuntimeException exception) {
            throw new IOException("Format konfigurasi mobil tidak valid: " + normalized, exception);
        }
    }
}
