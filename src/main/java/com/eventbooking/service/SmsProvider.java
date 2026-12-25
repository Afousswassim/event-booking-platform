package com.eventbooking.service;

import com.eventbooking.model.Notification;

public interface SmsProvider {
    ProviderResult sendSms(Notification notification);
}
