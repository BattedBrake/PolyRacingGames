package dev.ricky.racing.track;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class TrackLoader {
    private final Gson gson = new GsonBuilder().create();

    public TrackDefinition load(Path file) throws IOException {
        Path normalized = file.toAbsolutePath().normalize();
        if (!Files.isRegularFile(normalized)) {
            throw new IOException("File track tidak ditemukan: " + normalized);
        }
        try (Reader reader = Files.newBufferedReader(normalized, StandardCharsets.UTF_8)) {
            TrackDefinition definition = gson.fromJson(reader, TrackDefinition.class);
            if (definition == null) {
                throw new IOException("File track kosong: " + normalized);
            }
            definition.validate();
            return definition;
        } catch (RuntimeException exception) {
            throw new IOException("Format track tidak valid: " + normalized, exception);
        }
    }
}
