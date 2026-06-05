package org.kgmm.server;

import org.kgmm.common.CalendarException;
import org.kgmm.common.dto.BookingDto;
import org.kgmm.common.dto.SlotInfoDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.stream.IntStream;

class CalendarStore {

    private static final Logger log = LoggerFactory.getLogger(CalendarStore.class);

    private final ConcurrentHashMap<SlotKey, ReentrantReadWriteLock> slotLocks = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<SlotKey, List<BookingDto>> slotData = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, User> users = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Session> sessions = new ConcurrentHashMap<>();
    private final AtomicInteger capacity;
    private final DatabaseRepository db;

    CalendarStore(DatabaseRepository db) throws SQLException {
        this.db = db;
        this.capacity = new AtomicInteger(Integer.parseInt(db.getConfig("capacity", "3")));

        db.loadAllUsers().forEach(r ->
                users.put(r.username(), new User(r.username(), r.passwordHash(), Role.valueOf(r.role()))));

        db.loadAllBookings().forEach(b ->
                slotData.computeIfAbsent(new SlotKey(b.date(), b.hour()), _ -> new ArrayList<>()).add(b));

        if (users.isEmpty()) seedAdmin();
    }

    private void seedAdmin() {
        users.put("admin", new User("admin", hash("admin123"), Role.ADMIN));
    }


    void book(String username, LocalDate date, int hour, String taskName) throws CalendarException {
        if (hour < 8 || hour > 15)
            throw new CalendarException("Hour must be between 8 and 15");
        if (taskName == null || taskName.isBlank())
            throw new CalendarException("Task name cannot be empty");
        if (date.isBefore(LocalDate.now()))
            throw new CalendarException("Cannot book a slot in the past");
        if (date.isEqual(LocalDate.now()) && hour <= LocalTime.now().getHour())
            throw new CalendarException("Cannot book a slot that has already passed today");

        var key = new SlotKey(date, hour);
        var lock = lockFor(key);

        lock.writeLock().lock();
        try {
            var bookings = slotData.computeIfAbsent(key, _ -> new ArrayList<>());
            var hh = "%02d".formatted(hour);

            if (bookings.size() >= capacity.get()) {
                log.warn("SLOT FULL {} {}:00  [{}/{}] - rejected: {}",
                        date, hh, bookings.size(), capacity.get(), username);
                throw new CalendarException(
                        "Slot is full (%d/%d)".formatted(bookings.size(), capacity.get()));
            }
            if (bookings.stream().anyMatch(b -> b.username().equals(username))) {
                log.warn("COLLISION {} {}:00 - {} already booked", date, hh, username);
                throw new CalendarException("You already have a booking in this time slot");
            }

            bookings.add(new BookingDto(username, taskName, date, hour));
            log.info("BOOKED {} {}:00  [{}/{}]  {} - \"{}\"",
                    date, hh, bookings.size(), capacity.get(), username, taskName);
        } finally {
            lock.writeLock().unlock();
        }
    }

    void cancel(String username, LocalDate date, int hour) throws CalendarException {
        var key = new SlotKey(date, hour);
        var lock = lockFor(key);

        lock.writeLock().lock();
        try {
            var bookings = slotData.get(key);
            if (bookings == null || bookings.stream().noneMatch(b -> b.username().equals(username)))
                throw new CalendarException("You have no booking in this slot");

            bookings.removeIf(b -> b.username().equals(username));
            log.info("CANCELLED {} {}:00  {} (remaining: {})", date, "%02d".formatted(hour), username, bookings.size());
        } finally {
            lock.writeLock().unlock();
        }
    }


    List<SlotInfoDto> getWeekSlots(LocalDate weekStart) {
        return IntStream.range(0, 5)
                .mapToObj(weekStart::plusDays)
                .flatMap(day -> slotsForDay(day).stream())
                .toList();
    }

    private List<SlotInfoDto> slotsForDay(LocalDate day) {
        var slots = new ArrayList<SlotInfoDto>(8);
        for (int hour = 8; hour < 16; hour++) {
            var key = new SlotKey(day, hour);
            var lock = lockFor(key);
            lock.readLock().lock();
            try {
                slots.add(new SlotInfoDto(day, hour, capacity.get(),
                        new ArrayList<>(slotData.getOrDefault(key, List.of()))));
            } finally {
                lock.readLock().unlock();
            }
        }
        return slots;
    }

    List<BookingDto> getUserBookings(String username) {
        return slotData.entrySet().stream()
                .flatMap(e -> {
                    var lock = lockFor(e.getKey());
                    lock.readLock().lock();
                    try {
                        return e.getValue().stream().filter(b -> b.username().equals(username));
                    } finally {
                        lock.readLock().unlock();
                    }
                })
                .toList();
    }


    List<String> listUsers() {
        return users.values().stream()
                .map(u -> u.username() + " [" + u.role().name().toLowerCase() + "]")
                .sorted()
                .toList();
    }

    void addUser(String username, String password) throws CalendarException {
        if (username == null || username.isBlank())
            throw new CalendarException("Username cannot be empty");
        if (password == null || password.length() < 4)
            throw new CalendarException("Password must be at least 4 characters");
        if (users.containsKey(username))
            throw new CalendarException("User already exists: " + username);
        users.put(username, new User(username, hash(password), Role.USER));
        log.info("USER ADDED {}", username);
    }

    void removeUser(String username) throws CalendarException {
        if (!users.containsKey(username))
            throw new CalendarException("User not found: " + username);
        if ("admin".equals(username))
            throw new CalendarException("Cannot remove the admin account");
        users.remove(username);
        sessions.values().removeIf(s -> s.username().equals(username));
        slotData.values().forEach(list -> list.removeIf(b -> b.username().equals(username)));
        log.info("USER REMOVED {}", username);
    }

    void setCapacity(int n) throws CalendarException {
        if (n < 1) throw new CalendarException("Capacity must be at least 1");
        var overbooked = slotData.values().stream().filter(list -> list.size() > n).count();
        if (overbooked > 0)
            log.warn("CAPACITY {} -> {} - {} slot(s) already exceed new capacity (existing bookings kept)",
                    capacity.get(), n, overbooked);
        log.info("CAPACITY {} -> {}", capacity.getAndSet(n), n);
    }

    int getCapacity() {
        return capacity.get();
    }


    Session login(String username, String password) throws CalendarException {
        var user = users.get(username);
        if (user == null || !user.passwordHash().equals(hash(password))) {
            log.warn("LOGIN FAIL {}", username);
            throw new CalendarException("Invalid username or password");
        }
        var session = Session.create(username, user.role());
        sessions.put(session.token(), session);
        log.info("LOGIN {} ({})", username, user.role());
        return session;
    }

    void logout(String token) {
        var s = sessions.remove(token);
        if (s != null) log.info("LOGOUT {}", s.username());
    }

    Session requireSession(String token) throws CalendarException {
        var s = sessions.get(token);
        if (s == null) throw new CalendarException("Session expired - please log in again");
        s.touch();
        return s;
    }

    Session requireAdmin(String token) throws CalendarException {
        var s = requireSession(token);
        if (s.role() != Role.ADMIN) throw new CalendarException("Admin privileges required");
        return s;
    }

    void cleanExpiredSessions(int maxIdleMinutes) {
        var before = sessions.size();
        sessions.values().removeIf(s -> s.isExpired(maxIdleMinutes));
        var removed = before - sessions.size();
        if (removed > 0) log.info("SESSION GC removed {} expired session(s)", removed);
    }

    void saveSnapshot() throws SQLException {
        var allBookings = slotData.values().stream().flatMap(List::stream).toList();
        var allUsers = users.values().stream()
                .map(u -> new UserRecord(u.username(), u.passwordHash(), u.role().name()))
                .toList();
        db.saveSnapshot(allUsers, allBookings, capacity.get());
        log.info("SNAPSHOT saved {} user(s), {} booking(s)", allUsers.size(), allBookings.size());
    }

    private ReentrantReadWriteLock lockFor(SlotKey key) {
        return slotLocks.computeIfAbsent(key, _ -> new ReentrantReadWriteLock());
    }

    private static String hash(String input) {
        try {
            var md = MessageDigest.getInstance("SHA-256");
            var bytes = md.digest(input.getBytes(StandardCharsets.UTF_8));
            var sb = new StringBuilder();
            for (var b : bytes) sb.append("%02x".formatted(b));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }
}
