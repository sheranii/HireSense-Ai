package com.hiresense.resume;

import com.hiresense.common.ApiException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * PostgreSQL-backed resume storage for hosts whose local disk is ephemeral
 * (for example Render Free). Files survive restarts, redeploys and spin-downs.
 */
@Service
@ConditionalOnProperty(name = "app.storage.backend", havingValue = "database")
public class DatabaseFileStorage implements ResumeFileStorage {
    private final ResumeFileRepository files;

    public DatabaseFileStorage(ResumeFileRepository files) {
        this.files = files;
    }

    @Override
    public String store(UUID candidateId, byte[] bytes) {
        String key = candidateId + "/" + UUID.randomUUID() + ".bin";
        ResumeFile file = new ResumeFile();
        file.storageKey = key;
        file.content = bytes;
        file.sizeBytes = bytes.length;
        files.save(file);
        return key;
    }

    @Override
    public byte[] load(String key) {
        return files.findById(key)
                .map(f -> f.content)
                .orElseThrow(() -> ApiException.notFound("Resume file is not available"));
    }

    @Override
    public void delete(String key) {
        if (key != null && files.existsById(key)) {
            files.deleteById(key);
        }
    }
}
