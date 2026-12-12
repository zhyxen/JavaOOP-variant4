package ua.edu.sumdu.personnel.db;

import ua.edu.sumdu.personnel.model.*;
import java.sql.SQLException;

public interface PersonnelRepository {
    Snapshot load() throws SQLException;
    long saveDepartment(Department department) throws SQLException;
    void deleteDepartment(long id) throws SQLException;
    long saveEmployee(Employee employee) throws SQLException;
    void deleteEmployee(long id) throws SQLException;
    int transferAll(long sourceId, long targetId) throws SQLException;
    void merge(Snapshot snapshot) throws SQLException;
}
