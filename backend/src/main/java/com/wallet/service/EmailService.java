package com.wallet.service;

import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Sends transactional email notifications.
 * Fail-open: if SMTP is not configured or unreachable, errors are logged and the
 * caller (which always runs this via @Async) is never blocked.
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final JavaMailSender mailSender;
    private final String fromAddress;
    private final boolean enabled;

    public EmailService(JavaMailSender mailSender,
                        @Value("${spring.mail.host:}") String host,
                        @Value("${spring.mail.username:}") String username) {
        this.mailSender = mailSender;
        this.fromAddress = username != null && !username.isBlank() ? username : "no-reply@wallet.local";
        this.enabled = host != null && !host.isBlank() && username != null && !username.isBlank();
        if (!enabled) {
            log.warn("SMTP not configured — EmailService running in no-op mode");
        }
    }

    @Async
    public void sendTransferSentEmail(String toEmail, String recipientName, BigDecimal amount, String transactionId) {
        if (!enabled) return;
        String subject = "Payment sent: $" + amount.toPlainString();
        String body = buildSentTemplate(recipientName, amount, transactionId);
        send(toEmail, subject, body);
    }

    @Async
    public void sendTransferReceivedEmail(String toEmail, String senderName, BigDecimal amount, String transactionId) {
        if (!enabled) return;
        String subject = "Payment received: $" + amount.toPlainString();
        String body = buildReceivedTemplate(senderName, amount, transactionId);
        send(toEmail, subject, body);
    }

    private void send(String to, String subject, String htmlBody) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
            helper.setFrom(fromAddress);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(htmlBody, true);
            mailSender.send(message);
            log.info("Sent email to {} subject \"{}\"", to, subject);
        } catch (Exception e) {
            log.warn("Failed to send email to {}: {}", to, e.getMessage());
        }
    }

    private String buildSentTemplate(String recipientName, BigDecimal amount, String txId) {
        return "<!doctype html><html><body style=\"margin:0;font-family:Helvetica,Arial,sans-serif;background:#f5f7fa;\">"
                + "<div style=\"max-width:560px;margin:32px auto;background:#fff;border-radius:12px;overflow:hidden;\">"
                + "<div style=\"background:#111;color:#fff;padding:20px 28px;font-size:18px;font-weight:600;\">Fintech Wallet</div>"
                + "<div style=\"padding:28px;color:#111;\">"
                + "<h2 style=\"margin:0 0 8px;font-size:22px;\">You sent $" + amount.toPlainString() + "</h2>"
                + "<p style=\"color:#555;margin:0 0 24px;\">to <strong>" + escape(recipientName) + "</strong></p>"
                + "<div style=\"border-top:1px solid #eee;padding-top:16px;color:#555;font-size:14px;\">"
                + "<div>Transaction ID: <code>" + escape(txId) + "</code></div>"
                + "<div>Time: " + Instant.now() + "</div>"
                + "</div></div>"
                + "<div style=\"padding:16px 28px;background:#fafafa;color:#888;font-size:12px;\">"
                + "Automated receipt from Fintech Wallet</div>"
                + "</div></body></html>";
    }

    private String buildReceivedTemplate(String senderName, BigDecimal amount, String txId) {
        return "<!doctype html><html><body style=\"margin:0;font-family:Helvetica,Arial,sans-serif;background:#f5f7fa;\">"
                + "<div style=\"max-width:560px;margin:32px auto;background:#fff;border-radius:12px;overflow:hidden;\">"
                + "<div style=\"background:#0a7c3a;color:#fff;padding:20px 28px;font-size:18px;font-weight:600;\">Fintech Wallet</div>"
                + "<div style=\"padding:28px;color:#111;\">"
                + "<h2 style=\"margin:0 0 8px;font-size:22px;\">You received $" + amount.toPlainString() + "</h2>"
                + "<p style=\"color:#555;margin:0 0 24px;\">from <strong>" + escape(senderName) + "</strong></p>"
                + "<div style=\"border-top:1px solid #eee;padding-top:16px;color:#555;font-size:14px;\">"
                + "<div>Transaction ID: <code>" + escape(txId) + "</code></div>"
                + "<div>Time: " + Instant.now() + "</div>"
                + "</div></div>"
                + "<div style=\"padding:16px 28px;background:#fafafa;color:#888;font-size:12px;\">"
                + "Automated receipt from Fintech Wallet</div>"
                + "</div></body></html>";
    }

    private String escape(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
