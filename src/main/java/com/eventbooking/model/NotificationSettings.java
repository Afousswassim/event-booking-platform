package com.eventbooking.model;

import jakarta.persistence.*;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Paramètres techniques non sensibles du module de notifications.
 * Les secrets (mots de passe SMTP, tokens Twilio) ne sont jamais persistés ici.
 */
@Entity
@Table(name = "notification_settings")
public class NotificationSettings implements Serializable {

    private static final long serialVersionUID = 1L;
    public static final String GLOBAL_KEY = "GLOBAL";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "setting_key", nullable = false, unique = true, length = 32)
    private String settingKey = GLOBAL_KEY;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private NotificationMode mode = NotificationMode.DEMO;

    @Column(name = "base_url", length = 255)
    private String baseUrl = "http://localhost:8081/event-booking-platform";

    @Column(name = "max_retry_attempts", nullable = false)
    private int maxRetryAttempts = 4;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    public NotificationSettings() {
    }

    public static NotificationSettings defaultGlobal() {
        NotificationSettings settings = new NotificationSettings();
        settings.setSettingKey(GLOBAL_KEY);
        settings.setMode(NotificationMode.DEMO);
        settings.setBaseUrl("http://localhost:8081/event-booking-platform");
        settings.setMaxRetryAttempts(4);
        settings.setUpdatedAt(LocalDateTime.now());
        return settings;
    }

    public Long getId() {
        return id;
    }

    public String getSettingKey() {
        return settingKey;
    }

    public void setSettingKey(String settingKey) {
        this.settingKey = settingKey;
    }

    public NotificationMode getMode() {
        return mode;
    }

    public void setMode(NotificationMode mode) {
        this.mode = mode != null ? mode : NotificationMode.DEMO;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public int getMaxRetryAttempts() {
        return maxRetryAttempts;
    }

    public void setMaxRetryAttempts(int maxRetryAttempts) {
        this.maxRetryAttempts = Math.max(1, Math.min(10, maxRetryAttempts));
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
