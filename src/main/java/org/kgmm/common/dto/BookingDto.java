package org.kgmm.common.dto;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;

public record BookingDto(String username, String taskName, LocalDate date, int hour)
        implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;
}
