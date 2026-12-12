package ua.edu.sumdu.personnel.db;

import org.junit.jupiter.api.*;
import ua.edu.sumdu.personnel.model.*;
import ua.edu.sumdu.personnel.service.*;
import java.math.BigDecimal;
import java.nio.file.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Uses a newly generated schema per test, never the public demo tables. */
class PostgresIntegrationTest {
    private String schema;
    private ConnectionFactory connections;
    private JdbcPersonnelRepository repository;
    private PersonnelService service;
    private Connection base() throws SQLException {
        return DriverManager.getConnection(System.getenv("PERSONNEL_TEST_URL"),System.getenv("PERSONNEL_TEST_USER"),System.getenv("PERSONNEL_TEST_PASSWORD"));
    }
    @BeforeEach void setup() throws Exception {
        Assumptions.assumeTrue(System.getenv("PERSONNEL_TEST_URL") != null,"Set PERSONNEL_TEST_URL to run PostgreSQL integration tests.");
        schema = "test_personnel_" + UUID.randomUUID().toString().replace("-","");
        try (Connection c = base(); Statement s = c.createStatement()) { s.execute("CREATE SCHEMA " + schema); }
        connections = () -> {
            Connection c = base();
            try (Statement statement = c.createStatement()) { statement.execute("SET search_path TO " + schema); }
            return c;
        };
        try (Connection c = connections.open(); Statement s = c.createStatement()) {
            for (String sql : Files.readString(Path.of("database/01-schema.sql")).split(";")) if (!sql.isBlank()) s.execute(sql);
        }
        repository = new JdbcPersonnelRepository(connections); service = new PersonnelService(repository);
    }
    @AfterEach void cleanup() throws Exception {
        if (schema != null && schema.matches("test_personnel_[a-f0-9]{32}"))
            try (Connection c = base(); Statement statement = c.createStatement()) { statement.execute("DROP SCHEMA " + schema + " CASCADE"); }
    }
    private long department(String name) throws SQLException { return service.saveDepartment(new Department(0,name,"Суми")); }
    private long employee(long department, Long manager, String salary) throws SQLException {
        return service.saveEmployee(new Employee(0,"Тест","Олена","","Інженер",new BigDecimal(salary),LocalDate.of(2021,2,3),department,manager));
    }
    @Test void fullCrudWithPreparedStatementsAndManagerDeletion() throws Exception {
        long a = department("Розробка"); long b = department("Підтримка");
        String unusual = "O'Brien'; DROP TABLE employees; --";
        long special = department(unusual); assertEquals(3,service.load().departments().size());
        long manager = employee(a,null,"30000.10"), worker = employee(a,manager,"20000.20");
        Employee old = service.load().employees().stream().filter(e -> e.id() == worker).findFirst().orElseThrow();
        service.saveEmployee(new Employee(old.id(),old.lastName(),"Ірина",old.middleName(),old.position(),new BigDecimal("25000.55"),old.hireDate(),b,manager));
        Employee updated = service.load().employees().stream().filter(e -> e.id() == worker).findFirst().orElseThrow();
        assertEquals(b,updated.departmentId()); assertEquals(new BigDecimal("25000.55"),updated.salary());
        service.deleteEmployee(manager); assertNull(service.load().employees().getFirst().managerId());
        service.saveDepartment(new Department(special,unusual,"Новий офіс"));
        assertEquals("Новий офіс",service.load().departments().stream().filter(d -> d.id() == special).findFirst().orElseThrow().location());
        service.deleteEmployee(worker); service.deleteDepartment(a); service.deleteDepartment(b); service.deleteDepartment(special);
        assertTrue(service.load().departments().isEmpty());
    }
    @Test void departmentDeletionIsRestrictedAndMissingRowsAreReported() throws Exception {
        long department = department("Зайнятий"); employee(department,null,"0.00");
        assertEquals("23503",assertThrows(SQLException.class,() -> service.deleteDepartment(department)).getSQLState());
        assertEquals("P0002",assertThrows(SQLException.class,() -> service.deleteEmployee(99999)).getSQLState());
    }
    @Test void bulkTransferPreservesSalariesAndManagers() throws Exception {
        long a = department("А"), b = department("Б");
        long manager = employee(a,null,"100.10"); employee(a,manager,"200.20"); employee(b,null,"300.30");
        var before = service.load();
        assertEquals(2,service.transferAll(a,b));
        var after = service.load();
        assertEquals(0,PayrollService.summarize(after).stream().filter(d -> d.department().id() == a).findFirst().orElseThrow().employeeCount());
        assertEquals(3,after.employees().stream().filter(e -> e.departmentId() == b).count());
        assertEquals(PayrollService.total(before),PayrollService.total(after));
        assertEquals(1,after.employees().stream().filter(e -> Objects.equals(e.managerId(),manager)).count());
    }
    @Test void badTransferChangesNothing() throws Exception {
        long a = department("А"); employee(a,null,"10.00");
        assertThrows(SQLException.class,() -> service.transferAll(a,987654));
        assertThrows(IllegalArgumentException.class,() -> service.transferAll(a,a));
        assertEquals(a,service.load().employees().getFirst().departmentId());
    }
    @Test void importRoundTripUpdatesIdsPreservesUnrelatedRowsAndAdvancesSequences() throws Exception {
        long old = department("Існуючий"); employee(old,null,"10.00");
        Snapshot imported = new Snapshot(1,Instant.now(),List.of(new Department(100,"Новий","Київ")),List.of(
                new Employee(201,"Підлеглий","Іван","","Фахівець",new BigDecimal("0.10"),LocalDate.of(2020,1,1),100,202L),
                new Employee(202,"Керівник","Ірина","","Керівник",new BigDecimal("0.20"),LocalDate.of(2020,1,1),100,null)));
        service.importSnapshot(imported); service.importSnapshot(imported);
        var all = service.load(); assertEquals(2,all.departments().size()); assertEquals(3,all.employees().size());
        assertEquals(202L,all.employees().stream().filter(e -> e.id() == 201).findFirst().orElseThrow().managerId());
        assertTrue(department("Наступний") > 100); assertTrue(employee(100,null,"1.00") > 202);
    }
    @Test void databaseFailureRollsBackWholeImport() throws Exception {
        department("Зайнята назва");
        Snapshot incoming = new Snapshot(1,Instant.now(),List.of(new Department(100,"Доданий першим",""),new Department(101,"Зайнята назва","")),List.of());
        assertThrows(SQLException.class,() -> service.importSnapshot(incoming));
        assertEquals(1,service.load().departments().size());
        assertTrue(service.load().departments().stream().noneMatch(d -> d.id() == 100));
    }
    @Test void invalidSnapshotIsRejectedBeforeDatabaseWrites() throws Exception {
        Snapshot incoming = new Snapshot(1,Instant.now(),List.of(new Department(100,"Відділ","")),List.of(new Employee(200,"Тест","Олена","","Посада",new BigDecimal("1.001"),LocalDate.now(),100,null)));
        assertThrows(IllegalArgumentException.class,() -> service.importSnapshot(incoming));
        assertTrue(service.load().departments().isEmpty());
    }
}
