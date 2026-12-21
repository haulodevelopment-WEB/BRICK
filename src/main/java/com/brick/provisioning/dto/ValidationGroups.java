package com.brick.provisioning.dto;

/**
 * Bean Validation marker groups keyed on accountType for registration.
 */
public final class ValidationGroups {

    private ValidationGroups() {
    }

    public interface Personal {
    }

    public interface Organization {
    }
}
