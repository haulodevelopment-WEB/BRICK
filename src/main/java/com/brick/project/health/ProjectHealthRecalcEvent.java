package com.brick.project.health;

import java.util.UUID;

public record ProjectHealthRecalcEvent(UUID projectId, String reason) {
}
