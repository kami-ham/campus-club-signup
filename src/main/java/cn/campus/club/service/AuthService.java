package cn.campus.club.service;

import cn.campus.club.db.ActivityDao;
import cn.campus.club.db.Database;
import cn.campus.club.db.UserDao;
import cn.campus.club.model.Models.Club;
import cn.campus.club.model.Models.Role;
import cn.campus.club.model.Models.User;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.HexFormat;
import java.util.List;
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

    public User login(String username, char[] password, Role selected) throws SQLException {
        User user = login(username, password);
        if (user.role() != selected) {
            throw new RuleViolation("该账号不属于所选的登录身份。");
        }
        return user;
    }

    public List<Club> availableClubs() throws SQLException {
        return activities.allClubs();
    }

    public User register(String username, String displayName, char[] password, Role role,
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
        if (role == null || (role == Role.STUDENT && club != null)) {
            throw new RuleViolation("请选择正确的注册身份。");
        }
        if (role == Role.ORGANIZER && (club == null || (club.clubId() == null) == (club.newClubName() == null))) {
            throw new RuleViolation("负责人注册须选择新建社团或申请加入已有社团。");
        }
        if (club != null && club.newClubName() != null) {
            String clubName = club.newClubName().strip();
            if (clubName.isEmpty() || clubName.codePointCount(0, clubName.length()) > 60) {
                throw new RuleViolation("社团名称须填写且最多 60 个字符。");
            }
            checkPlainText(clubName);
        }
        checkPlainText(name);
        checkPlainText(display);
        String passwordHash = hash(password);
        try (var connection = database.connect()) {
            connection.setAutoCommit(false);
            try {
                long userId;
                try {
                    userId = users.create(connection, name, display, passwordHash, role);
                } catch (SQLException exception) {
                    if (exception.getErrorCode() == 1062) {
                        throw new RuleViolation("该账号已被注册。");
                    }
                    throw exception;
                }
                if (role == Role.ORGANIZER) {
                    registerOrganizer(connection, userId, club);
                }
                connection.commit();
                return new User(userId, display, role);
            } catch (SQLException | RuntimeException exception) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackException) {
                    exception.addSuppressed(rollbackException);
                }
                throw exception;
            }
        }
    }

    private void registerOrganizer(Connection connection, long userId, ClubChoice club) throws SQLException {
        if (club.clubId() != null) {
            if (!activities.requestAccess(connection, club.clubId(), userId)) {
                throw new RuleViolation("社团不存在，请重新选择。");
            }
            return;
        }
        long clubId;
        try {
            clubId = activities.createClub(connection, club.newClubName().strip(), userId);
        } catch (SQLException exception) {
            if (exception.getErrorCode() == 1062) {
                throw new RuleViolation("该社团名称已存在，请改名或申请加入已有社团。");
            }
            throw exception;
        }
        activities.addOrganizer(connection, clubId, userId);
    }

    // Swing 标签和下拉列表会将特定前缀的内容解释为 HTML。
    private static void checkPlainText(String value) {
        if (value.regionMatches(true, 0, "<html>", 0, 6) || value.chars().anyMatch(Character::isISOControl)) {
            throw new RuleViolation("账号、姓名和社团名称须为单行纯文本。");
        }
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
