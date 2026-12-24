package com.brick.settings.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PersonalWorkspaceSettingsDto {

    @Size(min = 1, max = 150, message = "Workspace name must be between 1 and 150 characters")
    private String workspaceName;

    @Size(min = 1, max = 100, message = "Timezone must be between 1 and 100 characters")
    private String timezone;

    @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "Working hours start must be in HH:mm format (00:00-23:59)")
    private String workingHoursStart;

    @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "Working hours end must be in HH:mm format (00:00-23:59)")
    private String workingHoursEnd;

    private Boolean dailyCheckinEnabled;

    @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "Daily check-in reminder time must be in HH:mm format (00:00-23:59)")
    private String dailyCheckinReminderTime;

    @Min(value = 1, message = "Review nudge days must be between 1 and 14")
    @Max(value = 14, message = "Review nudge days must be between 1 and 14")
    private Integer reviewNudgeDays;

    private Boolean desktopNotifications;
}
