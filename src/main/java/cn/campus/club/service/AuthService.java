package cn.campus.club.service;

import cn.campus.club.db.ActivityDao;
import cn.campus.club.db.Database;
import cn.campus.club.db.UserDao;
import cn.campus.club.model.Models;
import cn.campus.club.model.Models.User;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.HexFormat;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public record AuthService(Database database, UserDao users, ActivityDao activities) {
    private static final String DUMMY_HASH = "00000000000000000000000000000000:"
            + "0000000000000000000000000000000000000000000000000000000000000000";

    public record ClubChoice(Long clubId, String newClubName) {
        public static ClubChoice createNew(String name) {
            return new ClubChoice(null, name);
        }

        public static ClubChoice joinExisting(long clubId) {
            return new ClubChoice(clubId, null);
        }
    }

    public User login(String username, char[] password) throws SQLException {
        var credentials = users.find(username.strip());
        String hash = credentials.map(UserDao.Credentials::passwordHash).orElse(DUMMY_HASH);
        if (!matches(password, hash) || credentials.isEmpty()) {
            throw new RuleViolation("账号或密码不正确。");
        }
        return credentials.orElseThrow().user();
    }

    public User register(String username, String displayName, char[] password, Models.Role role,
                         ClubChoice club) throws SQLException {
        String name = username.strip();
        String display = displayName.strip();
        if (name.isEmpty() || name.codePointCount(0, name.length()) > 32) {
            throw new RuleViolation("账号须填写且最多 32 个字符。");
        }
        if (display.isEmpty() || display.codePointCount(0, display.length()) > 40) {
            throw new RuleViolation("姓名须填写且最多 40 个字符。");
        }
        if (password.length < 6 || password.length > 64) {
            throw new RuleViolation("密码长度须在 6 至 64 个字符之间。");
        }
        if (role == Models.Role.ORGANIZER && club == null) {
            throw new RuleViolation("负责人注册须关联社团。");
        }
        if (role == Models.Role.ORGANIZER && club.newClubName() != null) {
            String clubName = club.newClubName().strip();
            if (clubName.isEmpty() || clubName.codePointCount(0, clubName.length()) > 60) {
                throw new RuleViolation("社团名称须填写且最多 60 个字符。");
            }
        }
        if (users.exists(name)) {
            throw new RuleViolation("该账号已被注册。");
        }
        try (var connection = database.connect()) {
            connection.setAutoCommit(false);
            try {
                long userId = insertUser(connection, name, display, hash(password), role);
                if (role == Models.Role.ORGANIZER) {
                    long clubId;
                    if (club.newClubName() != null) {
                        clubId = activities.createClub(connection, club.newClubName().strip(), userId);
                    } else {
                        clubId = club.clubId();
                    }
                    activities.addOrganizer(connection, clubId, userId);
                }
                connection.commit();
                return users.find(name).orElseThrow().user();
            } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                if (exception instanceof SQLException sql && isDuplicate(sql)) {
                    throw new RuleViolation("该账号已被注册。");
                }
                throw exception;
            }
        }
    }

    private long insertUser(Connection connection, String username, String displayName, String passwordHash,
                            Models.Role role) throws SQLException {
        try (var insert = connection.prepareStatement("""
                INSERT INTO users (username, display_name, password_hash, role) VALUES (?, ?, ?, ?)
                """, java.sql.Statement.RETURN_GENERATED_KEYS)) {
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

    private static boolean isDuplicate(SQLException exception) {
        return exception.getErrorCode() == 1062 || exception.getSQLState() != null
                && exception.getSQLState().startsWith("23");
    }

    private static String hash(char[] password) {
        var hex = HexFormat.of();
        var random = new java.security.SecureRandom();
        byte[] salt = new byte[16];
        random.nextBytes(salt);
        var spec = new PBEKeySpec(password, salt, 600_000, 256);
        try {
            var derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
            return hex.formatHex(salt) + ":" + hex.formatHex(derived);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("无法生成密码。", exception);
        } finally {
            spec.clearPassword();
        }
    }

    private static boolean matches(char[] password, String encoded) {
        var hex = HexFormat.of();
        var spec = new PBEKeySpec(password, hex.parseHex(encoded.substring(0, 32)), 600_000, 256);
        try {
            var actual = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return MessageDigest.isEqual(actual, hex.parseHex(encoded.substring(33)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("无法验证密码。", exception);
        } finally {
            spec.clearPassword();
        }
    }
}
