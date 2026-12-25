package com.dotran.oms.customer.support;

import com.jayway.jsonpath.JsonPath;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;

/** A signed-in customer calling the real server with a real token. */
public final class ProfileClient {

    private static final HttpClient HTTP = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(5)).build();

    public final UUID id;
    public final String token;
    private final String url;

    ProfileClient(UUID id, String token, int port) {
        this.id = id;
        this.token = token;
        this.url = "http://localhost:" + port + "/v1/customer/me";
    }

    public Answer get() {
        return send(request("").GET());
    }

    public Answer save(String name, String phone, String revision) {
        return put("application/json", "{\"name\":\"" + name + "\",\"phone\":\"" + phone + "\""
                + (revision == null ? "" : ",\"revision\":\"" + revision + "\"") + "}");
    }

    public Answer put(String contentType, String body) {
        return send(request("").header("X-Expected-User", id.toString()).header("Content-Type", contentType)
                .PUT(HttpRequest.BodyPublishers.ofString(body)));
    }

    public Answer delete() {
        return send(request("").header("X-Expected-User", id.toString()).DELETE());
    }

    public HttpRequest.Builder request(String query) {
        return HttpRequest.newBuilder(URI.create(url + query)).timeout(Duration.ofSeconds(20))
                .header("Authorization", "Bearer " + token);
    }

    public Answer send(HttpRequest.Builder request) {
        try {
            HttpResponse<String> response = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
            return new Answer(response.statusCode(), response.body(), response.headers().firstValue("Retry-After").orElse(null));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public record Answer(int status, String body, String retryAfter) {

        public String text(String field) {
            return JsonPath.read(body, "$." + field);
        }
    }
}
