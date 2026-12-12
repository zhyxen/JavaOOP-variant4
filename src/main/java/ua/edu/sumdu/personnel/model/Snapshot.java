package ua.edu.sumdu.personnel.model;

import java.time.Instant;
import java.util.List;

/** Self-contained, versioned JSON contract, shared by export and import. */
public record Snapshot(int schemaVersion, Instant exportedAt,
                       List<Department> departments, List<Employee> employees) {
    public Snapshot {
        if (departments != null) departments = List.copyOf(departments);
        if (employees != null) employees = List.copyOf(employees);
    }
}
