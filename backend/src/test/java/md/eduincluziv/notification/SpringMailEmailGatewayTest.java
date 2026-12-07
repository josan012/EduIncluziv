package md.eduincluziv.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import org.junit.jupiter.api.Test;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.mockito.ArgumentCaptor;
import static org.mockito.Mockito.mock;

class SpringMailEmailGatewayTest {

    @Test
    void adaptsApplicationEmailRequestsToSpringMailMessages() {
        JavaMailSender sender = mock(JavaMailSender.class);
        SpringMailEmailGateway gateway = new SpringMailEmailGateway(sender, "no-reply@example.org");

        gateway.send("user@example.org", "Verify account", "Use the secure link.");

        ArgumentCaptor<SimpleMailMessage> message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(message.capture());
        assertEquals("no-reply@example.org", message.getValue().getFrom());
        assertEquals("user@example.org", message.getValue().getTo()[0]);
        assertEquals("Verify account", message.getValue().getSubject());
        assertEquals("Use the secure link.", message.getValue().getText());
        verifyNoMoreInteractions(sender);
    }

    @Test
    void sendsHtmlEmailWithPlainTextFallback() throws Exception {
        JavaMailSender sender = mock(JavaMailSender.class);
        MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        org.mockito.Mockito.when(sender.createMimeMessage()).thenReturn(mimeMessage);
        SpringMailEmailGateway gateway = new SpringMailEmailGateway(sender, "no-reply@example.org");

        gateway.sendHtml(
                "user@example.org",
                "Reset password",
                "Open this page:\nhttps://example.org/reset/?token=secret-token",
                "<a href=\"https://example.org/reset/?token=secret-token\">"
                        + "https://example.org/reset/</a>secret-token");

        verify(sender).send(mimeMessage);
        assertEquals("no-reply@example.org", mimeMessage.getFrom()[0].toString());
        assertEquals("user@example.org", mimeMessage.getAllRecipients()[0].toString());
        assertEquals("Reset password", mimeMessage.getSubject());
        var serializedMessage = new ByteArrayOutputStream();
        mimeMessage.writeTo(serializedMessage);
        String messageContent = serializedMessage.toString(StandardCharsets.UTF_8);
        assertTrue(messageContent.contains("text/plain"));
        assertTrue(messageContent.contains("text/html"));
        assertTrue(messageContent.contains("https://example.org/reset/?token=secret-token"));
        assertTrue(messageContent.contains("https://example.org/reset/</a>secret-token"));
    }
}
