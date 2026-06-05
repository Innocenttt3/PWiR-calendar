package org.kgmm.server;

import java.time.LocalDate;

record SlotKey(LocalDate date, int hour) {
}