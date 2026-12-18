package com.brick.inbox.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PersonalInboxResponseDto {
    private List<PersonalConversationSummaryDto> conversations;
    private PersonalConversationDetailDto activeConversation;
    private PersonalCountsDto counts;
    private InboxCountsDto inboxCounts;
    private int page;
    private int size;
    private long totalElements;
    private int totalPages;
    private boolean hasMore;
}
