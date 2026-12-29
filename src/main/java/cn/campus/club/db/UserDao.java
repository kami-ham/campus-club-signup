package cn.campus.club.db;

import cn.campus.club.model.Models.Role;
import cn.campus.club.model.Models.User;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;

public record UserDao(Database database) {
    public record Credentials(User user, String passwordHash) {}

    public long create(Connection connection, String username, String displayName, String passwordHash, Role role)
            throws SQLException {
        try (var insert = connection.prepareStatement("""
                INSERT INTO users (username, display_name, password_hash, role) VALUES (?, ?, ?, ?)
                """, Statement.RETURN_GENERATED_KEYS)) {
            insert.setString(1, username);
            insert.setString(2, displayName);
            insert.setString(3, passwordHash);
            insert.setString(4, role.name());
            insert.executeUpdate();
            try (var keys = insert.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
                throw new SQLException("Missing generated user ID");
            }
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
