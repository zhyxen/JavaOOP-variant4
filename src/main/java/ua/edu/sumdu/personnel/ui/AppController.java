package ua.edu.sumdu.personnel.ui;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.concurrent.Task;
import javafx.geometry.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.*;
import javafx.util.StringConverter;
import ua.edu.sumdu.personnel.db.*;
import ua.edu.sumdu.personnel.model.*;
import ua.edu.sumdu.personnel.service.*;
import java.io.File;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

/** JavaFX controller: scene graph work stays on the FX thread, I/O on one worker. */
public final class AppController implements AutoCloseable {
    private final Stage stage;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "personnel-database"); thread.setDaemon(true); return thread;
    });
    private final SimpleBooleanProperty busy = new SimpleBooleanProperty();
    private final Label status = new Label("Готово до роботи");
    private final JsonService json = new JsonService();
    private PersonnelService service;
    private Snapshot snapshot;
    private DatabaseConfig config;
    private TableView<DepartmentSummary> departments;
    private TableView<Employee> employees, departmentEmployees;
    private TableView<DepartmentSummary> payroll;
    private Label statistics, employeeHeading;
    private TextField search;
    private ComboBox<Department> departmentFilter;

    public AppController(Stage stage) { this.stage = stage; }

    public void showLogin() {
        TextField host = new TextField("localhost"), port = new TextField("5438"), database = new TextField("personnel"), user = new TextField("coursework");
        PasswordField password = new PasswordField(); password.setPromptText("Пароль PostgreSQL");
        host.setId("login-host"); port.setId("login-port"); database.setId("login-database"); user.setId("login-user"); password.setId("login-password");
        Label title = heading("ОБЛІК ПІДРОЗДІЛІВ\nІ ПРАЦІВНИКІВ"); title.getStyleClass().add("login-title");
        Label subtitle = new Label("Курсова робота з Java  /  Варіант 4"); subtitle.getStyleClass().add("muted");
        GridPane form = new GridPane(); form.setHgap(18); form.setVgap(12);
        String[] labels = {"Сервер", "Порт", "База даних", "Користувач", "Пароль"};
        Control[] controls = {host, port, database, user, password};
        for (int i=0; i<labels.length; i++) { Label label = new Label(labels[i]); label.setLabelFor(controls[i]); controls[i].setMaxWidth(Double.MAX_VALUE); form.addRow(i,label,controls[i]); }
        ColumnConstraints names = new ColumnConstraints(115), inputs = new ColumnConstraints(); inputs.setHgrow(Priority.ALWAYS); form.getColumnConstraints().setAll(names,inputs);
        Label error = new Label(); error.setWrapText(true); error.getStyleClass().add("error-text"); error.setId("login-error");
        Button connect = button("Підключитися", "connect", () -> {
            try {
                int parsedPort;
                try { parsedPort = Integer.parseInt(port.getText().strip()); }
                catch (NumberFormatException e) { throw new IllegalArgumentException("Порт має бути цілим числом від 1 до 65535."); }
                DatabaseConfig candidate = new DatabaseConfig(host.getText().strip(),parsedPort,database.getText().strip(),user.getText().strip(),password.getText());
                PersonnelService candidateService = new PersonnelService(new JdbcPersonnelRepository(candidate));
                error.setText("");
                run("Підключення до бази…", candidateService::load, loaded -> {
                    config = candidate; service = candidateService; snapshot = loaded; password.clear(); showWorkspace();
                }, failure -> error.setText(ErrorMessages.describe(failure)));
            } catch (IllegalArgumentException e) { error.setText(e.getMessage()); }
        });
        connect.getStyleClass().add("primary"); connect.setDefaultButton(true);
        Button demo = button("Параметри демонстраційної бази", "demo-settings", () -> {
            host.setText("localhost"); port.setText("5438"); database.setText("personnel"); user.setText("coursework"); password.setText("coursework-local"); error.setText("");
        });
        Label hint = new Label("Локальна демонстраційна база запускається через Start.cmd.\nДля іншої бази вкажіть власні параметри підключення.");
        hint.setWrapText(true); hint.getStyleClass().add("muted");
        FlowPane actions = toolbar(connect,demo);
        VBox panel = new VBox(18,title,subtitle,form,actions,error,hint); panel.setMaxWidth(620); panel.getStyleClass().add("login-panel"); panel.disableProperty().bind(busy);
        StackPane center = new StackPane(panel); center.setPadding(new Insets(24));
        BorderPane root = new BorderPane(center); root.setBottom(statusBar());
        setScene(root,900,700); stage.setMinWidth(740); stage.setMinHeight(620);
        status.setText("Введіть логін і пароль бази PostgreSQL");
        if (Boolean.getBoolean("personnel.demo.autologin")) { demo.fire(); connect.fire(); }
    }

    private void showWorkspace() {
        statistics = new Label(); statistics.getStyleClass().add("statistics"); statistics.setId("statistics");
        statistics.setMaxWidth(Double.MAX_VALUE);
        Label title = heading("ПІДРОЗДІЛИ ТА ПРАЦІВНИКИ");
        Label connection = new Label(config.username() + "  /  " + config.displayAddress()); connection.getStyleClass().add("muted");
        Button refresh = button("Оновити", "refresh", this::refresh);
        Button export = button("Експорт JSON", "export-json", this::exportJson);
        Button importButton = button("Імпорт JSON", "import-json", this::importJson);
        Button logout = button("Від’єднатися", "logout", () -> { service = null; config = null; snapshot = null; showLogin(); });
        VBox top = new VBox(9,title,connection,toolbar(refresh,export,importButton,logout),statistics); top.getStyleClass().add("workspace-header");
        TabPane tabs = new TabPane(); tabs.setId("workspace-tabs");
        tabs.getTabs().setAll(tab("01  ПІДРОЗДІЛИ",departmentPane()), tab("02  ПРАЦІВНИКИ",employeePane()),tab("03  ФОНД ЗАРПЛАТИ",payrollPane()));
        BorderPane body = new BorderPane(tabs); body.setTop(top); body.disableProperty().bind(busy);
        BorderPane root = new BorderPane(body); root.setBottom(statusBar());
        setScene(root,1280,820); stage.setMinWidth(820); stage.setMinHeight(620);
        populate(null); status.setText("Підключено. Дані завантажено.");
        String screenshot = System.getProperty("personnel.screenshot");
        if (screenshot != null) {
            javafx.animation.PauseTransition delay = new javafx.animation.PauseTransition(javafx.util.Duration.seconds(2));
            delay.setOnFinished(event -> {
                try { ScreenshotSupport.capture(stage, java.nio.file.Path.of(screenshot)); }
                catch (Exception e) { System.err.println("Screenshot: " + e.getMessage()); }
            }); delay.play();
        }
    }

    private Node departmentPane() {
        departments = new TableView<>(); departments.setId("departments-table");
        departments.getColumns().add(column("ПІДРОЗДІЛ",s -> s.department().name(),265,false));
        TableColumn<DepartmentSummary,Long> count = column("ПРАЦІВНИКІВ", DepartmentSummary::employeeCount,125,true);
        departments.getColumns().add(count);
        departments.getColumns().add(column("РОЗТАШУВАННЯ",s -> s.department().location(),200,false));
        count.setSortType(TableColumn.SortType.DESCENDING); departments.getSortOrder().add(count);
        placeholder(departments,"Підрозділів немає. Додайте перший підрозділ.");
        Button add = button("Додати", "department-add", () -> editDepartment(null)); add.getStyleClass().add("primary");
        Button edit = button("Редагувати", "department-edit", () -> editDepartment(selectedDepartment().department()));
        Button delete = button("Видалити", "department-delete", this::deleteDepartment);
        Button transfer = button("Перевести всіх", "transfer-all", this::transferAll);
        for (Button b : List.of(edit,delete,transfer)) b.disableProperty().bind(departments.getSelectionModel().selectedItemProperty().isNull());
        VBox left = new VBox(12,heading("СПИСОК ПІДРОЗДІЛІВ"),toolbar(add,edit,delete,transfer),departments);
        left.getStyleClass().add("section"); VBox.setVgrow(departments,Priority.ALWAYS);
        employeeHeading = heading("ПРАЦІВНИКИ ПІДРОЗДІЛУ");
        departmentEmployees = employeeTable(false); departmentEmployees.setId("department-employees-table");
        placeholder(departmentEmployees,"Виберіть підрозділ у списку ліворуч.");
        Button addEmployee = button("Додати працівника", "department-employee-add", () -> editEmployee(null,selectedDepartment().department().id()));
        addEmployee.disableProperty().bind(departments.getSelectionModel().selectedItemProperty().isNull());
        Label help = new Label("Оберіть підрозділ ліворуч. Заголовок стовпця змінює порядок сортування."); help.setWrapText(true); help.getStyleClass().add("muted");
        VBox right = new VBox(12,employeeHeading,toolbar(addEmployee),departmentEmployees,help); right.getStyleClass().add("section"); VBox.setVgrow(departmentEmployees,Priority.ALWAYS);
        departments.getSelectionModel().selectedItemProperty().addListener((obs,old,value) -> updateDepartmentEmployees());
        SplitPane split = new SplitPane(left,right); split.setDividerPositions(.54);
        ScrollPane scroll = new ScrollPane(split); scroll.setFitToWidth(true); scroll.setFitToHeight(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER); scroll.setId("departments-scroll");
        split.widthProperty().addListener((observable,oldWidth,width) -> {
            Orientation orientation = width.doubleValue() < 1050 ? Orientation.VERTICAL : Orientation.HORIZONTAL;
            split.setMinHeight(orientation == Orientation.VERTICAL ? 740 : 0);
            if (split.getOrientation() != orientation) { split.setOrientation(orientation); split.setDividerPositions(.54); }
        });
        return scroll;
    }

    private Node employeePane() {
        employees = employeeTable(true); employees.setId("employees-table");
        search = new TextField(); search.setId("employee-search"); search.setPromptText("ПІБ або посада"); search.setPrefColumnCount(19);
        search.setAccessibleText("Пошук працівників за ПІБ або посадою");
        departmentFilter = new ComboBox<>(); departmentFilter.setId("department-filter");
        departmentFilter.setConverter(new StringConverter<>() {
            @Override public String toString(Department d) { return d == null ? "Усі підрозділи" : d.name(); }
            @Override public Department fromString(String s) { return null; }
        });
        departmentFilter.setPromptText("Усі підрозділи"); departmentFilter.setPrefWidth(270);
        departmentFilter.setAccessibleText("Фільтр підрозділу");
        Button reset = button("Скинути фільтри", "clear-filters", () -> { search.clear(); departmentFilter.setValue(null); });
        search.textProperty().addListener((o,a,b) -> filterEmployees());
        departmentFilter.valueProperty().addListener((o,a,b) -> filterEmployees());
        Button add = button("Додати", "employee-add", () -> editEmployee(null,departmentFilter.getValue() == null ? 0 : departmentFilter.getValue().id())); add.getStyleClass().add("primary");
        Button edit = button("Редагувати", "employee-edit", () -> editEmployee(employees.getSelectionModel().getSelectedItem(),0));
        Button delete = button("Видалити", "employee-delete", this::deleteEmployee);
        edit.disableProperty().bind(employees.getSelectionModel().selectedItemProperty().isNull()); delete.disableProperty().bind(employees.getSelectionModel().selectedItemProperty().isNull());
        VBox pane = new VBox(12,heading("ОБЛІК ПРАЦІВНИКІВ"),toolbar(add,edit,delete),toolbar(search,departmentFilter,reset),employees);
        pane.getStyleClass().add("section"); VBox.setVgrow(employees,Priority.ALWAYS); return pane;
    }

    private Node payrollPane() {
        payroll = new TableView<>(); payroll.setId("payroll-table");
        payroll.getColumns().add(column("ПІДРОЗДІЛ",s -> s.department().name(),360,false));
        payroll.getColumns().add(column("ПРАЦІВНИКІВ", DepartmentSummary::employeeCount,145,true));
        TableColumn<DepartmentSummary,BigDecimal> amount = column("ФОНД ЗАРПЛАТИ, ГРН",DepartmentSummary::payroll,245,true);
        moneyCell(amount); payroll.getColumns().add(amount);
        TableColumn<DepartmentSummary,BigDecimal> share = column("ЧАСТКА, %",DepartmentSummary::sharePercent,160,true);
        moneyCell(share); payroll.getColumns().add(share);
        placeholder(payroll,"Підрозділів немає.");
        Label note = new Label("Фонд — сума поточних зарплат. Частка = фонд підрозділу / загальний фонд × 100 %.\nПри нульовому загальному фонді частка дорівнює 0 %. Через округлення сума часток може відрізнятися від 100 % на 0,01 %.");
        note.setWrapText(true); note.getStyleClass().add("muted");
        VBox pane = new VBox(12,heading("ЗАГАЛЬНИЙ ФОНД ЗАРОБІТНОЇ ПЛАТИ"),payroll,note); pane.getStyleClass().add("section"); VBox.setVgrow(payroll,Priority.ALWAYS); return pane;
    }

    private TableView<Employee> employeeTable(boolean full) {
        TableView<Employee> table = new TableView<>();
        table.getColumns().add(column("ПІБ",Employee::fullName,full ? 290 : 215,false));
        table.getColumns().add(column("ПОСАДА",Employee::position,full ? 210 : 175,false));
        TableColumn<Employee,BigDecimal> salary = column("ЗАРПЛАТА, ГРН",Employee::salary,full ? 165 : 145,true); moneyCell(salary); table.getColumns().add(salary);
        if (full) {
            table.getColumns().add(column("ПІДРОЗДІЛ",e -> departmentName(e.departmentId()),250,false));
            TableColumn<Employee,LocalDate> date = column("ПРИЙНЯТО",Employee::hireDate,130,false);
            date.setCellFactory(c -> new TableCell<>() { @Override protected void updateItem(LocalDate value, boolean empty) { super.updateItem(value,empty); setText(empty || value == null ? null : value.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))); } });
            table.getColumns().add(date);
            table.getColumns().add(column("КЕРІВНИК",e -> managerName(e.managerId()),260,false));
        }
        placeholder(table,"Працівників немає або жоден запис не відповідає фільтрам."); return table;
    }

    private void populate(Long preferredDepartment) {
        Long selectedId = preferredDepartment;
        if (selectedId == null && selectedDepartment() != null) selectedId = selectedDepartment().department().id();
        List<DepartmentSummary> summaries = PayrollService.summarize(snapshot);
        departments.getItems().setAll(summaries); departments.sort();
        Long finalSelectedId = selectedId;
        if (selectedId != null) summaries.stream().filter(s -> s.department().id() == finalSelectedId).findFirst().ifPresent(s -> departments.getSelectionModel().select(s));
        if (departments.getSelectionModel().isEmpty() && !summaries.isEmpty()) departments.getSelectionModel().selectFirst();
        Department previous = departmentFilter.getValue();
        departmentFilter.getItems().clear(); departmentFilter.getItems().add(null); departmentFilter.getItems().addAll(snapshot.departments());
        departmentFilter.setValue(previous == null ? null : snapshot.departments().stream().filter(d -> d.id() == previous.id()).findFirst().orElse(null));
        filterEmployees(); updateDepartmentEmployees();
        payroll.getItems().setAll(summaries); payroll.sort();
        statistics.setText("ПІДРОЗДІЛІВ  " + snapshot.departments().size() + "    |    ПРАЦІВНИКІВ  " + snapshot.employees().size()
                + "    |    ФОНД ЗАРПЛАТИ  " + Format.money(PayrollService.total(snapshot)) + " грн");
    }
    private void updateDepartmentEmployees() {
        if (departmentEmployees == null || snapshot == null) return;
        DepartmentSummary selected = selectedDepartment();
        departmentEmployees.getItems().setAll(selected == null ? List.of() : snapshot.employees().stream().filter(e -> e.departmentId() == selected.department().id()).toList());
        departmentEmployees.sort();
        employeeHeading.setText(selected == null ? "ПРАЦІВНИКИ ПІДРОЗДІЛУ" : selected.department().name().toUpperCase(Locale.forLanguageTag("uk-UA")));
        if (selected != null) placeholder(departmentEmployees,"У цьому підрозділі поки немає працівників.");
    }
    private void filterEmployees() {
        if (employees == null || snapshot == null || search == null || departmentFilter == null) return;
        String query = search.getText().strip().toLowerCase(Locale.forLanguageTag("uk-UA"));
        Department filter = departmentFilter.getValue();
        employees.getItems().setAll(snapshot.employees().stream()
                .filter(e -> filter == null || e.departmentId() == filter.id())
                .filter(e -> (e.fullName() + " " + e.position()).toLowerCase(Locale.forLanguageTag("uk-UA")).contains(query)).toList()); employees.sort();
    }
    private DepartmentSummary selectedDepartment() { return departments == null ? null : departments.getSelectionModel().getSelectedItem(); }
    private String departmentName(long id) { return snapshot.departments().stream().filter(d -> d.id() == id).map(Department::name).findFirst().orElse("—"); }
    private String managerName(Long id) { return id == null ? "Без керівника" : snapshot.employees().stream().filter(e -> e.id() == id).map(Employee::fullName).findFirst().orElse("—"); }

    private void refresh() { run("Оновлення даних…",service::load,loaded -> { snapshot = loaded; populate(null); status.setText("Дані оновлено."); }); }
    private void editDepartment(Department existing) {
        EditorDialogs.department(stage,existing).showAndWait().ifPresent(value -> run("Збереження підрозділу…",() -> { long id = service.saveDepartment(value); return new Saved(id,service.load()); },saved -> { snapshot = saved.snapshot(); populate(saved.id()); status.setText("Підрозділ збережено."); }));
    }
    private void editEmployee(Employee existing, long defaultDepartment) {
        if (snapshot.departments().isEmpty()) { showError("Спочатку додайте хоча б один підрозділ."); return; }
        EditorDialogs.employee(stage,existing,snapshot,defaultDepartment).showAndWait().ifPresent(value -> mutate("Збереження працівника…",() -> service.saveEmployee(value),"Працівника збережено."));
    }
    private void deleteDepartment() {
        DepartmentSummary selected = selectedDepartment(); if (selected == null) return;
        if (selected.employeeCount() > 0) { showError("У підрозділі є працівники. Спочатку переведіть їх до іншого підрозділу."); return; }
        if (EditorDialogs.confirm(stage,"Видалення підрозділу","Видалити підрозділ «" + selected.department().name() + "»?","Видалити"))
            mutate("Видалення підрозділу…",() -> { service.deleteDepartment(selected.department().id()); return null; },"Підрозділ видалено.");
    }
    private void deleteEmployee() {
        Employee selected = employees.getSelectionModel().getSelectedItem(); if (selected == null) return;
        if (EditorDialogs.confirm(stage,"Видалення працівника","Видалити запис «" + selected.fullName() + "»?\nУ його підлеглих поле керівника буде очищено.","Видалити"))
            mutate("Видалення працівника…",() -> { service.deleteEmployee(selected.id()); return null; },"Працівника видалено.");
    }
    private void transferAll() {
        DepartmentSummary source = selectedDepartment(); if (source == null) return;
        if (source.employeeCount() == 0) { showError("У вибраному підрозділі немає працівників для переведення."); return; }
        if (snapshot.departments().size() < 2) { showError("Для переведення потрібен ще один підрозділ."); return; }
        EditorDialogs.transfer(stage,source,snapshot.departments()).ifPresent(target -> run("Переведення працівників…",() -> {
            int count = service.transferAll(source.department().id(),target.id()); return new TransferResult(count,service.load());
        },result -> { snapshot = result.snapshot(); populate(source.department().id()); status.setText("Переведено працівників: " + result.count() + ". Ціль: " + target.name() + "."); }));
    }
    private <T> void mutate(String message, Callable<T> operation, String success) {
        run(message,() -> { operation.call(); return service.load(); },loaded -> { snapshot = loaded; populate(null); status.setText(success); });
    }

    private void exportJson() {
        FileChooser chooser = jsonChooser("Експорт підрозділів і працівників"); chooser.setInitialFileName("personnel-" + LocalDate.now() + ".json");
        File file = chooser.showSaveDialog(stage); if (file == null) return;
        run("Експорт JSON…",() -> { Snapshot latest = service.load(); json.write(file.toPath(),latest); return latest; },latest -> {
            snapshot = latest; populate(null); status.setText("Експорт завершено: " + file.getName());
        });
    }
    private void importJson() {
        File file = jsonChooser("Імпорт підрозділів і працівників").showOpenDialog(stage); if (file == null) return;
        run("Перевірка JSON…",() -> json.read(file.toPath()),incoming -> {
            String message = "Файл: " + file.getName() + "\nПідрозділів: " + incoming.departments().size() + "; працівників: " + incoming.employees().size()
                    + ".\n\nЗаписи з однаковими ID буде оновлено, нові — додано. Записи, відсутні у файлі, залишаться. Усі зміни виконуються однією транзакцією.";
            // onSucceeded releases busy before opening a confirmation dialog.
            if (EditorDialogs.confirm(stage,"Підтвердження імпорту",message,"Імпортувати"))
                mutate("Імпорт JSON…",() -> { service.importSnapshot(incoming); return null; },"Імпорт завершено. Дані оновлено.");
            else status.setText("Імпорт скасовано. Базу не змінено.");
        });
    }
    private FileChooser jsonChooser(String title) { FileChooser chooser = new FileChooser(); chooser.setTitle(title); chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JSON файли (*.json)","*.json")); return chooser; }

    private <T> void run(String message, Callable<T> operation, Consumer<T> success) { run(message,operation,success,error -> showError(ErrorMessages.describe(error))); }
    private <T> void run(String message, Callable<T> operation, Consumer<T> success, Consumer<Throwable> failure) {
        if (busy.get()) return;
        busy.set(true); status.setText(message);
        Task<T> task = new Task<>() { @Override protected T call() throws Exception { return operation.call(); } };
        task.setOnSucceeded(event -> {
            busy.set(false);
            try { success.accept(task.getValue()); } catch (RuntimeException e) { showError(ErrorMessages.describe(e)); }
        });
        task.setOnFailed(event -> { busy.set(false); status.setText("Операцію не виконано."); failure.accept(task.getException()); });
        worker.submit(task);
    }
    private void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message,ButtonType.OK); alert.initOwner(stage); alert.setTitle("Не вдалося виконати дію"); alert.setHeaderText("Перевірте дані");
        alert.getDialogPane().getStylesheets().add(getClass().getResource("/styles/app.css").toExternalForm()); alert.showAndWait();
    }
    private Node statusBar() {
        // A node may have only one parent; remove it when switching scenes.
        if (status.getParent() instanceof Pane parent) parent.getChildren().remove(status);
        status.setWrapText(true); status.setId("status");
        ProgressIndicator indicator = new ProgressIndicator(); indicator.setPrefSize(19,19); indicator.visibleProperty().bind(busy); indicator.managedProperty().bind(busy);
        HBox bar = new HBox(12,indicator,status); bar.setAlignment(Pos.CENTER_LEFT); bar.getStyleClass().add("status-bar"); return bar;
    }
    private void setScene(Parent root, double width, double height) {
        Scene scene = new Scene(root,width,height); scene.getStylesheets().add(getClass().getResource("/styles/app.css").toExternalForm()); stage.setScene(scene);
    }
    private static Label heading(String text) { Label label = new Label(text); label.setWrapText(true); label.getStyleClass().add("section-heading"); return label; }
    private static Button button(String text, String id, Runnable action) { Button button = new Button(text); button.setId(id); button.setOnAction(event -> action.run()); return button; }
    private static FlowPane toolbar(Node... nodes) { FlowPane pane = new FlowPane(8,8,nodes); pane.setAlignment(Pos.CENTER_LEFT); return pane; }
    private static Tab tab(String label, Node content) { Tab tab = new Tab(label,content); tab.setClosable(false); return tab; }
    private static void placeholder(TableView<?> table, String text) { Label label = new Label(text); label.setWrapText(true); label.setMaxWidth(300); label.getStyleClass().add("muted"); table.setPlaceholder(label); }
    private static <S,T> TableColumn<S,T> column(String name, Function<S,T> value, double width, boolean numeric) {
        TableColumn<S,T> column = new TableColumn<>(name); column.setCellValueFactory(data -> new ReadOnlyObjectWrapper<>(value.apply(data.getValue()))); column.setPrefWidth(width);
        if (numeric) column.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-family: 'IBM Plex Mono';");
        return column;
    }
    private static <S> void moneyCell(TableColumn<S,BigDecimal> column) {
        column.setCellFactory(c -> new TableCell<>() {
            { getStyleClass().add("numeric-cell"); }
            @Override protected void updateItem(BigDecimal value, boolean empty) {
            super.updateItem(value,empty); setText(empty || value == null ? null : Format.money(value));
        } });
    }
    @Override public void close() { worker.shutdownNow(); config = null; service = null; snapshot = null; }
    private record Saved(long id, Snapshot snapshot) { }
    private record TransferResult(int count, Snapshot snapshot) { }
}
