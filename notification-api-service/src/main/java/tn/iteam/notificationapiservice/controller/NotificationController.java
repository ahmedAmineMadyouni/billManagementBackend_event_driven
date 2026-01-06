package tn.iteam.notificationapiservice.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import tn.iteam.common.dto.NotificationDTO;
import tn.iteam.notificationapiservice.service.NotificationService;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * REST Controller for Notification API
 * Provides endpoints to query notification history
 */
@RestController
@RequestMapping("/api/v1/notifications")
@Slf4j
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    /**
     * Get all notifications for a client
     */
    @GetMapping("/client/{clientId}")
    @PreAuthorize("hasRole('ADMIN') or @notificationSecurity.isOwner(authentication, #clientId)")
    public ResponseEntity<Map<String, Object>> getNotificationsByClient(
            @PathVariable Long clientId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "dateEnvoi") String sortBy,
            @RequestParam(defaultValue = "DESC") String sortDir) {

        log.info("REST request to get notifications for client: {}", clientId);

        Sort sort = sortDir.equalsIgnoreCase("DESC")
                ? Sort.by(sortBy).descending()
                : Sort.by(sortBy).ascending();

        Pageable pageable = PageRequest.of(page, size, sort);
        Page<NotificationDTO> notificationPage = notificationService.getNotificationsByClient(clientId, pageable);

        Map<String, Object> response = new HashMap<>();
        response.put("notifications", notificationPage.getContent());
        response.put("currentPage", notificationPage.getNumber());
        response.put("totalItems", notificationPage.getTotalElements());
        response.put("totalPages", notificationPage.getTotalPages());
        response.put("hasNext", notificationPage.hasNext());
        response.put("hasPrevious", notificationPage.hasPrevious());

        return ResponseEntity.ok(response);
    }

    /**
     * Get unread notifications count
     */
    @GetMapping("/client/{clientId}/unread/count")
    @PreAuthorize("hasRole('ADMIN') or @notificationSecurity.isOwner(authentication, #clientId)")
    public ResponseEntity<Map<String, Object>> getUnreadCount(@PathVariable Long clientId) {
        log.info("REST request to get unread notification count for client: {}", clientId);

        Long count = notificationService.getUnreadCount(clientId);

        Map<String, Object> response = new HashMap<>();
        response.put("clientId", clientId);
        response.put("unreadCount", count);

        return ResponseEntity.ok(response);
    }

    /**
     * Get unread notifications
     */
    @GetMapping("/client/{clientId}/unread")
    @PreAuthorize("hasRole('ADMIN') or @notificationSecurity.isOwner(authentication, #clientId)")
    public ResponseEntity<List<NotificationDTO>> getUnreadNotifications(@PathVariable Long clientId) {
        log.info("REST request to get unread notifications for client: {}", clientId);

        List<NotificationDTO> notifications = notificationService.getUnreadNotifications(clientId);

        return ResponseEntity.ok(notifications);
    }

    /**
     * Mark notification as read
     */
    @PatchMapping("/{notificationId}/read")
    @PreAuthorize("hasRole('ADMIN') or @notificationSecurity.isNotificationOwner(authentication, #notificationId)")
    public ResponseEntity<NotificationDTO> markAsRead(@PathVariable Long notificationId) {
        log.info("REST request to mark notification as read: {}", notificationId);

        NotificationDTO notification = notificationService.markAsRead(notificationId);

        return ResponseEntity.ok(notification);
    }

    /**
     * Mark all notifications as read for a client
     */
    @PatchMapping("/client/{clientId}/read-all")
    @PreAuthorize("hasRole('ADMIN') or @notificationSecurity.isOwner(authentication, #clientId)")
    public ResponseEntity<Map<String, Object>> markAllAsRead(@PathVariable Long clientId) {
        log.info("REST request to mark all notifications as read for client: {}", clientId);

        int count = notificationService.markAllAsRead(clientId);

        Map<String, Object> response = new HashMap<>();
        response.put("message", "All notifications marked as read");
        response.put("clientId", clientId);
        response.put("count", count);

        return ResponseEntity.ok(response);
    }

    /**
     * Get notification by ID
     */
    @GetMapping("/{notificationId}")
    @PreAuthorize("hasRole('ADMIN') or @notificationSecurity.isNotificationOwner(authentication, #notificationId)")
    public ResponseEntity<NotificationDTO> getNotificationById(@PathVariable Long notificationId) {
        log.info("REST request to get notification: {}", notificationId);

        NotificationDTO notification = notificationService.getNotificationById(notificationId);

        return ResponseEntity.ok(notification);
    }

    /**
     * Delete notification
     */
    @DeleteMapping("/{notificationId}")
    @PreAuthorize("hasRole('ADMIN') or @notificationSecurity.isNotificationOwner(authentication, #notificationId)")
    public ResponseEntity<Map<String, String>> deleteNotification(@PathVariable Long notificationId) {
        log.info("REST request to delete notification: {}", notificationId);

        notificationService.deleteNotification(notificationId);

        Map<String, String> response = new HashMap<>();
        response.put("message", "Notification deleted successfully");
        response.put("notificationId", String.valueOf(notificationId));

        return ResponseEntity.ok(response);
    }

    /**
     * Get notifications by type
     */
    @GetMapping("/client/{clientId}/type/{type}")
    @PreAuthorize("hasRole('ADMIN') or @notificationSecurity.isOwner(authentication, #clientId)")
    public ResponseEntity<List<NotificationDTO>> getNotificationsByType(
            @PathVariable Long clientId,
            @PathVariable String type) {

        log.info("REST request to get {} notifications for client: {}", type, clientId);

        List<NotificationDTO> notifications = notificationService.getNotificationsByType(clientId, type);

        return ResponseEntity.ok(notifications);
    }

    /**
     * Health check
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        Map<String, String> health = new HashMap<>();
        health.put("status", "UP");
        health.put("service", "notification-api-service");
        return ResponseEntity.ok(health);
    }
}
