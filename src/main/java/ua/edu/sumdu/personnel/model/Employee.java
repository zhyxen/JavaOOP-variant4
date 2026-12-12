package ua.edu.sumdu.personnel.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public record Employee(long id, String lastName, String firstName, String middleName,
                       String position, BigDecimal salary, LocalDate hireDate,
                       long departmentId, Long managerId) {
    public String fullName() {
        return Stream.of(lastName, firstName, middleName).filter(s -> s != null && !s.isBlank())
                .collect(Collectors.joining(" "));
    }
    @Override public String toString() { return fullName(); }
}
