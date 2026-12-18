package com.brick.calendar.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Abstraction over Google OAuth 2.0 and Google Calendar REST v3 HTTP calls.
 */
public interface GoogleCalendarApiClient {

    GoogleTokenResponse exchangeAuthorizationCode(String code, String codeVerifier, String redirectUri, String clientId, String clientSecret);

    GoogleTokenResponse refreshAccessToken(String refreshToken, String clientId, String clientSecret);

    void revokeToken(String token);

    String fetchUserEmail(String accessToken);

    List<GoogleCalendarListItem> listCalendars(String accessToken);

    GoogleEventsListResult listEvents(String accessToken, String calendarId, String syncToken, Instant timeMin, Instant timeMax);

    default GoogleEventsListResult listEventsPaged(String accessToken, String calendarId, String syncToken, Instant timeMin, Instant timeMax, String pageToken) {
        return listEvents(accessToken, calendarId, syncToken, timeMin, timeMax);
    }

    GoogleEventResponse createEvent(String accessToken, String calendarId, GoogleEventPayload payload);

    GoogleEventResponse updateEvent(String accessToken, String calendarId, String externalEventId, GoogleEventPayload payload);

    void deleteEvent(String accessToken, String calendarId, String externalEventId);

    GoogleWatchResponse watchEvents(String accessToken, String calendarId, String channelId, String webhookUrl, String channelToken);

    record GoogleTokenResponse(
            String accessToken,
            String refreshToken,
            Long expiresInSeconds,
            String scope,
            String tokenType
    ) {}

    record GoogleCalendarListItem(
            String id,
            String summary,
            String timeZone,
            String backgroundColor,
            boolean primary
    ) {}

    record GoogleAttendee(
            String email,
            String displayName,
            boolean optional,
            String responseStatus
    ) {}

    record GoogleEventPayload(
            String summary,
            String description,
            String location,
            boolean allDay,
            String startDate,
            String endDate,
            String startDateTime,
            String endDateTime,
            String timeZone,
            String sourceTitle,
            String sourceUrl,
            Map<String, String> extendedPrivateProperties,
            List<GoogleAttendee> attendees
    ) {
        public GoogleEventPayload(
                String summary,
                String description,
                String location,
                boolean allDay,
                String startDate,
                String endDate,
                String startDateTime,
                String endDateTime,
                String timeZone,
                String sourceTitle,
                String sourceUrl,
                Map<String, String> extendedPrivateProperties) {
            this(summary, description, location, allDay, startDate, endDate,
                    startDateTime, endDateTime, timeZone, sourceTitle, sourceUrl,
                    extendedPrivateProperties, List.of());
        }
    }

    record GoogleEventResponse(
            String id,
            String etag,
            String status,
            String htmlLink,
            String summary,
            String description,
            String location,
            boolean allDay,
            String startDate,
            String endDate,
            String startDateTime,
            String endDateTime,
            String updatedAt,
            Map<String, String> extendedPrivateProperties
    ) {}

    record GoogleEventsListResult(
            List<GoogleEventResponse> items,
            String nextSyncToken,
            String nextPageToken
    ) {}

    record GoogleWatchResponse(
            String channelId,
            String resourceId,
            Instant expiration
    ) {}

    class SyncTokenExpiredException extends RuntimeException {
        public SyncTokenExpiredException(String message) {
            super(message);
        }
    }
}
