package com.fitness.notification.internal.service;

import com.fitness.configuration.properties.MailProperties;
import java.util.Properties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.MailSender;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/**
 * Builds the mail sender from {@code app.mail} rather than from {@code spring.mail}.
 *
 * <p>One source of truth. docs/28 §28.6 promises that moving from Mailpit to a real provider is a
 * change to variables and nothing else, and two sets of mail settings — one validated, one not —
 * is how a deployment ends up configuring the half nothing reads.
 */
@Configuration(proxyBeanMethods = false)
public class MailSenderConfiguration {

    @Bean
    @ConditionalOnMissingBean(MailSender.class)
    JavaMailSender javaMailSender(MailProperties mail) {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(mail.host());
        sender.setPort(mail.port());
        if (!mail.username().isBlank()) {
            sender.setUsername(mail.username());
        }
        if (!mail.password().isBlank()) {
            sender.setPassword(mail.password());
        }
        sender.setDefaultEncoding("UTF-8");

        Properties properties = sender.getJavaMailProperties();
        properties.put("mail.transport.protocol", "smtp");
        properties.put("mail.smtp.auth", Boolean.toString(mail.auth()));
        properties.put("mail.smtp.starttls.enable", Boolean.toString(mail.starttls()));
        // A local Mailpit answers immediately; a provider having a bad day must not hold a queue
        // worker for minutes. The queue retries, so a timeout costs one attempt rather than a send.
        properties.put("mail.smtp.connectiontimeout", "10000");
        properties.put("mail.smtp.timeout", "10000");
        properties.put("mail.smtp.writetimeout", "10000");
        return sender;
    }
}
