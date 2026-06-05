package org.kgmm.common.dto;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.List;

public record WeekViewDto(LocalDate weekStart, List<SlotInfoDto> slots) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;
}
