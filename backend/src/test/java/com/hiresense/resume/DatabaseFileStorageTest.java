package com.hiresense.resume;

import com.hiresense.common.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifies the PostgreSQL-backed resume storage used on hosts with an
 * ephemeral disk (Render Free). Runs on the H2 test database.
 */
@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = "app.storage.backend=database")
class DatabaseFileStorageTest {
    @Autowired
    ResumeFileStorage storage;

    @Test
    void storesLoadsAndDeletesResumeFiles() {
        assertThat(storage).isInstanceOf(DatabaseFileStorage.class);
        byte[] content = "Maya Chen - Senior Backend Engineer".getBytes(StandardCharsets.UTF_8);
        String key = storage.store(UUID.randomUUID(), content);

        assertThat(storage.load(key)).isEqualTo(content);

        storage.delete(key);
        assertThatThrownBy(() -> storage.load(key))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("not available");
    }
}
