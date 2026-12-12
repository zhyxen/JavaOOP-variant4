package ua.edu.sumdu.personnel.model;

import java.math.BigDecimal;

public record DepartmentSummary(Department department, long employeeCount,
                                BigDecimal payroll, BigDecimal sharePercent) { }
