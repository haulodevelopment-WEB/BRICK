package com.brick.auth.dto;

import com.brick.organization.entity.MembershipRole;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrganizationMembershipDto {
    private UUID organizationId;
    private String name;
    private String accountType;
    private MembershipRole role;
    private boolean active;
}
