package com.brick.team.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateTeamMemberRoleRequestDto {
    @NotBlank(message = "Member role is required")
    private String memberRole;
}
