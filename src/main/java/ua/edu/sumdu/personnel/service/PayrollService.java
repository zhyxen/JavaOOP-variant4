package ua.edu.sumdu.personnel.service;

import ua.edu.sumdu.personnel.model.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

public final class PayrollService {
    private PayrollService() { }
    public static BigDecimal total(Snapshot snapshot) {
        return snapshot.employees().stream().map(Employee::salary).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);
    }
    public static List<DepartmentSummary> summarize(Snapshot snapshot) {
        Map<Long, Long> counts = new HashMap<>();
        Map<Long, BigDecimal> sums = new HashMap<>();
        for (Employee e : snapshot.employees()) {
            counts.merge(e.departmentId(), 1L, Long::sum);
            sums.merge(e.departmentId(), e.salary(), BigDecimal::add);
        }
        BigDecimal total = total(snapshot);
        List<DepartmentSummary> result = new ArrayList<>();
        for (Department d : snapshot.departments()) {
            BigDecimal sum = sums.getOrDefault(d.id(), BigDecimal.ZERO).setScale(2);
            BigDecimal share = total.signum() == 0 ? new BigDecimal("0.00")
                    : sum.multiply(new BigDecimal("100")).divide(total, 2, RoundingMode.HALF_UP);
            result.add(new DepartmentSummary(d, counts.getOrDefault(d.id(), 0L), sum, share));
        }
        return List.copyOf(result);
    }
}
