package org.kgmm.common;

import org.kgmm.common.dto.BookingDto;
import org.kgmm.common.dto.WeekViewDto;

import java.rmi.Remote;
import java.rmi.RemoteException;
import java.time.LocalDate;
import java.util.List;

public interface CalendarService extends Remote {

    String login(String username, String password)
            throws RemoteException, CalendarException;

    void logout(String token) throws RemoteException;

    WeekViewDto viewWeek(String token, LocalDate weekStart) throws RemoteException, CalendarException;

    void bookSlot(String token, LocalDate date, int hour, String taskName) throws RemoteException, CalendarException;

    void cancelSlot(String token, LocalDate date, int hour) throws RemoteException, CalendarException;

    List<BookingDto> myBookings(String token) throws RemoteException, CalendarException;
}