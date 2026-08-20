package com.fitness.notification.internal.service;

import com.fitness.configuration.properties.MailProperties;
import com.fitness.notification.internal.domain.Channel;
import com.fitness.notification.internal.template.RenderedMessage;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/**
 * The only sender there is (docs/12 §12.3).
 *
 * <p>Both bodies go in one message: a mail client that prefers HTML shows the HTML, one that does
 * not shows the text. No attachment is ever added — docs/12 §12.5 allows text and links, and an
 * attachment is the part of email that gets a domain blocked.
 *
 * <p>Nothing above this class knows that {@code JavaMailSender} exists.
 */
@Component
@RequiredArgsConstructor
public class EmailNotificationSender implements NotificationSender {

    private final JavaMailSender mailSender;
    private final MailProperties mail;

    @Override
    public Channel channel() {
        return Channel.EMAIL;
    }

    @Override
    public void send(Recipient recipient, RenderedMessage message) {
        MimeMessage mimeMessage = mailSender.createMimeMessage();
        try {
            MimeMessageHelper helper =
                    new MimeMessageHelper(mimeMessage, true, StandardCharsets.UTF_8.name());
            helper.setFrom(sender());
            helper.setTo(recipient.email());
            helper.setSubject(message.subject());
            helper.setText(message.text(), message.html());
            mailSender.send(mimeMessage);
        } catch (MessagingException | UnsupportedEncodingException | MailException failure) {
            throw new NotificationDeliveryException(
                    "Email to " + recipient.userId() + " could not be sent: " + failure.getMessage(),
                    failure);
        }
    }

    private InternetAddress sender() throws UnsupportedEncodingException {
        return new InternetAddress(mail.from(), mail.fromName(), StandardCharsets.UTF_8.name());
    }
}
