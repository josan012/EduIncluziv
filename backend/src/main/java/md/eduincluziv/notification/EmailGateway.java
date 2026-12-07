package md.eduincluziv.notification;

public interface EmailGateway {
    void send(String recipient, String subject, String body);

    void sendHtml(String recipient, String subject, String textBody, String htmlBody);
}
