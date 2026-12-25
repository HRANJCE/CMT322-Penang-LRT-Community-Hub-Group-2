package com.example.service;

import com.example.exception.CustomException;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import org.eclipse.angus.mail.smtp.SMTPAddressFailedException;
import org.eclipse.angus.mail.smtp.SMTPSendFailedException;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import javax.net.ssl.SSLHandshakeException;

import static org.junit.jupiter.api.Assertions.*;

class VerificationMailServiceTest {

    @Test
    void sendsEnglishTemplateToRegisteredRecipient() {
        FakeSender sender = new FakeSender();
        var mail = new VerificationMailService(sender, "sender@example.test", "test-key");
        mail.sendPasswordResetCode("recipient@example.test", "012345");

        assertEquals("sender@example.test", sender.message.getFrom());
        assertArrayEquals(new String[]{"recipient@example.test"}, sender.message.getTo());
        assertTrue(sender.message.getText().contains("Your verification code is: 012345"));
        assertTrue(sender.message.getText().contains("5 minutes"));
    }

    @Test
    void classifiesAuthenticationAndTimeoutFailures() {
        FakeSender sender = new FakeSender();
        var mail = new VerificationMailService(sender, "sender@example.test", "test-key");

        sender.failure = new MailAuthenticationException("test");
        assertEquals("503", assertThrows(CustomException.class,
                () -> mail.sendPasswordResetCode("recipient@example.test", "012345")).getCode());

        sender.failure = new MailSendException("test", new SocketTimeoutException());
        assertEquals("504", assertThrows(CustomException.class,
                () -> mail.sendPasswordResetCode("recipient@example.test", "012345")).getCode());
    }

    @Test
    void missingKeyFailsBeforeSending() {
        FakeSender sender = new FakeSender();
        var mail = new VerificationMailService(sender, "sender@example.test", "");
        assertEquals("503", assertThrows(CustomException.class,
                () -> mail.sendPasswordResetCode("recipient@example.test", "012345")).getCode());
        assertNull(sender.message);
    }

    @Test
    void classifiesProviderRejectionsAndTransportErrors() throws Exception {
        FakeSender sender = new FakeSender();
        var mail = new VerificationMailService(sender, "sender@example.test", "test-key");

        sender.failure = new MailAuthenticationException(new AuthenticationFailedException("535 Authentication failed"));
        assertFailure(mail, "503", "SMTP authentication rejected; check account and authorization code");

        sender.failure = new MailSendException("test", new MessagingException("450 temporarily rejected"));
        assertFailure(mail, "503", "SMTP server temporarily rejected the request; try again later");

        var rejected = new SMTPAddressFailedException(new InternetAddress("recipient@example.test"),
                "RCPT TO:<recipient@example.test>", 550, "mailbox unavailable");
        sender.failure = new MailSendException("test", rejected);
        assertFailure(mail, "502", "SMTP rejected the sender or recipient address");

        sender.failure = new MailSendException("test",
                new SMTPSendFailedException(".", 554, "message rejected", null, null, null, null));
        assertFailure(mail, "502", "SMTP message rejected by the mail server; check sending policy");

        sender.failure = new MailSendException("test", new UnknownHostException());
        assertFailure(mail, "502", "Email server DNS lookup failed");

        sender.failure = new MailSendException("test", new SSLHandshakeException("test"));
        assertFailure(mail, "502", "Email service TLS negotiation failed");

        // Failed submissions must release the concurrency permit.
        for (int i = 0; i < 6; i++) {
            assertFailure(mail, "502", "Email service TLS negotiation failed");
        }
        sender.failure = null;
        assertDoesNotThrow(() -> mail.sendPasswordResetCode("recipient@example.test", "012345"));
    }

    @Test
    void senderMustMatchAuthenticatedAccount() {
        FakeSender sender = new FakeSender();
        sender.setUsername("different@example.test");
        var mail = new VerificationMailService(sender, "sender@example.test", "test-key");

        assertFailure(mail, "503", "Email sender must match SMTP account");
        assertNull(sender.message);
    }

    private void assertFailure(VerificationMailService mail, String errorCode, String message) {
        CustomException error = assertThrows(CustomException.class,
                () -> mail.sendPasswordResetCode("recipient@example.test", "012345"));
        assertEquals(errorCode, error.getCode());
        assertEquals(message, error.getMsg());
    }

    private static final class FakeSender extends JavaMailSenderImpl {
        SimpleMailMessage message;
        MailException failure;

        @Override
        public void send(SimpleMailMessage message) {
            if (failure != null) {
                throw failure;
            }
            this.message = message;
        }
    }
}
