package io.github.residentgdfx.afubridge;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Objects;

public record Reading(Instant time, ZoneOffset offset, double kg, Double bodyFat) {
    public Reading {
        Objects.requireNonNull(time);
        Objects.requireNonNull(offset);
        if (!Double.isFinite(kg) || kg < 1 || kg > 500) {
            throw new IllegalArgumentException("体重必须在 1–500 公斤之间");
        }
        if (bodyFat != null && (!Double.isFinite(bodyFat) || bodyFat <= 0 || bodyFat > 100)) {
            throw new IllegalArgumentException("体脂率必须大于 0 且不超过 100%");
        }
    }
}
