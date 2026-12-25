package com.finpay.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;

/** Sends account e-mails over SMTP when enabled. */
@Component
@Slf4j
public class Mailer {

    private final ObjectProvider<JavaMailSender> sender;
    private final boolean enabled;
    private final boolean logContent;
    private final String from;

    public Mailer(ObjectProvider<JavaMailSender> sender,
                  @Value("${finpay.mail.enabled:false}") boolean enabled,
                  @Value("${finpay.mail.log-content:false}") boolean logContent,
                  @Value("${finpay.mail.from:no-reply@finpay.local}") String from) {
        this.sender = sender;
        this.enabled = enabled;
        this.logContent = logContent;
        this.from = from;
    }

    /** Asynchronous, so response time does not reveal whether an address has an account. */
    public void send(String to, String subject, String text) {
        if (logContent) {
            // Development only: the content holds a live single-use link.
            log.info("E-mail to {} - {}: {}", to, subject, text);
        }
        if (!enabled) {
            return;
        }
        CompletableFuture.runAsync(() -> {
            try {
                SimpleMailMessage message = new SimpleMailMessage();
                message.setFrom(from);
                message.setTo(to);
                message.setSubject(subject);
                message.setText(text);
                sender.getObject().send(message);
            } catch (RuntimeException e) {
                log.error("Could not send e-mail '{}'", subject, e);
            }
        });
    }
}
