package ua.edu.sumdu.personnel.db;

import ua.edu.sumdu.personnel.model.*;
import java.sql.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** JDBC-only persistence. All resources are closed with try-with-resources. */
public final class JdbcPersonnelRepository implements PersonnelRepository {
    private final ConnectionFactory connections;
    public JdbcPersonnelRepository(ConnectionFactory connections) { this.connections = connections; }

    @Override public Snapshot load() throws SQLException {
        try (Connection c = connections.open()) {
            c.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            c.setReadOnly(true);
            c.setAutoCommit(false);
            try {
                List<Department> departments = new ArrayList<>();
                try (PreparedStatement ps = c.prepareStatement("SELECT id,name,location FROM departments ORDER BY lower(name),id");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) departments.add(new Department(rs.getLong("id"), rs.getString("name"), rs.getString("location")));
                }
                List<Employee> employees = new ArrayList<>();
                try (PreparedStatement ps = c.prepareStatement("SELECT * FROM employees ORDER BY lower(last_name),lower(first_name),id");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) employees.add(new Employee(rs.getLong("id"), rs.getString("last_name"),
                            rs.getString("first_name"), rs.getString("middle_name"), rs.getString("position"),
                            rs.getBigDecimal("salary"), rs.getDate("hire_date").toLocalDate(),
                            rs.getLong("department_id"), (Long) rs.getObject("manager_id")));
                }
                c.commit();
                return new Snapshot(1, Instant.now(), departments, employees);
            } catch (SQLException e) { rollback(c, e); throw e; }
        }
    }

    @Override public long saveDepartment(Department d) throws SQLException {
        String sql = d.id() == 0 ? "INSERT INTO departments(name,location) VALUES (?,?) RETURNING id"
                : "UPDATE departments SET name=?,location=? WHERE id=? RETURNING id";
        try (Connection c = connections.open(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, d.name()); ps.setString(2, d.location());
            if (d.id() != 0) ps.setLong(3, d.id());
            try (ResultSet rs = ps.executeQuery()) { return requiredId(rs); }
        }
    }
    @Override public void deleteDepartment(long id) throws SQLException { delete("DELETE FROM departments WHERE id=?", id); }
    @Override public void deleteEmployee(long id) throws SQLException { delete("DELETE FROM employees WHERE id=?", id); }
    private void delete(String sql, long id) throws SQLException {
        try (Connection c = connections.open(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, id);
            if (ps.executeUpdate() != 1) throw new SQLException("Запис уже видалено. Оновіть дані.", "P0002");
        }
    }

    @Override public long saveEmployee(Employee e) throws SQLException {
        String sql = e.id() == 0
                ? "INSERT INTO employees(last_name,first_name,middle_name,position,salary,hire_date,department_id,manager_id) VALUES (?,?,?,?,?,?,?,?) RETURNING id"
                : "UPDATE employees SET last_name=?,first_name=?,middle_name=?,position=?,salary=?,hire_date=?,department_id=?,manager_id=? WHERE id=? RETURNING id";
        try (Connection c = connections.open(); PreparedStatement ps = c.prepareStatement(sql)) {
            bindEmployee(ps, e);
            if (e.id() != 0) ps.setLong(9, e.id());
            try (ResultSet rs = ps.executeQuery()) { return requiredId(rs); }
        }
    }
    private static void bindEmployee(PreparedStatement ps, Employee e) throws SQLException {
        ps.setString(1, e.lastName()); ps.setString(2, e.firstName()); ps.setString(3, e.middleName());
        ps.setString(4, e.position()); ps.setBigDecimal(5, e.salary()); ps.setDate(6, Date.valueOf(e.hireDate()));
        ps.setLong(7, e.departmentId());
        if (e.managerId() == null) ps.setNull(8, Types.BIGINT); else ps.setLong(8, e.managerId());
    }
    private static long requiredId(ResultSet rs) throws SQLException {
        if (!rs.next()) throw new SQLException("Запис уже видалено. Оновіть дані.", "P0002");
        return rs.getLong(1);
    }

    @Override public int transferAll(long sourceId, long targetId) throws SQLException {
        if (sourceId == targetId) throw new IllegalArgumentException("Виберіть інший цільовий підрозділ.");
        try (Connection c = connections.open()) {
            c.setAutoCommit(false);
            try {
                // Lock both departments in the same order to avoid deadlocks between transfers.
                try (PreparedStatement ps = c.prepareStatement("SELECT id FROM departments WHERE id IN (?,?) ORDER BY id FOR UPDATE")) {
                    ps.setLong(1, sourceId); ps.setLong(2, targetId);
                    try (ResultSet rs = ps.executeQuery()) {
                        int count = 0; while (rs.next()) count++;
                        if (count != 2) throw new SQLException("Один із підрозділів уже видалено.", "P0002");
                    }
                }
                int changed;
                try (PreparedStatement ps = c.prepareStatement("UPDATE employees SET department_id=? WHERE department_id=?")) {
                    ps.setLong(1, targetId); ps.setLong(2, sourceId); changed = ps.executeUpdate();
                }
                c.commit(); return changed;
            } catch (SQLException e) { rollback(c, e); throw e; }
        }
    }

    /** Merge by stable IDs; unrelated existing rows are deliberately preserved. */
    @Override public void merge(Snapshot snapshot) throws SQLException {
        try (Connection c = connections.open()) {
            c.setAutoCommit(false);
            try {
                try (PreparedStatement lock = c.prepareStatement("LOCK TABLE departments,employees IN SHARE ROW EXCLUSIVE MODE")) { lock.execute(); }
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO departments(id,name,location) VALUES (?,?,?) ON CONFLICT(id) DO UPDATE SET name=EXCLUDED.name,location=EXCLUDED.location")) {
                    for (Department d : snapshot.departments()) {
                        ps.setLong(1, d.id()); ps.setString(2, d.name()); ps.setString(3, d.location()); ps.addBatch();
                    }
                    ps.executeBatch();
                }
                // Managers are set in a second pass so JSON order cannot break foreign keys.
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO employees(last_name,first_name,middle_name,position,salary,hire_date,department_id,manager_id,id) VALUES (?,?,?,?,?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET last_name=EXCLUDED.last_name,first_name=EXCLUDED.first_name,middle_name=EXCLUDED.middle_name,position=EXCLUDED.position,salary=EXCLUDED.salary,hire_date=EXCLUDED.hire_date,department_id=EXCLUDED.department_id,manager_id=NULL")) {
                    for (Employee e : snapshot.employees()) { bindEmployee(ps, e); ps.setNull(8, Types.BIGINT); ps.setLong(9, e.id()); ps.addBatch(); }
                    ps.executeBatch();
                }
                try (PreparedStatement ps = c.prepareStatement("UPDATE employees SET manager_id=? WHERE id=?")) {
                    for (Employee e : snapshot.employees()) {
                        if (e.managerId() != null) { ps.setLong(1, e.managerId()); ps.setLong(2, e.id()); ps.addBatch(); }
                    }
                    ps.executeBatch();
                }
                for (String table : List.of("departments", "employees")) {
                    // Only fixed internal table names are concatenated; no user input enters SQL.
                    try (PreparedStatement ps = c.prepareStatement("SELECT setval(pg_get_serial_sequence('" + table + "','id'),COALESCE((SELECT max(id) FROM " + table + "),1),(SELECT count(*)>0 FROM " + table + "))")) { ps.execute(); }
                }
                c.commit();
            } catch (SQLException e) { rollback(c, e); throw e; }
        }
    }
    private static void rollback(Connection c, SQLException original) {
        try { c.rollback(); } catch (SQLException rollbackFailure) { original.addSuppressed(rollbackFailure); }
    }
}
