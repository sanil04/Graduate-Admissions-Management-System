package com.sysc4806.gradadmissions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.sysc4806.gradadmissions.config.DataSeeder;
import com.sysc4806.gradadmissions.service.AdminApplicationService;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties =
        "spring.datasource.url=jdbc:h2:mem:error-page-http;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE")
class ErrorPageHttpTest {
    @LocalServerPort private int port;
    @MockitoBean private AdminApplicationService applications;
    private HttpClient client;

    @BeforeEach
    void logInAsAdmin() throws Exception {
        client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(10)).build();
        var loginPage = get("/login");
        assertThat(loginPage.statusCode()).isEqualTo(200);
        var token = Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"").matcher(loginPage.body());
        assertThat(token.find()).isTrue();
        String form = "email=" + encode(DataSeeder.ADMIN_EMAIL) + "&password="
                + encode(DataSeeder.ADMIN_PASSWORD) + "&_csrf=" + encode(token.group(1));
        var login = client.send(HttpRequest.newBuilder(uri("/login"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(login.statusCode()).isEqualTo(302);
        assertThat(login.headers().firstValue("Location").orElseThrow()).endsWith("/admin");
        when(applications.submittedApplications(null, null, null, null, null))
                .thenThrow(new IllegalStateException("Internal database details"));
    }

    @ParameterizedTest
    @CsvSource({
            "403, /apply, Access denied",
            "404, /admin/missing-page, Page not found",
            "500, /admin/applications, Something went wrong"
    })
    void realErrorDispatchUsesTheSiteLayout(int status, String path, String heading) throws Exception {
        var response = get(path);
        assertThat(response.statusCode()).isEqualTo(status);
        assertThat(response.body()).contains("<h1>" + heading + "</h1>", "class=\"site-header\"",
                "class=\"site-footer\"", "href=\"/css/style.css\"", "href=\"/\"", "href=\"/admin\"")
                .doesNotContain("Whitelabel Error Page", "Internal database details", "java.lang.");
        assertThat(get("/").statusCode()).isEqualTo(200);
        assertThat(get("/admin").statusCode()).isEqualTo(200);
    }

    private HttpResponse<String> get(String path) throws Exception {
        return client.send(HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(10))
                .header("Accept", "text/html").GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) { return URI.create("http://127.0.0.1:" + port + path); }
    private static String encode(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8); }
}
