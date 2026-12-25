package com.example.service;

import com.example.exception.CustomException;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import org.eclipse.angus.mail.smtp.SMTPAddressFailedException;
import org.eclipse.angus.mail.smtp.SMTPSendFailedException;
import org.eclipse.angus.mail.smtp.SMTPSenderFailedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Service;

import javax.net.ssl.SSLException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.regex.Pattern;

@Service
public class VerificationMailService {

    private static final Logger log = LoggerFactory.getLogger(VerificationMailService.class);
    private static final Pattern SMTP_REPLY = Pattern.compile("(?m)^\\s*([45][0-9]{2})(?:[ -]|$)");

    private final JavaMailSender mailSender;
    private final String from;
    private final String smtpPassword;

    // Reject bursts rather than blocking all HTTP workers on the SMTP relay.
    private final Semaphore slots = new Semaphore(4);

    public VerificationMailService(JavaMailSender mailSender,
            @Value("${lrt.mail.from:}") String from,
            @Value("${spring.mail.password:}") String smtpPassword) {
        this.mailSender = mailSender;
        this.from = from;
        this.smtpPassword = smtpPassword;
    }

    public void requireConfigured() {
        if (from.isBlank() || smtpPassword.isBlank()) {
            throw new CustomException("503", "Email verification is not configured");
        }
        try {
            InternetAddress address = new InternetAddress(from, true);
            address.validate();
        } catch (Exception e) {
            throw new CustomException("503", "Email sender configuration is invalid");
        }

        // A direct SMTP provider should use its authenticated address as the sender.
        if (mailSender instanceof JavaMailSenderImpl sender && sender.getUsername() != null &&
                !from.equalsIgnoreCase(sender.getUsername())) {
            throw new CustomException("503", "Email sender must match SMTP account");
        }
    }

    public void sendPasswordResetCode(String recipient, String code) {
        requireConfigured();

        if (!slots.tryAcquire()) {
            throw new CustomException("503", "Email service is busy; try again later");
        }

        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(recipient);
            message.setSubject("LRT Community Hub - Password reset verification code");
            message.setText("Your verification code is: " + code + "\n\n"
                    + "This code expires in 5 minutes. Do not share it with anyone.\n"
                    + "If you did not request a password reset, please ignore this email.\n\n"
                    + "LRT Community Hub");
            log.info("SMTP password reset email submission started");
            mailSender.send(message);
            log.info("SMTP password reset email submission accepted");
        } catch (MailException e) {
            throw classifyFailure(e);
        } finally {
            slots.release();
        }
    }

    private CustomException classifyFailure(MailException error) {
        List<Throwable> causes = exceptionChain(error);
        int reply = smtpReply(causes);
        boolean authentication = error instanceof MailAuthenticationException;
        String stage = authentication ? "AUTH" : "SEND";

        for (Throwable cause : causes) {
            if (cause instanceof SMTPSenderFailedException) {
                stage = "MAIL FROM";
                break;
            }
            if (cause instanceof SMTPAddressFailedException addressError) {
                stage = addressError.getCommand() != null && addressError.getCommand().startsWith("RCPT")
                        ? "RCPT TO" : "ADDRESS";
                break;
            }
            if (cause instanceof SMTPSendFailedException sendError) {
                // A command can contain an address: keep only the safe protocol stage.
                String command = sendError.getCommand();
                if (command != null && command.startsWith("MAIL")) {
                    stage = "MAIL FROM";
                } else if (command != null && command.startsWith("RCPT")) {
                    stage = "RCPT TO";
                } else if ("DATA".equals(command) || ".".equals(command)) {
                    stage = "DATA";
                }
            }
        }

        // No raw server replies, email addresses, verification codes or passwords in logs.
        log.warn("SMTP failure: stage={}, reply={}, type={}", stage, reply, error.getClass().getSimpleName());

        if (hasCause(causes, SocketTimeoutException.class)) {
            return new CustomException("504", "Email service connection timed out");
        }
        if (hasCause(causes, SSLException.class)) {
            return new CustomException("502", "Email service TLS negotiation failed");
        }
        if (hasCause(causes, UnknownHostException.class)) {
            return new CustomException("502", "Email server DNS lookup failed");
        }
        if (hasCause(causes, ConnectException.class)) {
            return new CustomException("502", "Email server connection failed");
        }

        return switch (reply) {
            case 530, 534, 535 -> new CustomException("503", "SMTP authentication rejected; check account and authorization code");
            case 454 -> new CustomException("503", "SMTP 454: temporary authentication failure");
            case 421, 450, 451, 452 -> new CustomException("503", "SMTP server temporarily rejected the request; try again later");
            case 550, 551, 553 -> new CustomException("502", "SMTP rejected the sender or recipient address");
            case 552 -> new CustomException("502", "SMTP message or mailbox quota exceeded");
            case 554 -> new CustomException("502", "SMTP message rejected by the mail server; check sending policy");
            default -> {
                if (authentication) {
                    yield new CustomException("503", "Email service authentication failed");
                }
                if (reply >= 400 && reply < 500) {
                    yield new CustomException("503", "SMTP server temporarily rejected the request; try again later");
                }
                if ((reply >= 500 && reply < 600) || error instanceof MailSendException) {
                    yield new CustomException("502", "Email service rejected or could not send the message");
                }
                yield new CustomException("502", "Email delivery failed");
            }
        };
    }

    // Prefer typed Jakarta Mail SMTP response codes before parsing a nested exception message.
    private int smtpReply(List<Throwable> causes) {
        for (Throwable cause : causes) {
            int reply = 0;
            if (cause instanceof SMTPSenderFailedException e) {
                reply = e.getReturnCode();
            } else if (cause instanceof SMTPAddressFailedException e) {
                reply = e.getReturnCode();
            } else if (cause instanceof SMTPSendFailedException e) {
                reply = e.getReturnCode();
            }
            if (reply >= 400 && reply < 600) {
                return reply;
            }
        }

        for (Throwable cause : causes) {
            if (cause instanceof MessagingException && cause.getMessage() != null) {
                var matcher = SMTP_REPLY.matcher(cause.getMessage());
                if (matcher.find()) {
                    return Integer.parseInt(matcher.group(1));
                }
            }
        }

        return 0;
    }

    private boolean hasCause(List<Throwable> causes, Class<? extends Throwable> type) {
        return causes.stream().anyMatch(type::isInstance);
    }

    private List<Throwable> exceptionChain(Throwable error) {
        var pending = new ArrayDeque<Throwable>();
        var causes = new ArrayList<Throwable>();
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        pending.add(error);

        while (!pending.isEmpty() && seen.size() < 40) {
            Throwable current = pending.removeFirst();
            if (!seen.add(current)) {
                continue;
            }

            causes.add(current);
            if (current.getCause() != null) {
                pending.add(current.getCause());
            }
            if (current instanceof MessagingException message && message.getNextException() != null) {
                pending.add(message.getNextException());
            }
            if (current instanceof MailSendException sendError) {
                for (Exception nested : sendError.getMessageExceptions()) {
                    if (nested != null) {
                        pending.add(nested);
                    }
                }
            }
        }

        return causes;
    }
}
