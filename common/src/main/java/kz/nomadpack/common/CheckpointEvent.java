package kz.nomadpack.common;

import java.util.UUID;

public record CheckpointEvent(UUID id, UUID userId, String correlationId) {
    public static final String TOPIC = "checkpoint.delivery";
}
