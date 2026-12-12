package ua.edu.sumdu.personnel.service;

import org.junit.jupiter.api.Test;
import ua.edu.sumdu.personnel.model.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class PayrollServiceTest {
    private Employee employee(long id, long department, String salary) {
        return new Employee(id,"Тест","Ім’я","","Посада",new BigDecimal(salary),LocalDate.of(2020,1,1),department,null);
    }
    @Test void exactMoneyCountsAndSharesIncludeEmptyDepartment() {
        Snapshot snapshot = new Snapshot(1,Instant.now(),List.of(new Department(1,"А",""),new Department(2,"Б",""),new Department(3,"В","")),
                List.of(employee(1,1,"0.10"),employee(2,1,"0.20"),employee(3,2,"0.70")));
        var summaries = PayrollService.summarize(snapshot);
        assertEquals(new BigDecimal("1.00"),PayrollService.total(snapshot));
        assertEquals(2,summaries.getFirst().employeeCount());
        assertEquals(new BigDecimal("0.30"),summaries.getFirst().payroll());
        assertEquals(new BigDecimal("30.00"),summaries.getFirst().sharePercent());
        assertEquals(new BigDecimal("70.00"),summaries.get(1).sharePercent());
        assertEquals(new BigDecimal("0.00"),summaries.get(2).sharePercent());
        assertEquals(0,summaries.get(2).employeeCount());
    }
    @Test void zeroPayrollDoesNotDivideByZero() {
        Snapshot snapshot = new Snapshot(1,Instant.now(),List.of(new Department(1,"А","")),List.of(employee(1,1,"0.00")));
        assertEquals(new BigDecimal("0.00"),PayrollService.summarize(snapshot).getFirst().sharePercent());
    }
    @Test void emptyDatabaseHasZeroTotal() {
        Snapshot snapshot = new Snapshot(1,Instant.now(),List.of(),List.of());
        assertEquals(new BigDecimal("0.00"),PayrollService.total(snapshot));
        assertTrue(PayrollService.summarize(snapshot).isEmpty());
    }
}
