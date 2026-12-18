package com.brick.team.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.*;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AddTeamMembersRequestDto {
    @NotEmpty(message = "At least one employee must be selected")
    @Valid
    private List<TeamMemberInputDto> members;
}
