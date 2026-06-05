package org.kgmm.common;

import java.io.Serial;

public class CalendarException extends Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    public CalendarException(String message) {
        super(message);
    }
}