package ua.edu.sumdu.personnel.service;

import org.junit.jupiter.api.Test;
import ua.edu.sumdu.personnel.model.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ValidationTest {
    private final Department department = new Department(1,"Відділ","Суми");
    private Employee employee(long id, Long manager, String amount, LocalDate date) {
        return new Employee(id,"Тест","Олена","","Інженер",new BigDecimal(amount),date,1,manager);
    }
    private Employee employee(long id, Long manager) { return employee(id,manager,"100.00",LocalDate.of(2021,1,1)); }
    @Test void salaryRejectsNegativeAndFractionalKopecks() {
        assertThrows(IllegalArgumentException.class,() -> Validation.employee(employee(0,null,"-1",LocalDate.now())));
        assertThrows(IllegalArgumentException.class,() -> Validation.employee(employee(0,null,"1.001",LocalDate.now())));
        assertDoesNotThrow(() -> Validation.employee(employee(0,null,"0",LocalDate.now())));
    }
    @Test void futureDateAndEmptyNameAreRejected() {
        assertThrows(IllegalArgumentException.class,() -> Validation.employee(employee(0,null,"1",LocalDate.now().plusDays(1))));
        assertThrows(IllegalArgumentException.class,() -> Validation.department(new Department(0,"  ","")));
    }
    @Test void repeatedIdsAndBrokenReferencesAreRejected() {
        assertThrows(IllegalArgumentException.class,() -> Validation.snapshot(new Snapshot(1,Instant.now(),List.of(department,department),List.of())));
        assertThrows(IllegalArgumentException.class,() -> Validation.snapshot(new Snapshot(1,Instant.now(),List.of(),List.of(employee(1,null)))));
        assertThrows(IllegalArgumentException.class,() -> Validation.snapshot(new Snapshot(1,Instant.now(),List.of(department),List.of(employee(1,99L)))));
    }
    @Test void cyclicManagementIsRejectedInImportAndEdit() {
        assertThrows(IllegalArgumentException.class,() -> Validation.snapshot(new Snapshot(1,Instant.now(),List.of(department),List.of(employee(1,2L),employee(2,1L)))));
        assertThrows(IllegalArgumentException.class,() -> Validation.managerChain(employee(1,2L),List.of(employee(1,null),employee(2,1L))));
    }
    @Test void validSnapshotAllowsManagerAppearingAfterEmployee() {
        assertDoesNotThrow(() -> Validation.snapshot(new Snapshot(1,Instant.now(),List.of(department),List.of(employee(2,1L),employee(1,null)))));
    }
}
