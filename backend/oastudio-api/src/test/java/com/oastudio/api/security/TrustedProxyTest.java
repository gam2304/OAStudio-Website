package com.oastudio.api.security;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.catalina.Context;
import org.apache.catalina.startup.Tomcat;
import org.apache.catalina.valves.RemoteIpValve;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/** Runs the trusted-proxies value from application.properties through a real Tomcat valve. */
class TrustedProxyTest {

    @TempDir
    Path baseDir;
    private final Tomcat tomcat = new Tomcat();

    @BeforeEach
    void start() throws Exception {
        RemoteIpValve valve = new RemoteIpValve();
        valve.setTrustedProxies(PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"))
                .getProperty("server.tomcat.remoteip.trusted-proxies"));
        tomcat.setBaseDir(baseDir.toString());
        tomcat.setPort(0);
        tomcat.getConnector().setProperty("address", "127.0.0.1");
        tomcat.getEngine().getPipeline().addValve(valve);
        Context context = tomcat.addContext("", null);
        Tomcat.addServlet(context, "ip", new HttpServlet() {
            @Override
            protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
                response.getWriter().print(request.getRemoteAddr());
            }
        });
        context.addServletMappingDecoded("/", "ip");
        tomcat.start();
    }

    @AfterEach
    void stop() throws Exception {
        tomcat.stop();
        tomcat.destroy();
    }

    private String clientIp(String forwardedFor) throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(HttpRequest.newBuilder(
                            URI.create("http://127.0.0.1:" + tomcat.getConnector().getLocalPort() + "/"))
                    .header("X-Forwarded-For", forwardedFor).build(), HttpResponse.BodyHandlers.ofString()).body();
        }
    }

    @Test
    void visitorIsFoundBehindCloudflareAndPrivateHops() throws Exception {
        assertThat(clientIp("203.0.113.7, 172.68.1.2, 10.0.0.5")).isEqualTo("203.0.113.7");
        assertThat(clientIp("2001:db8::7, 2606:4700::1, 10.0.0.5")).isEqualTo("2001:db8::7");
        assertThat(clientIp("203.0.113.7")).isEqualTo("203.0.113.7");
    }

    @Test
    void addressForgedByTheVisitorIsIgnored() throws Exception {
        assertThat(clientIp("1.2.3.4, 203.0.113.7, 172.68.1.2, 10.0.0.5")).isEqualTo("203.0.113.7");
    }
}
