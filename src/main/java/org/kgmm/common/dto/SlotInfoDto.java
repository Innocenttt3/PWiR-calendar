package org.kgmm.common.dto;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.List;

public record SlotInfoDto(LocalDate date, int hour, int capacity, List<BookingDto> bookings)
        implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    public int freeSlots() {
        return capacity - bookings.size();
    }

    public boolean isFull() {
        return bookings.size() >= capacity;
    }
}
