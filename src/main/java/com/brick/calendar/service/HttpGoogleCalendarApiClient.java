package com.brick.calendar.service;

import com.brick.calendar.config.GoogleCalendarProperties;
import com.brick.common.exception.BadRequestException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Component
@RequiredArgsConstructor
@Slf4j
public class HttpGoogleCalendarApiClient implements GoogleCalendarApiClient {

    private final GoogleCalendarProperties properties;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    @Override
    public GoogleTokenResponse exchangeAuthorizationCode(
            String code,
            String codeVerifier,
            String redirectUri,
            String clientId,
            String clientSecret) {
        Map<String, String> form = new LinkedHashMap<>();
        form.put("code", code);
        form.put("client_id", clientId);
        form.put("client_secret", clientSecret);
        form.put("redirect_uri", redirectUri);
        form.put("grant_type", "authorization_code");
        if (codeVerifier != null && !codeVerifier.isBlank()) {
            form.put("code_verifier", codeVerifier);
        }
        return postTokenForm(form);
    }

    @Override
    public GoogleTokenResponse refreshAccessToken(String refreshToken, String clientId, String clientSecret) {
        Map<String, String> form = new LinkedHashMap<>();
        form.put("refresh_token", refreshToken);
        form.put("client_id", clientId);
        form.put("client_secret", clientSecret);
        form.put("grant_type", "refresh_token");
        return postTokenForm(form);
    }

    @Override
    public void revokeToken(String token) {
        if (token == null || token.isBlank()) {
            return;
        }
        try {
            String body = "token=" + urlEncode(token);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(properties.getRevokeUrl()))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .timeout(Duration.ofSeconds(10))
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (Exception e) {
            log.warn("Best-effort Google token revocation failed: {}", e.getMessage());
        }
    }

    @Override
    public String fetchUserEmail(String accessToken) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(properties.getUserInfoUrl()))
                    .header("Authorization", "Bearer " + accessToken)
                    .timeout(Duration.ofSeconds(10))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                JsonNode node = objectMapper.readTree(response.body());
                if (node.hasNonNull("email")) {
                    return node.get("email").asText();
                }
            }
        } catch (Exception e) {
            log.debug("Could not fetch Google userinfo email: {}", e.getMessage());
        }
        return null;
    }

    @Override
    public List<GoogleCalendarListItem> listCalendars(String accessToken) {
        String url = properties.getApiBaseUrl() + "/users/me/calendarList";
        JsonNode root = sendAuthorizedJson("GET", url, accessToken, null);
        List<GoogleCalendarListItem> result = new ArrayList<>();
        JsonNode items = root.path("items");
        if (items.isArray()) {
            for (JsonNode item : items) {
                result.add(new GoogleCalendarListItem(
                        item.path("id").asText(""),
                        item.path("summary").asText("Google Calendar"),
                        item.path("timeZone").asText("UTC"),
                        item.path("backgroundColor").asText("#3B82F6"),
                        item.path("primary").asBoolean(false)
                ));
            }
        }
        return result;
    }

    @Override
    public GoogleEventsListResult listEvents(
            String accessToken,
            String calendarId,
            String syncToken,
            Instant timeMin,
            Instant timeMax) {
        return listEventsPaged(accessToken, calendarId, syncToken, timeMin, timeMax, null);
    }

    @Override
    public GoogleEventsListResult listEventsPaged(
            String accessToken,
            String calendarId,
            String syncToken,
            Instant timeMin,
            Instant timeMax,
            String pageToken) {
        StringBuilder url = new StringBuilder(properties.getApiBaseUrl())
                .append("/calendars/")
                .append(urlEncode(calendarId))
                .append("/events?singleEvents=true&maxResults=250");
        if (syncToken != null && !syncToken.isBlank()) {
            url.append("&syncToken=").append(urlEncode(syncToken));
        } else {
            if (timeMin != null) {
                url.append("&timeMin=").append(urlEncode(timeMin.toString()));
            }
            if (timeMax != null) {
                url.append("&timeMax=").append(urlEncode(timeMax.toString()));
            }
        }
        if (pageToken != null && !pageToken.isBlank()) {
            url.append("&pageToken=").append(urlEncode(pageToken));
        }

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url.toString()))
                .header("Authorization", "Bearer " + accessToken)
                .timeout(Duration.ofSeconds(20))
                .GET()
                .build();
        HttpResponse<String> response = execute(request);
        if (response.statusCode() == 410) {
            throw new SyncTokenExpiredException("Google Calendar sync token expired; full resync required");
        }
        JsonNode root = parseSuccessJson(response, "list Google events");
        List<GoogleEventResponse> parsed = new ArrayList<>();
        JsonNode items = root.path("items");
        if (items.isArray()) {
            for (JsonNode node : items) {
                parsed.add(toGoogleEventResponse(node));
            }
        }
        return new GoogleEventsListResult(
                parsed,
                root.path("nextSyncToken").asText(null),
                root.path("nextPageToken").asText(null)
        );
    }

    @Override
    public GoogleEventResponse createEvent(String accessToken, String calendarId, GoogleEventPayload payload) {
        String url = properties.getApiBaseUrl() + "/calendars/" + urlEncode(calendarId) + "/events";
        JsonNode created = sendAuthorizedJson("POST", url, accessToken, buildEventRequestBody(payload));
        return toGoogleEventResponse(created);
    }

    @Override
    public GoogleEventResponse updateEvent(String accessToken, String calendarId, String externalEventId, GoogleEventPayload payload) {
        String url = properties.getApiBaseUrl() + "/calendars/" + urlEncode(calendarId) + "/events/" + urlEncode(externalEventId);
        JsonNode updated = sendAuthorizedJson("PATCH", url, accessToken, buildEventRequestBody(payload));
        return toGoogleEventResponse(updated);
    }

    @Override
    public void deleteEvent(String accessToken, String calendarId, String externalEventId) {
        String url = properties.getApiBaseUrl() + "/calendars/" + urlEncode(calendarId) + "/events/" + urlEncode(externalEventId);
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Authorization", "Bearer " + accessToken)
                .timeout(Duration.ofSeconds(15))
                .DELETE()
                .build();
        HttpResponse<String> response = execute(request);
        if (response.statusCode() == 404 || response.statusCode() == 410) {
            return;
        }
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new BadRequestException("Failed to delete Google Calendar event (HTTP " + response.statusCode() + ")");
        }
    }

    @Override
    public GoogleWatchResponse watchEvents(String accessToken, String calendarId, String channelId, String webhookUrl, String channelToken) {
        String url = properties.getApiBaseUrl() + "/calendars/" + urlEncode(calendarId) + "/events/watch";
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", channelId);
        body.put("type", "web_hook");
        body.put("address", webhookUrl);
        if (channelToken != null && !channelToken.isBlank()) {
            body.put("token", channelToken);
        }
        JsonNode node = sendAuthorizedJson("POST", url, accessToken, body);
        Instant exp = node.hasNonNull("expiration")
                ? Instant.ofEpochMilli(node.get("expiration").asLong())
                : Instant.now().plusSeconds(6 * 24 * 3600L);
        return new GoogleWatchResponse(
                node.path("id").asText(channelId),
                node.path("resourceId").asText(null),
                exp
        );
    }

    private GoogleTokenResponse postTokenForm(Map<String, String> form) {
        String encoded = encodeForm(form);
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(properties.getTokenUrl()))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .timeout(Duration.ofSeconds(15))
                .POST(HttpRequest.BodyPublishers.ofString(encoded))
                .build();
        HttpResponse<String> response = execute(request);
        JsonNode root = parseSuccessJson(response, "exchange Google OAuth token");
        return new GoogleTokenResponse(
                root.path("access_token").asText(null),
                root.path("refresh_token").asText(null),
                root.hasNonNull("expires_in") ? root.get("expires_in").asLong() : 3600L,
                root.path("scope").asText(""),
                root.path("token_type").asText("Bearer")
        );
    }

    private JsonNode sendAuthorizedJson(String method, String url, String accessToken, Object body) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Authorization", "Bearer " + accessToken)
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(20));
            if (body != null) {
                String json = objectMapper.writeValueAsString(body);
                builder.method(method, HttpRequest.BodyPublishers.ofString(json));
            } else {
                builder.method(method, HttpRequest.BodyPublishers.noBody());
            }
            HttpResponse<String> response = execute(builder.build());
            return parseSuccessJson(response, method + " " + url);
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            throw new BadRequestException("Google Calendar API error: " + e.getMessage());
        }
    }

    private HttpResponse<String> execute(HttpRequest request) {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (Exception e) {
            throw new BadRequestException("Unable to reach Google Calendar service: " + e.getMessage());
        }
    }

    private JsonNode parseSuccessJson(HttpResponse<String> response, String action) {
        try {
            JsonNode root = response.body() != null && !response.body().isBlank()
                    ? objectMapper.readTree(response.body())
                    : objectMapper.createObjectNode();
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return root;
            }
            String errDesc = root.path("error_description").asText("");
            if (errDesc.isBlank()) {
                errDesc = root.path("error").path("message").asText(root.path("error").asText("HTTP " + response.statusCode()));
            }
            throw new BadRequestException("Failed to " + action + ": " + errDesc);
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            throw new BadRequestException("Invalid JSON response while attempting to " + action);
        }
    }

    private Map<String, Object> buildEventRequestBody(GoogleEventPayload payload) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("summary", payload.summary());
        if (payload.description() != null) {
            body.put("description", payload.description());
        }
        if (payload.location() != null && !payload.location().isBlank()) {
            body.put("location", payload.location());
        }

        Map<String, Object> start = new LinkedHashMap<>();
        Map<String, Object> end = new LinkedHashMap<>();
        if (payload.allDay()) {
            start.put("date", payload.startDate());
            end.put("date", payload.endDate());
        } else {
            start.put("dateTime", payload.startDateTime());
            start.put("timeZone", payload.timeZone() != null ? payload.timeZone() : "UTC");
            end.put("dateTime", payload.endDateTime());
            end.put("timeZone", payload.timeZone() != null ? payload.timeZone() : "UTC");
        }
        body.put("start", start);
        body.put("end", end);

        if (payload.sourceUrl() != null && !payload.sourceUrl().isBlank()) {
            Map<String, String> source = new LinkedHashMap<>();
            source.put("title", payload.sourceTitle() != null ? payload.sourceTitle() : "Open in BRICK");
            source.put("url", payload.sourceUrl());
            body.put("source", source);
        }
        if (payload.extendedPrivateProperties() != null && !payload.extendedPrivateProperties().isEmpty()) {
            body.put("extendedProperties", Map.of("private", payload.extendedPrivateProperties()));
        }
        if (payload.attendees() != null && !payload.attendees().isEmpty()) {
            List<Map<String, Object>> gAttendees = new ArrayList<>();
            for (GoogleAttendee att : payload.attendees()) {
                if (att == null || att.email() == null || att.email().isBlank()) continue;
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("email", att.email());
                if (att.displayName() != null && !att.displayName().isBlank()) {
                    item.put("displayName", att.displayName());
                }
                item.put("optional", att.optional());
                if (att.responseStatus() != null && !att.responseStatus().isBlank()) {
                    item.put("responseStatus", att.responseStatus());
                }
                gAttendees.add(item);
            }
            if (!gAttendees.isEmpty()) {
                body.put("attendees", gAttendees);
            }
        }
        return body;
    }

    private GoogleEventResponse toGoogleEventResponse(JsonNode node) {
        JsonNode startNode = node.path("start");
        JsonNode endNode = node.path("end");
        boolean allDay = startNode.hasNonNull("date");
        Map<String, String> privProps = new LinkedHashMap<>();
        JsonNode privNode = node.path("extendedProperties").path("private");
        if (privNode.isObject()) {
            privNode.properties().forEach(entry -> privProps.put(entry.getKey(), entry.getValue().asText("")));
        }
        return new GoogleEventResponse(
                node.path("id").asText(null),
                node.path("etag").asText(null),
                node.path("status").asText("confirmed"),
                node.path("htmlLink").asText(null),
                node.path("summary").asText(""),
                node.path("description").asText(null),
                node.path("location").asText(null),
                allDay,
                startNode.path("date").asText(null),
                endNode.path("date").asText(null),
                startNode.path("dateTime").asText(null),
                endNode.path("dateTime").asText(null),
                node.path("updated").asText(null),
                privProps
        );
    }

    private String encodeForm(Map<String, String> form) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : form.entrySet()) {
            if (sb.length() > 0) sb.append('&');
            sb.append(urlEncode(entry.getKey())).append('=').append(urlEncode(entry.getValue() != null ? entry.getValue() : ""));
        }
        return sb.toString();
    }

    private String urlEncode(String val) {
        return URLEncoder.encode(val, StandardCharsets.UTF_8);
    }
}
