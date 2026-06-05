package org.kgmm.server;

import org.kgmm.common.*;
import org.kgmm.common.dto.*;

import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

class CalendarServiceImpl extends UnicastRemoteObject implements CalendarAdminService {

    private final CalendarStore store;

    public CalendarServiceImpl(CalendarStore store) throws RemoteException {
        super();
        this.store = store;
    }

    @Override
    public String login(String username, String password)
            throws RemoteException, CalendarException {
        return store.login(username, password).token();
    }

    @Override
    public void logout(String token) throws RemoteException {
        store.logout(token);
    }

    @Override
    public WeekViewDto viewWeek(String token, LocalDate weekStart)
            throws RemoteException, CalendarException {
        store.requireSession(token);
        var monday = toMonday(weekStart);
        return new WeekViewDto(monday, store.getWeekSlots(monday));
    }

    @Override
    public void bookSlot(String token, LocalDate date, int hour, String taskName)
            throws RemoteException, CalendarException {
        var session = store.requireSession(token);
        validateSlot(date, hour);
        if (taskName == null || taskName.isBlank())
            throw new CalendarException("Task name cannot be empty");
        store.book(session.username(), date, hour, taskName.trim());
    }

    @Override
    public void cancelSlot(String token, LocalDate date, int hour)
            throws RemoteException, CalendarException {
        var session = store.requireSession(token);
        validateSlot(date, hour);
        store.cancel(session.username(), date, hour);
    }

    @Override
    public List<BookingDto> myBookings(String token) throws RemoteException, CalendarException {
        return store.getUserBookings(store.requireSession(token).username());
    }

    @Override
    public void addUser(String token, String newUsername, String password)
            throws RemoteException, CalendarException {
        store.requireAdmin(token);
        if (newUsername == null || newUsername.isBlank())
            throw new CalendarException("Username cannot be empty");
        if (password == null || password.length() < 4)
            throw new CalendarException("Password must be at least 4 characters");
        store.addUser(newUsername.trim(), password);
    }

    @Override
    public void removeUser(String token, String username)
            throws RemoteException, CalendarException {
        store.requireAdmin(token);
        if (username == null || username.isBlank())
            throw new CalendarException("Username cannot be empty");
        store.removeUser(username.trim());
    }

    @Override
    public void setCapacity(String token, int n)
            throws RemoteException, CalendarException {
        store.requireAdmin(token);
        store.setCapacity(n);
    }

    @Override
    public WeekViewDto viewWeekAdmin(String token, LocalDate weekStart)
            throws RemoteException, CalendarException {
        store.requireAdmin(token);
        var monday = toMonday(weekStart);
        return new WeekViewDto(monday, store.getWeekSlots(monday));
    }

    @Override
    public List<String> listUsers(String token) throws RemoteException, CalendarException {
        store.requireAdmin(token);
        return store.listUsers();
    }

    private void validateSlot(LocalDate date, int hour) throws CalendarException {
        var dow = date.getDayOfWeek();
        if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY)
            throw new CalendarException("Bookings are only available Monday-Friday");
        if (hour < 8 || hour > 15)
            throw new CalendarException("Hour must be between 8 and 15 inclusive");
    }

    private LocalDate toMonday(LocalDate date) {
        return date.with(DayOfWeek.MONDAY);
    }
}
