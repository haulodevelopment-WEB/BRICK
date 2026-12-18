package com.brick.security;

import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;
    private final OrganizationMembershipRepository membershipRepository;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        if (email == null || email.isBlank()) {
            throw new UsernameNotFoundException("Email cannot be empty");
        }

        String normalizedEmail = email.trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new UsernameNotFoundException("No account found with email: " + normalizedEmail));

        if (user.getStatus() != UserStatus.ACTIVE) {
            log.warn("Attempt to authenticate inactive/suspended account: {}", normalizedEmail);
            throw new UsernameNotFoundException("User account is not active");
        }

        List<OrganizationMembership> activeMemberships = membershipRepository
                .findActiveMembershipsByUserId(user.getId(), MembershipStatus.ACTIVE);

        if (activeMemberships.isEmpty() && !user.isPlatformAdmin()) {
            log.warn("Attempt to authenticate user {} with no active organization membership", normalizedEmail);
            throw new UsernameNotFoundException("User does not belong to any active organization");
        }

        OrganizationMembership primary = activeMemberships.isEmpty() ? null : activeMemberships.get(0);
        UUID activeOrgId = primary != null ? primary.getOrganization().getId() : null;
        String activeOrgName = primary != null ? primary.getOrganization().getName() : null;
        MembershipRole activeRole = primary != null ? primary.getRole() : null;

        return CustomUserDetails.create(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPasswordHash(),
                user.getStatus(),
                activeOrgId,
                activeOrgName,
                activeRole,
                user.isPlatformAdmin()
        );
    }
}
