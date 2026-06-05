package org.kgmm.client;

import org.kgmm.common.*;
import org.kgmm.common.dto.*;

import java.rmi.registry.LocateRegistry;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Scanner;

public class UserClient {

    static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    private static final Scanner sc = new Scanner(System.in);
    private static CalendarService service;
    private static String token;

    static void main(String[] args) throws Exception {
        var registry = LocateRegistry.getRegistry(Config.HOST, Config.PORT);
        service = (CalendarService) registry.lookup(Config.SERVICE);

        System.out.println("=== Calendar Client === (server: " + Config.HOST + ":" + Config.PORT + ")");
        login();
        mainMenu();
    }

    private static void login() {
        while (true) {
            System.out.print("Username: ");
            var username = sc.nextLine().trim();
            System.out.print("Password: ");
            var password = sc.nextLine().trim();
            try {
                token = service.login(username, password);
                System.out.println("Logged in as: " + username);
                return;
            } catch (CalendarException e) {
                System.out.println(e.getMessage());
            } catch (Exception e) {
                System.out.println("Connection error: " + e.getMessage());
            }
        }
    }

    private static void mainMenu() {
        while (true) {
            System.out.println("""
                    
                    --- Menu ---
                    [1] View week
                    [2] Book a slot
                    [3] Cancel a slot
                    [4] My bookings
                    [5] Logout
                    [0] Exit""");
            System.out.print("Choice: ");
            try {
                switch (sc.nextLine().trim()) {
                    case "1" -> viewWeek();
                    case "2" -> bookSlot();
                    case "3" -> cancelSlot();
                    case "4" -> myBookings();
                    case "5" -> {
                        service.logout(token);
                        System.out.println("Goodbye!");
                        return;
                    }
                    case "0" -> System.exit(0);
                    default -> System.out.println("Unknown option");
                }
            } catch (CalendarException e) {
                System.out.println(e.getMessage());
            } catch (Exception e) {
                System.out.println("Network error: " + e.getMessage());
            }
        }
    }

    private static void viewWeek() throws Exception {
        var date = promptDate("Date in target week (DD-MM-YYYY, Enter = today): ");
        var wv = service.viewWeek(token, date);
        printWeekView(wv, false);
    }

    private static void bookSlot() throws Exception {
        var date = promptDate("Date (DD-MM-YYYY): ");
        var hour = promptHour();
        System.out.print("Task name: ");
        var task = sc.nextLine().trim();
        if (task.isBlank()) {
            System.out.println("Task name cannot be empty");
            return;
        }
        service.bookSlot(token, date, hour, task);
        System.out.printf("Booked %s %02d:00 - %s%n", date, hour, task);
    }

    private static void cancelSlot() throws Exception {
        var date = promptDate("Date (DD-MM-YYYY): ");
        var hour = promptHour();
        service.cancelSlot(token, date, hour);
        System.out.printf("Cancelled %s %02d:00%n", date, hour);
    }

    private static void myBookings() throws Exception {
        var bookings = service.myBookings(token);
        if (bookings.isEmpty()) {
            System.out.println("No bookings found.");
            return;
        }
        System.out.println("Your bookings:");
        bookings.stream()
                .sorted((a, b) -> a.date().equals(b.date())
                        ? Integer.compare(a.hour(), b.hour())
                        : a.date().compareTo(b.date()))
                .forEach(b -> System.out.printf("  %s %-3s %02d:00-%02d:00  %s%n",
                        DATE_FMT.format(b.date()),
                        b.date().getDayOfWeek().name().substring(0, 3),
                        b.hour(), b.hour() + 1,
                        b.taskName()));
    }

    static void printWeekView(WeekViewDto wv, boolean showNames) {
        System.out.printf("%n=== Week of %s ===%n", DATE_FMT.format(wv.weekStart()));

        System.out.printf("%-14s", "");
        for (int d = 0; d < 5; d++) {
            var date = wv.weekStart().plusDays(d);
            System.out.printf("%-20s", date.getDayOfWeek().toString().substring(0, 3) + " " + DATE_FMT.format(date));
        }
        System.out.println();

        for (int h = 8; h < 16; h++) {
            final int hour = h;
            System.out.printf("%02d:00-%02d:00   ", h, h + 1);
            for (int d = 1; d <= 5; d++) {
                final int dayVal = d;
                var slot = wv.slots().stream()
                        .filter(s -> s.date().getDayOfWeek().getValue() == dayVal && s.hour() == hour)
                        .findFirst();
                slot.ifPresentOrElse(s -> {
                    var cell = (s.isFull() ? "[FULL]" : "[%d free]".formatted(s.freeSlots()));
                    if (showNames && !s.bookings().isEmpty()) {
                        cell += " " + s.bookings().stream()
                                .map(BookingDto::username)
                                .reduce((a, b) -> a + "," + b).orElse("");
                    }
                    System.out.printf("%-20s", cell);
                }, () -> System.out.printf("%-20s", "-"));
            }
            System.out.println();
        }
    }

    static LocalDate promptDate(String prompt) {
        while (true) {
            System.out.print(prompt);
            var input = sc.nextLine().trim();
            if (input.isEmpty()) return LocalDate.now();
            try {
                return LocalDate.parse(input, DATE_FMT);
            } catch (DateTimeParseException e) {
                System.out.println("Invalid date. Use DD-MM-YYYY.");
            }
        }
    }

    static int promptHour() {
        while (true) {
            System.out.print("Hour (8-15): ");
            try {
                var h = Integer.parseInt(sc.nextLine().trim());
                if (h >= 8 && h <= 15) return h;
                System.out.println("Hour must be 8-15.");
            } catch (NumberFormatException e) {
                System.out.println("Enter a number.");
            }
        }
    }
}