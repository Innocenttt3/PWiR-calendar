package org.kgmm.common;

import org.kgmm.common.dto.WeekViewDto;

import java.rmi.RemoteException;
import java.time.LocalDate;
import java.util.List;

public interface CalendarAdminService extends CalendarService {

    void addUser(String token, String newUsername, String password)
            throws RemoteException, CalendarException;

    void removeUser(String token, String username)
            throws RemoteException, CalendarException;

    void setCapacity(String token, int n)
            throws RemoteException, CalendarException;

    WeekViewDto viewWeekAdmin(String token, LocalDate weekStart)
            throws RemoteException, CalendarException;

    List<String> listUsers(String token)
            throws RemoteException, CalendarException;
}