package com.oastudio.api.service;

import com.oastudio.api.dto.response.ContactMessageResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Emails the studio through Resend when a contact message arrives. Replying to the email answers the visitor.
 * Sending runs in the background and failures are only logged: the message is already saved in the admin inbox.
 */
@Slf4j
@Component
public class ContactNotifier {

    private final JsonMapper jsonMapper;
    private final URI url;
    private final String apiKey;
    private final String from;
    private final String to;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public ContactNotifier(JsonMapper jsonMapper,
                           @Value("${app.mail.resend-url}") URI url,
                           @Value("${app.mail.resend-api-key}") String apiKey,
                           @Value("${app.mail.from}") String from,
                           @Value("${app.mail.contact-to}") String to) {
        this.jsonMapper = jsonMapper;
        this.url = url;
        this.apiKey = apiKey.strip();
        this.from = from.strip();
        this.to = to.strip();
        if (this.apiKey.isEmpty() || this.to.isEmpty()) {
            log.warn("Contact emails are off: set RESEND_API_KEY and CONTACT_EMAIL_TO to turn them on");
        }
    }

    public void notifyStudio(ContactMessageResponse message) {
        if (apiKey.isEmpty() || to.isEmpty()) {
            return;
        }
        String topic = message.subject() == null || message.subject().isBlank() ? message.senderName() : message.subject();
        String body = jsonMapper.writeValueAsString(Map.of(
                "from", from,
                "to", List.of(to),
                "reply_to", message.senderEmail(),
                // A subject must stay on one line
                "subject", ("New inquiry: " + topic).replaceAll("\\s+", " "),
                "text", text(message)));

        HttpRequest request = HttpRequest.newBuilder(url)
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                // Resend rejects requests without a User-Agent
                .header("User-Agent", "oastudio-api")
                .header("Idempotency-Key", "contact-message-" + message.id())
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        client.sendAsync(request, HttpResponse.BodyHandlers.ofString()).whenComplete((response, error) -> {
            if (error != null) {
                log.error("Email for contact message {} was not sent", message.id(), error);
            } else if (response.statusCode() >= 300) {
                log.error("Resend refused the email for contact message {}: {} {}",
                        message.id(), response.statusCode(), response.body());
            }
        });
    }

    // Plain text, so nothing a visitor types can run or render as HTML
    private static String text(ContactMessageResponse m) {
        return "Name: " + m.senderName()
                + "\nEmail: " + m.senderEmail()
                + (m.senderPhone() == null ? "" : "\nPhone: " + m.senderPhone())
                + (m.projectType() == null ? "" : "\nProject type: " + m.projectType())
                + "\n\n" + m.message();
    }
}
