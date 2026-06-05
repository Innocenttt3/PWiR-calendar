package org.kgmm.client;

import org.kgmm.common.CalendarAdminService;
import org.kgmm.common.CalendarException;
import org.kgmm.common.CalendarService;
import org.kgmm.common.Config;

import java.rmi.registry.LocateRegistry;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;


public class StressTest {

    private static final int THREAD_COUNT = 10;
    private static final int EXPECTED_CAPACITY = 3;
    private static final LocalDate TEST_DATE = LocalDate.now().with(DayOfWeek.MONDAY).plusWeeks(4);
    private static final int TEST_HOUR = 9;

    static void main(String[] args) throws Exception {
        var registry = LocateRegistry.getRegistry(Config.HOST, Config.PORT);
        var adminService = (CalendarAdminService) registry.lookup(Config.ADMIN_SERVICE);
        var service = (CalendarService) registry.lookup(Config.SERVICE);


        System.out.println("CALENDAR CONCURRENCY STRESS TEST");
        System.out.printf("Target slot : %s %02d:00%n", TEST_DATE, TEST_HOUR);
        System.out.printf("Threads : %d%n%n", THREAD_COUNT);

        // given
        System.out.println("1. Creating test users and setting capacity via admin...");
        var adminToken = adminService.login("admin", "admin123");
        adminService.setCapacity(adminToken, EXPECTED_CAPACITY);
        System.out.println("      capacity set to " + EXPECTED_CAPACITY);
        for (int i = 1; i <= THREAD_COUNT; i++) {
            try {
                adminService.addUser(adminToken, "stress" + i, "stress" + i);
                System.out.println("      + stress" + i);
            } catch (CalendarException e) {
                System.out.println("      ~ stress" + i + " already exists");
            }
        }
        adminService.logout(adminToken);

        // given
        System.out.println("2. Cleaning previous bookings on test slot...");
        for (int i = 1; i <= THREAD_COUNT; i++) {
            var tok = service.login("stress" + i, "stress" + i);
            try {
                service.cancelSlot(tok, TEST_DATE, TEST_HOUR);
                System.out.println("      ~ cancelled leftover for stress" + i);
            } catch (CalendarException ignored) {
            }
            service.logout(tok);
        }

        // when
        System.out.println("3. Logging in all threads and firing simultaneously...");
        List<String> tokens = new ArrayList<>();
        for (int i = 1; i <= THREAD_COUNT; i++)
            tokens.add(service.login("stress" + i, "stress" + i));

        var successes = new AtomicInteger(0);
        var rejections = new AtomicInteger(0);
        var startGun = new CountDownLatch(1);
        var done = new CountDownLatch(THREAD_COUNT);

        ExecutorService pool = Executors.newFixedThreadPool(THREAD_COUNT);
        for (int i = 0; i < THREAD_COUNT; i++) {
            final var tok = tokens.get(i);
            final var idx = i + 1;
            pool.submit(() -> {
                try {
                    startGun.await();
                    service.bookSlot(tok, TEST_DATE, TEST_HOUR, "Stress task " + idx);
                    System.out.printf("[stress%02d]  SUCCESS%n", idx);
                    successes.incrementAndGet();
                } catch (CalendarException e) {
                    System.out.printf("[stress%02d]  REJECTED  - %s%n", idx, e.getMessage());
                    rejections.incrementAndGet();
                } catch (Exception e) {
                    System.out.printf("[stress%02d]  ERROR     - %s%n", idx, e.getMessage());
                    rejections.incrementAndGet();
                } finally {
                    done.countDown();
                }
            });
        }

        startGun.countDown();
        done.await();
        pool.shutdown();

        for (var tok : tokens) {
            try {
                service.logout(tok);
            } catch (Exception ignored) {
            }
        }

        // then
        System.out.println();
        System.out.printf("Successes : %d%n", successes.get());
        System.out.printf("Rejected  : %d%n", rejections.get());

        var passed = successes.get() == EXPECTED_CAPACITY;
        System.out.println();
        if (passed)
            System.out.println("PASS - exactly " + EXPECTED_CAPACITY + " bookings accepted");
        else
            System.out.println("FAIL - expected " + EXPECTED_CAPACITY + " successes, but got " + successes.get());
    }
}