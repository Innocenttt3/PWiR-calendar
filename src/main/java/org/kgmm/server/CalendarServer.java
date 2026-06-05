package org.kgmm.server;

import org.kgmm.common.CalendarService;
import org.kgmm.common.Config;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.rmi.registry.LocateRegistry;

class CalendarServer {

    private static final Logger log = LoggerFactory.getLogger(CalendarServer.class);

    static void main(String[] args) throws Exception {
        var port = args.length > 0 ? Integer.parseInt(args[0]) : Config.PORT;
        var dbPath = args.length > 1 ? args[1] : "calendar.db";

        var db = new DatabaseRepository(dbPath);
        var store = new CalendarStore(db);
        CalendarService service = new CalendarServiceImpl(store);

        var registry = LocateRegistry.createRegistry(port);
        registry.rebind(Config.SERVICE, service);
        registry.rebind(Config.ADMIN_SERVICE, service);

        Thread.ofVirtual()
                .name("session-cleaner")
                .start(() -> {
                    while (!Thread.currentThread().isInterrupted()) {
                        try {
                            Thread.sleep(5 * 60_000L);
                            store.cleanExpiredSessions(30);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    }
                });

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            log.info("Shutting down...");
            try {
                store.saveSnapshot();
            } catch (Exception e) {
                log.error("Snapshot failed: {}", e.getMessage());
            }
            try {
                db.close();
            } catch (Exception ignored) {
            }
        }));

        System.out.println("Calendar RMI Server started");
        System.out.println("  port=" + port + " db=" + dbPath + " capacity=" + store.getCapacity());
        System.out.println("  default admin: admin / admin123");
        System.out.println("Press Ctrl+C to stop.");
    }
}