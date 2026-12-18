package com.brick.meeting.dto;

import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReviewRescheduleRequestDto {
    private String decision; // APPROVE or DECLINE
    private String reviewNote;
    private Boolean requireReconfirmation;
}
