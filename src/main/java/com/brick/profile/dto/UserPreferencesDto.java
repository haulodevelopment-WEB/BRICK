package com.brick.profile.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserPreferencesDto {
    @Size(max = 20)
    private String theme;
    @Size(max = 40)
    private String language;
    @Size(max = 80)
    private String timezone;
    @Size(max = 30)
    private String dateFormat;
    @Size(max = 20)
    private String timeFormat;
    @Size(max = 20)
    private String firstDayOfWeek;
    @Size(max = 20)
    private String calendarView;
    @Size(max = 40)
    private String defaultCalendar;
    private Boolean desktopNotifications;
}
