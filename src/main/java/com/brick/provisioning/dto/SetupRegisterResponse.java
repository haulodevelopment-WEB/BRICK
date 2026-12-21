package com.brick.provisioning.dto;

import com.brick.auth.dto.UserProfileDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SetupRegisterResponse {
    private UserProfileDto user;
    private String redirectUrl;
}
