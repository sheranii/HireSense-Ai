package com.hiresense.notification;

import com.hiresense.common.ApiException;
import com.hiresense.common.PageResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class NotificationService {
    private final NotificationRepository repository;

    public NotificationService(NotificationRepository repository) {
        this.repository = repository;
    }

    public void notify(UUID userId, String title, String message, String type, String link) {
        Notification n = new Notification();
        n.userId = userId;
        n.title = title;
        n.message = message;
        n.type = type;
        n.link = link;
        repository.save(n);
    }

    public PageResponse<Notification> list(UUID userId, int page, int size) {
        return PageResponse.from(pageFor(userId, page, size), n -> n);
    }

    public org.springframework.data.domain.Page<Notification> pageFor(UUID userId, int page, int size) {
        return repository.findByUserIdOrderByCreatedAtDesc(userId,
                PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 50))));
    }

    public long unreadCount(UUID userId) {
        return repository.countByUserIdAndIsReadFalse(userId);
    }

    @Transactional
    public int markAllRead(UUID userId) {
        return repository.markAllRead(userId);
    }

    @Transactional
    public void markRead(UUID userId, UUID id) {
        if (repository.markRead(id, userId) == 0) {
            throw ApiException.notFound("Notification not found");
        }
    }
}
