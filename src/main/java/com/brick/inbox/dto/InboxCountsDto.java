package com.brick.inbox.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InboxCountsDto {
    private long all;
    private long needsAction;
    private long updates;
    private long personal;
    private long personalUnread;
    private long personalRequests;
    private long personalSent;
    private long archived;
    private long unread;
    private long mentions;
    private long following;
    private long snoozed;
}
