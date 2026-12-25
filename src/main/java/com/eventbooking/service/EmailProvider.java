package com.eventbooking.service;

import com.eventbooking.model.Notification;

public interface EmailProvider {
    ProviderResult sendEmail(Notification notification);
}
