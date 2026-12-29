package cn.campus.club.db;

import cn.campus.club.model.Models.Activity;
import cn.campus.club.model.Models.Club;
import cn.campus.club.model.Models.NewActivity;
import cn.campus.club.model.Models.OrganizerRequest;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public record ActivityDao(Database database) {
    public record LockedActivity(long clubId, int capacity, LocalDateTime deadline,
                                 LocalDateTime start) {}

    public boolean isOrganizer(Connection connection, long clubId, long organizerId) throws SQLException {
        try (var query = connection.prepareStatement("""
                SELECT 1 FROM club_organizers WHERE club_id = ? AND organizer_id = ?
                """)) {
            query.setLong(1, clubId);
            query.setLong(2, organizerId);
            try (var rows = query.executeQuery()) {
                return rows.next();
            }
        }
    }

    public List<Activity> browse() throws SQLException {
        return list(null);
    }

    public List<Activity> managedBy(long organizerId) throws SQLException {
        return list(organizerId);
    }

    private List<Activity> list(Long organizerId) throws SQLException {
        String join = organizerId == null ? "" : " JOIN club_organizers o ON o.club_id = c.id AND o.organizer_id = ?";
        String sql = """
                SELECT a.id, a.title, a.location, a.description, a.capacity, a.signup_deadline, a.starts_at,
                       c.name AS club_name, c.organizer_id,
                       COALESCE(t.confirmed, 0) AS confirmed, COALESCE(t.waiting, 0) AS waiting,
                       COALESCE(t.checked_in, 0) AS checked_in
                FROM activities a
                JOIN clubs c ON a.club_id = c.id
                """ + join + " " + """
                LEFT JOIN (
                    SELECT activity_id, SUM(status = 'CONFIRMED') AS confirmed,
                           SUM(status = 'WAITLISTED') AS waiting, COUNT(checked_in_at) AS checked_in
                    FROM registrations GROUP BY activity_id
                ) t ON t.activity_id = a.id
                ORDER BY a.starts_at, a.id""";
        try (var connection = database.connect();
             var query = connection.prepareStatement(sql)) {
            if (organizerId != null) {
                query.setLong(1, organizerId);
            }
            try (var rows = query.executeQuery()) {
                var activities = new ArrayList<Activity>();
                while (rows.next()) {
                    activities.add(readActivity(rows));
                }
                return activities;
            }
        }
    }

    public List<Club> clubsManagedBy(long organizerId) throws SQLException {
        try (var connection = database.connect();
             var query = connection.prepareStatement("""
                     SELECT c.id, c.name FROM clubs c
                     JOIN club_organizers o ON o.club_id = c.id AND o.organizer_id = ?
                     ORDER BY c.name
                     """)) {
            query.setLong(1, organizerId);
            try (var rows = query.executeQuery()) {
                var clubs = new ArrayList<Club>();
                while (rows.next()) {
                    clubs.add(new Club(rows.getLong("id"), rows.getString("name")));
                }
                return clubs;
            }
        }
    }

    public List<Club> allClubs() throws SQLException {
        try (var connection = database.connect();
             var query = connection.prepareStatement("SELECT id, name FROM clubs ORDER BY name")) {
            try (var rows = query.executeQuery()) {
                var clubs = new ArrayList<Club>();
                while (rows.next()) {
                    clubs.add(new Club(rows.getLong("id"), rows.getString("name")));
                }
                return clubs;
            }
        }
    }

    public long createClub(Connection connection, String name, long organizerId) throws SQLException {
        try (var insert = connection.prepareStatement("""
                INSERT INTO clubs (name, organizer_id) VALUES (?, ?)
                """, Statement.RETURN_GENERATED_KEYS)) {
            insert.setString(1, name);
            insert.setLong(2, organizerId);
            insert.executeUpdate();
            try (var keys = insert.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
                throw new SQLException("Missing generated club ID");
            }
        }
    }

    public void addOrganizer(Connection connection, long clubId, long organizerId) throws SQLException {
        try (var insert = connection.prepareStatement("""
                INSERT INTO club_organizers (club_id, organizer_id) VALUES (?, ?)
                """)) {
            insert.setLong(1, clubId);
            insert.setLong(2, organizerId);
            insert.executeUpdate();
        }
    }

    public boolean requestAccess(Connection connection, long clubId, long applicantId) throws SQLException {
        try (var insert = connection.prepareStatement("""
                INSERT INTO club_organizer_requests (club_id, applicant_id)
                SELECT id, ? FROM clubs WHERE id = ?
                """)) {
            insert.setLong(1, applicantId);
            insert.setLong(2, clubId);
            return insert.executeUpdate() == 1;
        }
    }

    public List<OrganizerRequest> pendingRequests(long ownerId) throws SQLException {
        try (var connection = database.connect();
             var query = connection.prepareStatement("""
                     SELECT c.id, c.name, u.id AS applicant_id, u.username, u.display_name
                     FROM club_organizer_requests r
                     JOIN clubs c ON c.id = r.club_id
                     JOIN users u ON u.id = r.applicant_id
                     WHERE c.organizer_id = ? AND r.status = 'PENDING'
                     ORDER BY c.name, u.id
                     """)) {
            query.setLong(1, ownerId);
            try (var rows = query.executeQuery()) {
                var requests = new ArrayList<OrganizerRequest>();
                while (rows.next()) {
                    requests.add(new OrganizerRequest(rows.getLong("id"), rows.getString("name"),
                            rows.getLong("applicant_id"), rows.getString("username"), rows.getString("display_name")));
                }
                return requests;
            }
        }
    }

    public boolean reviewRequest(long ownerId, long clubId, long applicantId, boolean approve) throws SQLException {
        // 仅原负责人可审核。条件更新保证同一份申请只处理一次，授权与审核一起提交。
        try (var connection = database.connect();
             var update = connection.prepareStatement("""
                     UPDATE club_organizer_requests r JOIN clubs c ON c.id = r.club_id
                     SET r.status = ?
                     WHERE r.club_id = ? AND r.applicant_id = ?
                       AND c.organizer_id = ? AND r.status = 'PENDING'
                     """)) {
            update.setString(1, approve ? "APPROVED" : "REJECTED");
            update.setLong(2, clubId);
            update.setLong(3, applicantId);
            update.setLong(4, ownerId);
            connection.setAutoCommit(false);
            try {
                boolean reviewed = update.executeUpdate() == 1;
                if (reviewed && approve) {
                    addOrganizer(connection, clubId, applicantId);
                }
                connection.commit();
                return reviewed;
            } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                throw exception;
            }
        }
    }

    public Optional<Long> publish(long organizerId, NewActivity activity) throws SQLException {
        try (var connection = database.connect();
             var insert = connection.prepareStatement("""
                     INSERT INTO activities (club_id, title, location, description, capacity, signup_deadline, starts_at)
                     SELECT c.id, ?, ?, ?, ?, ?, ? FROM clubs c
                     JOIN club_organizers o ON o.club_id = c.id AND o.organizer_id = ?
                     WHERE c.id = ?
                     """, Statement.RETURN_GENERATED_KEYS)) {
            insert.setString(1, activity.title());
            insert.setString(2, activity.location());
            insert.setString(3, activity.description());
            insert.setInt(4, activity.capacity());
            insert.setObject(5, activity.deadline());
            insert.setObject(6, activity.start());
            insert.setLong(7, organizerId);
            insert.setLong(8, activity.clubId());
            if (insert.executeUpdate() == 0) {
                return Optional.empty();
            }
            try (var keys = insert.getGeneratedKeys()) {
                if (keys.next()) {
                    return Optional.of(keys.getLong(1));
                }
                throw new SQLException("Missing generated activity ID");
            }
        }
    }

    public Optional<LockedActivity> lock(Connection connection, long activityId) throws SQLException {
        try (var query = connection.prepareStatement("""
                SELECT a.club_id, a.capacity, a.signup_deadline, a.starts_at
                FROM activities a
                WHERE a.id = ? FOR UPDATE OF a
                """)) {
            query.setLong(1, activityId);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) {
                    return Optional.empty();
                }
                return Optional.of(new LockedActivity(rows.getLong("club_id"),
                        rows.getInt("capacity"),
                        rows.getObject("signup_deadline", LocalDateTime.class),
                        rows.getObject("starts_at", LocalDateTime.class)));
            }
        }
    }

    private static Activity readActivity(ResultSet rows) throws SQLException {
        return new Activity(rows.getLong("id"), rows.getLong("organizer_id"), rows.getString("club_name"),
                rows.getString("title"), rows.getString("location"), rows.getString("description"),
                rows.getInt("capacity"), rows.getObject("signup_deadline", LocalDateTime.class),
                rows.getObject("starts_at", LocalDateTime.class), rows.getInt("confirmed"),
                rows.getInt("waiting"), rows.getInt("checked_in"));
    }
}
