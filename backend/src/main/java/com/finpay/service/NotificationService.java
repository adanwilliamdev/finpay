package com.finpay.service;

import com.finpay.entity.Notification;
import com.finpay.entity.Wallet;
import com.finpay.repository.NotificationRepository;
import com.finpay.security.SecurityUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

/** In-app notifications, written in the same transaction as the event they describe. */
@Service
@RequiredArgsConstructor
public class NotificationService {

    public record Inbox(long unread, List<Notification> items) {
    }

    private final NotificationRepository notifications;
    private final Clock clock;

    public void notify(Wallet recipient, Notification.Type type, BigDecimal amount, Wallet actor) {
        notifications.save(Notification.builder()
                .userId(recipient.getUser().getId())
                .type(type)
                .amount(amount)
                .actorName(actor.getUser().getFullName())
                .build());
    }

    @Transactional(readOnly = true)
    public Inbox inbox() {
        String userId = SecurityUtil.getCurrentUserId();
        return new Inbox(notifications.countByUserIdAndReadAtIsNull(userId),
                notifications.findTop20ByUserIdOrderByCreatedAtDesc(userId));
    }

    @Transactional
    public void markAllRead() {
        notifications.markAllRead(SecurityUtil.getCurrentUserId(), Instant.now(clock));
    }
}
