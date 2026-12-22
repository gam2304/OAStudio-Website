package com.oastudio.api.service;

import com.oastudio.api.dto.response.ContactMessageResponse;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class ContactNotifierTest {

    private record Received(HttpExchange exchange, JsonNode body) {}

    private final JsonMapper mapper = JsonMapper.builder().build();
    private final BlockingQueue<Received> received = new LinkedBlockingQueue<>();
    private HttpServer server;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            received.add(new Received(exchange, mapper.readTree(exchange.getRequestBody().readAllBytes())));
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private ContactNotifier notifier(String apiKey) {
        URI url = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/emails");
        return new ContactNotifier(mapper, url, apiKey, "OAStudio <site@example.com>", "studio@example.com");
    }

    private static ContactMessageResponse message(String subject) {
        return new ContactMessageResponse(7L, "Sami", "sami@example.com", null, "Villa", subject,
                "Hello <b>there</b>", "NEW", null);
    }

    @Test
    void sendsTheMessageWithReplyToTheVisitor() throws Exception {
        notifier(" key\n").notifyStudio(message("Line one\r\nBcc: x@example.com"));

        Received sent = received.poll(10, TimeUnit.SECONDS);
        assertThat(sent).isNotNull();
        assertThat(sent.exchange().getRequestHeaders().getFirst("Authorization")).isEqualTo("Bearer key");
        assertThat(sent.exchange().getRequestHeaders().getFirst("User-Agent")).isEqualTo("oastudio-api");
        assertThat(sent.body().get("to").get(0).asString()).isEqualTo("studio@example.com");
        assertThat(sent.body().get("reply_to").asString()).isEqualTo("sami@example.com");
        assertThat(sent.body().get("subject").asString()).isEqualTo("New inquiry: Line one Bcc: x@example.com");
        assertThat(sent.body().get("text").asString())
                .contains("Project type: Villa", "Hello <b>there</b>").doesNotContain("Phone");
    }

    @Test
    void missingSubjectFallsBackToTheName() throws Exception {
        notifier("key").notifyStudio(message(null));
        assertThat(received.poll(10, TimeUnit.SECONDS).body().get("subject").asString()).isEqualTo("New inquiry: Sami");
    }

    @Test
    void sendsNothingWithoutAnApiKey() throws Exception {
        notifier("").notifyStudio(message("Hi"));
        assertThat(received.poll(500, TimeUnit.MILLISECONDS)).isNull();
    }

    @Test
    void unreachableResendDoesNotThrow() {
        ContactNotifier notifier = notifier("key");
        server.stop(0);
        notifier.notifyStudio(message("Hi"));
    }
}
