package org.kgmm.server;

import org.kgmm.common.dto.BookingDto;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

class DatabaseRepository implements AutoCloseable {


    private static final String CREATE_USERS_TABLE = """
            CREATE TABLE IF NOT EXISTS users (
                username      TEXT PRIMARY KEY,
                password_hash TEXT NOT NULL,
                role          TEXT NOT NULL
            )
            """;

    private static final String CREATE_BOOKINGS_TABLE = """
            CREATE TABLE IF NOT EXISTS bookings (
                id        INTEGER PRIMARY KEY AUTOINCREMENT,
                username  TEXT    NOT NULL,
                slot_date TEXT    NOT NULL,
                slot_hour INTEGER NOT NULL,
                task_name TEXT    NOT NULL,
                UNIQUE(username, slot_date, slot_hour)
            )
            """;

    private static final String CREATE_CONFIG_TABLE = """
            CREATE TABLE IF NOT EXISTS config (
                key   TEXT PRIMARY KEY,
                value TEXT NOT NULL
            )
            """;

    private static final String SELECT_ALL_USERS =
            "SELECT username, password_hash, role FROM users";

    private static final String SELECT_ALL_BOOKINGS =
            "SELECT username, task_name, slot_date, slot_hour FROM bookings";

    private static final String SELECT_CONFIG =
            "SELECT value FROM config WHERE key=?";

    private static final String DELETE_ALL_USERS = "DELETE FROM users";
    private static final String DELETE_ALL_BOOKINGS = "DELETE FROM bookings";
    private static final String INSERT_USER =
            "INSERT INTO users(username, password_hash, role) VALUES(?,?,?)";
    private static final String INSERT_BOOKING =
            "INSERT INTO bookings(username, slot_date, slot_hour, task_name) VALUES(?,?,?,?)";
    private static final String UPSERT_CONFIG =
            "INSERT OR REPLACE INTO config(key, value) VALUES(?,?)";

    private final Connection conn;

    DatabaseRepository(String dbPath) throws SQLException {
        conn = DriverManager.getConnection("jdbc:sqlite:" + dbPath);
        initSchema();
    }

    private synchronized void initSchema() throws SQLException {
        try (var st = conn.createStatement()) {
            st.executeUpdate(CREATE_USERS_TABLE);
            st.executeUpdate(CREATE_BOOKINGS_TABLE);
            st.executeUpdate(CREATE_CONFIG_TABLE);
        }
    }

    synchronized List<UserRecord> loadAllUsers() throws SQLException {
        var result = new ArrayList<UserRecord>();
        try (var st = conn.createStatement();
             var rs = st.executeQuery(SELECT_ALL_USERS)) {
            while (rs.next()) {
                result.add(new UserRecord(rs.getString(1), rs.getString(2), rs.getString(3)));
            }
        }
        return result;
    }

    synchronized List<BookingDto> loadAllBookings() throws SQLException {
        var result = new ArrayList<BookingDto>();
        try (var st = conn.createStatement();
             var rs = st.executeQuery(SELECT_ALL_BOOKINGS)) {
            while (rs.next()) {
                result.add(new BookingDto(
                        rs.getString(1),
                        rs.getString(2),
                        LocalDate.parse(rs.getString(3)),
                        rs.getInt(4)
                ));
            }
        }
        return result;
    }

    synchronized String getConfig(String key, String defaultValue) throws SQLException {
        try (var ps = conn.prepareStatement(SELECT_CONFIG)) {
            ps.setString(1, key);
            try (var rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : defaultValue;
            }
        }
    }

    synchronized void saveSnapshot(Collection<UserRecord> users,
                                   Collection<BookingDto> bookings,
                                   int capacity) throws SQLException {
        conn.setAutoCommit(false);
        try {
            try (var st = conn.createStatement()) {
                st.executeUpdate(DELETE_ALL_BOOKINGS);
                st.executeUpdate(DELETE_ALL_USERS);
            }
            try (var ps = conn.prepareStatement(INSERT_USER)) {
                for (var u : users) {
                    ps.setString(1, u.username());
                    ps.setString(2, u.passwordHash());
                    ps.setString(3, u.role());
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            try (var ps = conn.prepareStatement(INSERT_BOOKING)) {
                for (var b : bookings) {
                    ps.setString(1, b.username());
                    ps.setString(2, b.date().toString());
                    ps.setInt(3, b.hour());
                    ps.setString(4, b.taskName());
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            try (var ps = conn.prepareStatement(UPSERT_CONFIG)) {
                ps.setString(1, "capacity");
                ps.setString(2, String.valueOf(capacity));
                ps.executeUpdate();
            }
            conn.commit();
        } catch (SQLException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    @Override
    public synchronized void close() throws SQLException {
        conn.close();
    }

}
