package cn.campus.club.db;

import cn.campus.club.model.Models.Role;
import cn.campus.club.model.Models.User;
import java.sql.SQLException;
import java.util.Optional;

public record UserDao(Database database) {
    public record Credentials(User user, String passwordHash) {}

    public boolean exists(String username) throws SQLException {
        try (var connection = database.connect();
             var query = connection.prepareStatement("SELECT 1 FROM users WHERE username = ?")) {
            query.setString(1, username);
            try (var rows = query.executeQuery()) {
                return rows.next();
            }
        }
    }

    public void create(String username, String displayName, String passwordHash, Role role) throws SQLException {
        try (var connection = database.connect();
             var insert = connection.prepareStatement("""
                     INSERT INTO users (username, display_name, password_hash, role) VALUES (?, ?, ?, ?)
                     """)) {
            insert.setString(1, username);
            insert.setString(2, displayName);
            insert.setString(3, passwordHash);
            insert.setString(4, role.name());
            insert.executeUpdate();
        }
    }

    public Optional<Credentials> find(String username) throws SQLException {
        try (var connection = database.connect();
             var query = connection.prepareStatement("""
                     SELECT id, display_name, role, password_hash FROM users WHERE username = ?
                     """)) {
            query.setString(1, username);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) {
                    return Optional.empty();
                }
                var user = new User(rows.getLong("id"), rows.getString("display_name"),
                        Role.valueOf(rows.getString("role")));
                return Optional.of(new Credentials(user, rows.getString("password_hash")));
            }
        }
    }
}
