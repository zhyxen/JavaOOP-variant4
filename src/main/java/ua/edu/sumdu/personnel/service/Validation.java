package ua.edu.sumdu.personnel.service;

import ua.edu.sumdu.personnel.model.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public final class Validation {
    private Validation() { }
    public static void department(Department d) {
        if (d == null) fail("Не вказано підрозділ.");
        if (d.id() < 0) fail("Ідентифікатор підрозділу не може бути від’ємним.");
        text(d.name(), "Назва підрозділу", 120, true);
        text(d.location(), "Розташування", 160, false);
    }
    public static void employee(Employee e) {
        if (e == null) fail("Не вказано працівника.");
        if (e.id() < 0) fail("Ідентифікатор працівника не може бути від’ємним.");
        text(e.lastName(), "Прізвище", 80, true); text(e.firstName(), "Ім’я", 80, true);
        text(e.middleName(), "По батькові", 80, false); text(e.position(), "Посада", 120, true);
        if (e.salary() == null || e.salary().signum() < 0 || e.salary().compareTo(new BigDecimal("999999999999.99")) > 0)
            fail("Зарплата має бути від 0 до 999999999999,99 грн.");
        if (e.salary().stripTrailingZeros().scale() > 2) fail("Зарплата може містити не більше двох знаків після коми.");
        if (e.hireDate() == null || e.hireDate().isAfter(LocalDate.now()) || e.hireDate().isBefore(LocalDate.of(1900,1,1)))
            fail("Дата прийняття має бути від 01.01.1900 до сьогодні.");
        if (e.departmentId() <= 0) fail("Виберіть підрозділ.");
        if (e.managerId() != null && (e.managerId() <= 0 || e.managerId() == e.id()))
            fail("Працівник не може керувати сам собою; ідентифікатор керівника має бути додатним.");
    }
    private static void text(String value, String name, int max, boolean required) {
        if (value == null || (required && value.isBlank())) fail("Заповніть поле «" + name + "».");
        if (value.codePointCount(0, value.length()) > max) fail("Поле «" + name + "» має містити не більше " + max + " символів.");
        if (value.indexOf('\0') >= 0) fail("Поле «" + name + "» містить недопустимий символ.");
    }
    public static void snapshot(Snapshot snapshot) {
        if (snapshot == null || snapshot.schemaVersion() != 1) fail("Підтримується лише JSON формату schemaVersion = 1.");
        if (snapshot.exportedAt() == null || snapshot.departments() == null || snapshot.employees() == null)
            fail("JSON має містити exportedAt, departments та employees.");
        if (snapshot.departments().size() > 10000 || snapshot.employees().size() > 100000)
            fail("Файл перевищує ліміт: 10 000 підрозділів або 100 000 працівників.");
        Set<Long> departments = new HashSet<>(), employees = new HashSet<>();
        Set<String> names = new HashSet<>();
        for (Department d : snapshot.departments()) {
            department(d);
            if (d.id() <= 0 || d.id() == Long.MAX_VALUE || !departments.add(d.id())) fail("Ідентифікатори підрозділів мають бути унікальними додатними числами, меншими за Long.MAX_VALUE.");
            if (!names.add(d.name().strip().toLowerCase(Locale.ROOT))) fail("Назви підрозділів у JSON повторюються.");
        }
        Map<Long, Long> managers = new HashMap<>();
        for (Employee e : snapshot.employees()) {
            employee(e);
            if (e.id() <= 0 || e.id() == Long.MAX_VALUE || !employees.add(e.id())) fail("Ідентифікатори працівників мають бути унікальними додатними числами, меншими за Long.MAX_VALUE.");
            if (!departments.contains(e.departmentId())) fail("JSON не містить підрозділу працівника «" + e.fullName() + "».");
            if (e.managerId() != null) managers.put(e.id(), e.managerId());
        }
        for (Long manager : managers.values()) if (!employees.contains(manager)) fail("JSON містить посилання на відсутнього керівника.");
        // Linear traversal with a completed set; a long chain does not recurse or overflow the stack.
        Set<Long> complete = new HashSet<>();
        for (Long id : employees) {
            Set<Long> path = new HashSet<>();
            Long current = id;
            while (current != null && !complete.contains(current)) {
                if (!path.add(current)) fail("Ієрархія керівників у JSON містить цикл.");
                current = managers.get(current);
            }
            complete.addAll(path);
        }
    }
    public static void managerChain(Employee candidate, List<Employee> currentEmployees) {
        Map<Long, Long> managers = new HashMap<>();
        Set<Long> ids = new HashSet<>();
        for (Employee e : currentEmployees) { ids.add(e.id()); if (e.managerId() != null) managers.put(e.id(), e.managerId()); }
        if (candidate.managerId() != null && !ids.contains(candidate.managerId())) fail("Керівника вже видалено. Оновіть дані.");
        Set<Long> visited = new HashSet<>();
        Long next = candidate.managerId();
        while (next != null) {
            if (next == candidate.id() || !visited.add(next)) fail("Вибір керівника створює цикл підпорядкування.");
            next = managers.get(next);
        }
    }
    private static void fail(String message) { throw new IllegalArgumentException(message); }
}
