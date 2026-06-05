package org.kgmm.client;

import org.kgmm.common.*;
import org.kgmm.common.dto.*;

import java.rmi.registry.LocateRegistry;
import java.util.Scanner;

public class AdminClient {
    private static final Scanner sc = new Scanner(System.in);
    private static CalendarAdminService service;
    private static String token;

    static void main(String[] args) throws Exception {
        var registry = LocateRegistry.getRegistry(Config.HOST, Config.PORT);
        service = (CalendarAdminService) registry.lookup(Config.ADMIN_SERVICE);

        System.out.println("=== Calendar Admin Client === (server: " + Config.HOST + ":" + Config.PORT + ")");
        login();
        adminMenu();
    }

    private static void login() {
        while (true) {
            System.out.print("Admin username: ");
            var username = sc.nextLine().trim();
            System.out.print("Password: ");
            var password = sc.nextLine().trim();
            try {
                token = service.login(username, password);
                System.out.println("Logged in as: " + username);
                return;
            } catch (CalendarException e) {
                System.out.println("  ! " + e.getMessage());
            } catch (Exception e) {
                System.out.println("  ! Connection error: " + e.getMessage());
            }
        }
    }

    private static void adminMenu() {
        while (true) {
            System.out.println("""
                    
                    --- Admin Menu ---
                    [1] Add user
                    [2] Remove user
                    [3] Set slot capacity
                    [4] View week (full)
                    [5] List users
                    [0] Exit""");
            System.out.print("Choice: ");
            try {
                switch (sc.nextLine().trim()) {
                    case "1" -> addUser();
                    case "2" -> removeUser();
                    case "3" -> setCapacity();
                    case "4" -> viewWeek();
                    case "5" -> listUsers();
                    case "0" -> {
                        service.logout(token);
                        System.out.println("Goodbye!");
                        return;
                    }
                    default -> System.out.println("  ! Unknown option");
                }
            } catch (CalendarException e) {
                System.out.println("  ! " + e.getMessage());
            } catch (Exception e) {
                System.out.println("  ! Network error: " + e.getMessage());
            }
        }
    }

    private static void addUser() throws Exception {
        System.out.print("New username: ");
        var username = sc.nextLine().trim();
        System.out.print("Password (min 4 chars): ");
        var password = sc.nextLine().trim();
        service.addUser(token, username, password);
        System.out.println("User created: " + username);
    }

    private static void removeUser() throws Exception {
        System.out.print("Username to remove: ");
        var username = sc.nextLine().trim();
        service.removeUser(token, username);
        System.out.println("User removed: " + username);
    }

    private static void setCapacity() throws Exception {
        System.out.print("New slot capacity (>=1): ");
        try {
            var n = Integer.parseInt(sc.nextLine().trim());
            service.setCapacity(token, n);
            System.out.println("Capacity set to: " + n);
        } catch (NumberFormatException e) {
            System.out.println("Enter a valid number");
        }
    }

    private static void viewWeek() throws Exception {
        var date = UserClient.promptDate("Date in target week (DD-MM-YYYY, Enter = today): ");
        var wv = service.viewWeekAdmin(token, date);
        UserClient.printWeekView(wv, true);
    }

    private static void listUsers() throws Exception {
        var users = service.listUsers(token);
        System.out.println("Users (" + users.size() + "):");
        users.forEach(u -> System.out.println("  " + u));
    }
}