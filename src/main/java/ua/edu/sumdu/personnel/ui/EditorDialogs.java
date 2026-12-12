package ua.edu.sumdu.personnel.ui;

import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Window;
import javafx.util.StringConverter;
import ua.edu.sumdu.personnel.model.*;
import ua.edu.sumdu.personnel.service.Validation;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.ResolverStyle;
import java.util.*;

/** Forms validate before closing, so invalid input is not lost. */
public final class EditorDialogs {
    private EditorDialogs() { }
    private static final ButtonType SAVE = new ButtonType("Зберегти", ButtonBar.ButtonData.OK_DONE);
    private static final ButtonType CANCEL = new ButtonType("Скасувати", ButtonBar.ButtonData.CANCEL_CLOSE);
    private static final DateTimeFormatter DATE = new DateTimeFormatterBuilder().appendPattern("dd.MM.uuuu").toFormatter().withResolverStyle(ResolverStyle.STRICT);

    public static Dialog<Department> department(Window owner, Department existing) {
        Dialog<Department> dialog = base(owner, existing == null ? "Новий підрозділ" : "Редагування підрозділу");
        TextField name = new TextField(existing == null ? "" : existing.name());
        TextField location = new TextField(existing == null ? "" : existing.location());
        name.setId("department-name"); location.setId("department-location");
        Label error = errorLabel();
        GridPane grid = grid();
        row(grid, 0, "Назва *", name); row(grid, 1, "Розташування", location);
        grid.add(error, 0, 2, 2, 1);
        dialog.getDialogPane().setContent(grid);
        Department[] result = new Department[1];
        dialog.getDialogPane().lookupButton(SAVE).addEventFilter(ActionEvent.ACTION, event -> {
            try {
                result[0] = new Department(existing == null ? 0 : existing.id(), name.getText().strip(), location.getText().strip());
                Validation.department(result[0]);
            } catch (IllegalArgumentException e) { error.setText(e.getMessage()); event.consume(); }
        });
        dialog.setResultConverter(button -> button == SAVE ? result[0] : null);
        dialog.setOnShown(event -> name.requestFocus());
        return dialog;
    }

    public static Dialog<Employee> employee(Window owner, Employee existing, Snapshot snapshot, long defaultDepartment) {
        Dialog<Employee> dialog = base(owner, existing == null ? "Новий працівник" : "Редагування працівника");
        TextField last = new TextField(existing == null ? "" : existing.lastName());
        TextField first = new TextField(existing == null ? "" : existing.firstName());
        TextField middle = new TextField(existing == null ? "" : existing.middleName());
        TextField position = new TextField(existing == null ? "" : existing.position());
        TextField salary = new TextField(existing == null ? "" : existing.salary().toPlainString().replace('.', ','));
        DatePicker date = new DatePicker(existing == null ? LocalDate.now() : existing.hireDate());
        date.setConverter(new StringConverter<>() {
            @Override public String toString(LocalDate value) { return value == null ? "" : DATE.format(value); }
            @Override public LocalDate fromString(String text) { return text == null || text.isBlank() ? null : LocalDate.parse(text.strip(), DATE); }
        });
        date.setPromptText("дд.мм.рррр");
        ComboBox<Department> department = new ComboBox<>();
        department.getItems().setAll(snapshot.departments());
        long departmentId = existing == null ? defaultDepartment : existing.departmentId();
        snapshot.departments().stream().filter(d -> d.id() == departmentId).findFirst().ifPresent(department::setValue);
        ComboBox<Employee> manager = new ComboBox<>();
        manager.getItems().add(null);
        snapshot.employees().stream().filter(e -> existing == null || e.id() != existing.id()).forEach(manager.getItems()::add);
        manager.setConverter(new StringConverter<>() {
            @Override public String toString(Employee value) { return value == null ? "Без керівника" : value.fullName() + " · №" + value.id(); }
            @Override public Employee fromString(String value) { return null; }
        });
        if (existing != null && existing.managerId() != null)
            snapshot.employees().stream().filter(e -> e.id() == existing.managerId()).findFirst().ifPresent(manager::setValue);
        manager.setPromptText("Без керівника");
        Node[] controls = {last, first, middle, position, salary, date, department, manager};
        String[] names = {"Прізвище *", "Ім’я *", "По батькові", "Посада *", "Зарплата, грн *", "Дата прийняття *", "Підрозділ *", "Керівник"};
        String[] ids = {"employee-last", "employee-first", "employee-middle", "employee-position", "employee-salary", "employee-date", "employee-department", "employee-manager"};
        GridPane grid = grid();
        for (int i=0; i<controls.length; i++) { controls[i].setId(ids[i]); row(grid, i, names[i], controls[i]); }
        Label error = errorLabel(); grid.add(error, 0, 8, 2, 1);
        dialog.getDialogPane().setContent(grid);
        Employee[] result = new Employee[1];
        dialog.getDialogPane().lookupButton(SAVE).addEventFilter(ActionEvent.ACTION, event -> {
            try {
                LocalDate parsedDate;
                try { parsedDate = date.getConverter().fromString(date.getEditor().getText()); }
                catch (RuntimeException e) { throw new IllegalArgumentException("Введіть коректну дату у форматі дд.мм.рррр."); }
                BigDecimal parsedSalary;
                try { parsedSalary = new BigDecimal(salary.getText().strip().replace(',', '.')); }
                catch (NumberFormatException e) { throw new IllegalArgumentException("Введіть зарплату числом, наприклад 25000,50."); }
                result[0] = new Employee(existing == null ? 0 : existing.id(), last.getText().strip(), first.getText().strip(),
                        middle.getText().strip(), position.getText().strip(), parsedSalary, parsedDate,
                        department.getValue() == null ? 0 : department.getValue().id(),
                        manager.getValue() == null ? null : manager.getValue().id());
                Validation.employee(result[0]); Validation.managerChain(result[0], snapshot.employees());
            } catch (IllegalArgumentException e) { error.setText(e.getMessage()); event.consume(); }
        });
        dialog.setResultConverter(button -> button == SAVE ? result[0] : null);
        dialog.setOnShown(event -> last.requestFocus());
        return dialog;
    }

    public static Optional<Department> transfer(Window owner, DepartmentSummary source, List<Department> departments) {
        Dialog<Department> dialog = base(owner, "Переведення всіх працівників");
        dialog.getDialogPane().getButtonTypes().setAll(new ButtonType("Перевести", ButtonBar.ButtonData.OK_DONE), CANCEL);
        ButtonType transfer = dialog.getDialogPane().getButtonTypes().getFirst();
        ComboBox<Department> target = new ComboBox<>();
        departments.stream().filter(d -> d.id() != source.department().id()).forEach(target.getItems()::add);
        target.setMaxWidth(Double.MAX_VALUE); target.setId("transfer-target");
        Label explanation = new Label("З підрозділу «" + source.department().name() + "» буде переведено всіх його працівників.\nПочаткова кількість: " + source.employeeCount() + ". Зарплати та керівники збережуться.");
        explanation.setWrapText(true);
        Label targetLabel = new Label("Цільовий підрозділ"); targetLabel.setLabelFor(target);
        VBox content = new VBox(14, explanation, targetLabel, target); content.setPrefWidth(480);
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().lookupButton(transfer).disableProperty().bind(target.valueProperty().isNull());
        dialog.setResultConverter(button -> button == transfer ? target.getValue() : null);
        return dialog.showAndWait();
    }

    public static boolean confirm(Window owner, String title, String message, String action) {
        ButtonType yes = new ButtonType(action, ButtonBar.ButtonData.OK_DONE);
        Alert dialog = new Alert(Alert.AlertType.CONFIRMATION, message, yes, CANCEL);
        dialog.initOwner(owner); dialog.setTitle(title); dialog.setHeaderText(title); style(dialog);
        ((Button) dialog.getDialogPane().lookupButton(CANCEL)).setDefaultButton(true);
        ((Button) dialog.getDialogPane().lookupButton(yes)).setDefaultButton(false);
        return dialog.showAndWait().filter(button -> button == yes).isPresent();
    }
    private static <T> Dialog<T> base(Window owner, String title) {
        Dialog<T> dialog = new Dialog<>(); dialog.initOwner(owner); dialog.setTitle(title);
        dialog.getDialogPane().getButtonTypes().setAll(SAVE, CANCEL); style(dialog); return dialog;
    }
    private static void style(Dialog<?> dialog) {
        dialog.getDialogPane().getStylesheets().add(EditorDialogs.class.getResource("/styles/app.css").toExternalForm());
        dialog.getDialogPane().setPrefWidth(580);
    }
    private static Label errorLabel() { Label label = new Label(); label.getStyleClass().add("error-text"); label.setWrapText(true); label.setMaxWidth(460); return label; }
    private static GridPane grid() {
        GridPane grid = new GridPane(); grid.setHgap(16); grid.setVgap(11); grid.setPadding(new Insets(8));
        ColumnConstraints first = new ColumnConstraints(155);
        ColumnConstraints second = new ColumnConstraints(); second.setHgrow(Priority.ALWAYS); second.setFillWidth(true);
        grid.getColumnConstraints().setAll(first, second); return grid;
    }
    private static void row(GridPane grid, int index, String text, Node input) {
        Label label = new Label(text); label.setLabelFor(input);
        if (input instanceof Control control) control.setMaxWidth(Double.MAX_VALUE);
        grid.addRow(index, label, input);
    }
}
