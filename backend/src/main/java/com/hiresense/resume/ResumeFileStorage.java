package com.hiresense.resume;

import java.util.UUID;

/**
 * Persistence for uploaded resume files. The default deployment uses the
 * local disk ({@code app.storage.backend=disk}); managed hosts without a
 * persistent disk use PostgreSQL ({@code app.storage.backend=database}).
 */
public interface ResumeFileStorage {
    /** Stores the bytes under a new random key and returns that key. */
    String store(UUID candidateId, byte[] bytes);

    /** Returns the stored bytes, or throws a 404 ApiException when missing. */
    byte[] load(String key);

    /** Deletes the file if it exists; never throws for a missing file. */
    void delete(String key);
}
