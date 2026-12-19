package com.hiresense.resume;

import com.hiresense.common.ApiException;
import com.hiresense.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

/**
 * Local disk storage for resumes. Files are addressed by random keys and
 * never by user-supplied names, which prevents path traversal.
 */
@Service
@ConditionalOnProperty(name = "app.storage.backend", havingValue = "disk", matchIfMissing = true)
public class FileStorageService implements ResumeFileStorage {
    private static final Logger log = LoggerFactory.getLogger(FileStorageService.class);
    private final Path root;

    public FileStorageService(AppProperties properties) {
        this.root = Path.of(properties.storage().path()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot create storage directory " + root, e);
        }
    }

    public String store(UUID candidateId, byte[] bytes) {
        String key = candidateId + "/" + UUID.randomUUID() + ".bin";
        Path target = resolve(key);
        try {
            Files.createDirectories(target.getParent());
            Path temp = Files.createTempFile(target.getParent(), "upload-", ".tmp");
            Files.write(temp, bytes);
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return key;
        } catch (IOException e) {
            log.error("Failed to store resume file", e);
            throw new IllegalStateException("Could not store the uploaded file");
        }
    }

    public byte[] load(String key) {
        try {
            return Files.readAllBytes(resolve(key));
        } catch (IOException e) {
            throw ApiException.notFound("Resume file is not available");
        }
    }

    public void delete(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException e) {
            log.warn("Could not delete stored file {}: {}", key, e.getMessage());
        }
    }

    private Path resolve(String key) {
        Path path = root.resolve(key).normalize();
        if (!path.startsWith(root)) {
            throw ApiException.badRequest("Invalid storage key");
        }
        return path;
    }
}
