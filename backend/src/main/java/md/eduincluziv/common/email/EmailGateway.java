package md.eduincluziv.common.email;

/** Infrastructure port for sending an email message. */
public interface EmailGateway {
    void send(String recipient, String subject, String body);

    void sendHtml(String recipient, String subject, String textBody, String htmlBody);
}
