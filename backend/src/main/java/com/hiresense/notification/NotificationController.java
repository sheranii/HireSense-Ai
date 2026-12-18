package com.hiresense.notification;

import com.hiresense.common.ApiResponse;
import com.hiresense.common.PageResponse;
import com.hiresense.security.UserPrincipal;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
@Tag(name = "Notifications")
public class NotificationController {
    public record NotificationDto(UUID id, String title, String message, String type, String link, boolean read,
                                  java.time.Instant createdAt) {}

    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<PageResponse<NotificationDto>> list(@AuthenticationPrincipal UserPrincipal principal,
                                                           @RequestParam(defaultValue = "0") int page,
                                                           @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(PageResponse.from(
                service.pageFor(principal.getId(), page, size),
                n -> new NotificationDto(n.id, n.title, n.message, n.type, n.link, n.isRead, n.createdAt)));
    }

    @GetMapping("/unread-count")
    public ApiResponse<Map<String, Long>> unread(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(Map.of("count", service.unreadCount(principal.getId())));
    }

    @PostMapping("/{id}/read")
    public ApiResponse<Void> read(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
        service.markRead(principal.getId(), id);
        return ApiResponse.ok(null);
    }

    @PostMapping("/read-all")
    public ApiResponse<Map<String, Integer>> readAll(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(Map.of("updated", service.markAllRead(principal.getId())));
    }
}
