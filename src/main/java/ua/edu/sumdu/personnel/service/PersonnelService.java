package ua.edu.sumdu.personnel.service;

import ua.edu.sumdu.personnel.db.PersonnelRepository;
import ua.edu.sumdu.personnel.model.*;
import java.sql.SQLException;

public final class PersonnelService {
    private final PersonnelRepository repository;
    public PersonnelService(PersonnelRepository repository) { this.repository = repository; }
    public Snapshot load() throws SQLException { return repository.load(); }
    public long saveDepartment(Department d) throws SQLException { Validation.department(d); return repository.saveDepartment(d); }
    public long saveEmployee(Employee e) throws SQLException {
        Validation.employee(e);
        Validation.managerChain(e, repository.load().employees());
        return repository.saveEmployee(e);
    }
    public void deleteDepartment(long id) throws SQLException { repository.deleteDepartment(id); }
    public void deleteEmployee(long id) throws SQLException { repository.deleteEmployee(id); }
    public int transferAll(long source, long target) throws SQLException {
        if (source <= 0 || target <= 0 || source == target) throw new IllegalArgumentException("Виберіть два різні підрозділи.");
        return repository.transferAll(source, target);
    }
    public void importSnapshot(Snapshot snapshot) throws SQLException { Validation.snapshot(snapshot); repository.merge(snapshot); }
}
