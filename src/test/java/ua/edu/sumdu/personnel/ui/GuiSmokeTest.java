package ua.edu.sumdu.personnel.ui;

import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.text.Font;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import ua.edu.sumdu.personnel.model.*;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/** Opt-in real JavaFX smoke test. Reads the public demonstration database; does not write to it. */
@EnabledIfEnvironmentVariable(named="PERSONNEL_UI_SMOKE", matches="true")
class GuiSmokeTest {
    private Stage stage;
    private AppController controller;
    private <T> T fx(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action); Platform.runLater(task); return task.get(15,TimeUnit.SECONDS);
    }
    private void await(Callable<Boolean> condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (System.nanoTime() < deadline) { if (fx(condition)) return; Thread.sleep(50); }
        fail("Timed out waiting for the JavaFX action.");
    }
    private Button button(String id) { return (Button) stage.getScene().lookup("#" + id); }
    @Test void loginTablesFiltersPayrollAndFormValidation() throws Exception {
        CountDownLatch ready = new CountDownLatch(1);
        Platform.startup(() -> { Platform.setImplicitExit(false); ready.countDown(); });
        assertTrue(ready.await(10,TimeUnit.SECONDS));
        try {
            fx(() -> {
                for (String font : List.of("IBMPlexSans-Regular.ttf","IBMPlexSans-SemiBold.ttf","IBMPlexSansCondensed-SemiBold.ttf","IBMPlexMono-Regular.ttf"))
                    Font.loadFont(getClass().getResource("/fonts/" + font).toExternalForm(),14);
                stage = new Stage(); controller = new AppController(stage); controller.showLogin(); stage.show();
                ScreenshotSupport.capture(stage,Path.of(".review/login.png"));
                button("demo-settings").fire();
                ((PasswordField)stage.getScene().lookup("#login-password")).setText("incorrect-password"); button("connect").fire(); return null;
            });
            await(() -> !((Label)stage.getScene().lookup("#login-error")).getText().isEmpty());
            fx(() -> { assertTrue(((Label)stage.getScene().lookup("#login-error")).getText().contains("пароль")); button("demo-settings").fire(); button("connect").fire(); return null; });
            await(() -> stage.getScene().lookup("#departments-table") != null);
            fx(() -> {
                stage.setWidth(1320); stage.setHeight(850); stage.getScene().getRoot().applyCss(); stage.getScene().getRoot().layout();
                TableView<?> table = (TableView<?>)stage.getScene().lookup("#departments-table");
                assertEquals(5,table.getItems().size());
                assertEquals(3,((DepartmentSummary)table.getItems().getFirst()).employeeCount());
                assertTrue(((Label)stage.getScene().lookup("#statistics")).getText().contains("303"));
                return null;
            });
            // Wait a pulse after resizing before each capture.
            fx(() -> { ScreenshotSupport.capture(stage,Path.of(".review/departments.png")); return null; });
            fx(() -> { ((TabPane)stage.getScene().lookup("#workspace-tabs")).getSelectionModel().select(1); return null; });
            fx(() -> {
                TableView<?> table = (TableView<?>)stage.getScene().lookup("#employees-table"); assertEquals(8,table.getItems().size());
                ((TextField)stage.getScene().lookup("#employee-search")).setText("Коваленко"); assertEquals(1,table.getItems().size());
                ((TextField)stage.getScene().lookup("#employee-search")).setText("немаєтакогопрацівника"); assertTrue(table.getItems().isEmpty());
                button("clear-filters").fire(); assertEquals(8,table.getItems().size()); return null;
            });
            fx(() -> { ScreenshotSupport.capture(stage,Path.of(".review/employees.png")); ((TabPane)stage.getScene().lookup("#workspace-tabs")).getSelectionModel().select(2); return null; });
            fx(() -> {
                TableView<?> table = (TableView<?>)stage.getScene().lookup("#payroll-table"); assertEquals(5,table.getItems().size());
                assertEquals(new java.math.BigDecimal("303000.00"),table.getItems().stream().map(x -> ((DepartmentSummary)x).payroll()).reduce(java.math.BigDecimal.ZERO,java.math.BigDecimal::add));
                ScreenshotSupport.capture(stage,Path.of(".review/payroll.png")); return null;
            });
            fx(() -> { stage.setWidth(860); stage.setHeight(650); ((TabPane)stage.getScene().lookup("#workspace-tabs")).getSelectionModel().select(0); return null; });
            await(() -> stage.getScene().getWidth() < 900);
            fx(() -> {
                ScrollPane scroll = (ScrollPane)stage.getScene().lookup("#departments-scroll");
                assertTrue(scroll.getContent().getBoundsInLocal().getHeight() >= 740);
                ScreenshotSupport.capture(stage,Path.of(".review/compact.png"));
                scroll.setVvalue(1); return null;
            });
            fx(() -> { ScreenshotSupport.capture(stage,Path.of(".review/compact-employees.png")); return null; });
            fx(() -> {
                Dialog<Department> dialog = EditorDialogs.department(stage,null); dialog.show();
                Button save = (Button)dialog.getDialogPane().lookupButton(dialog.getDialogPane().getButtonTypes().getFirst());
                save.fire(); assertTrue(dialog.isShowing(),"Blank department name must not close the form");
                ((TextField)dialog.getDialogPane().lookup("#department-name")).setText("Новий відділ"); save.fire();
                assertFalse(dialog.isShowing()); assertEquals("Новий відділ",dialog.getResult().name());
                return null;
            });
            fx(() -> {
                Snapshot data = new Snapshot(1,Instant.now(),List.of(new Department(1,"Тестовий відділ","")),List.of());
                Dialog<Employee> dialog = EditorDialogs.employee(stage,null,data,1); dialog.show();
                Button save = (Button)dialog.getDialogPane().lookupButton(dialog.getDialogPane().getButtonTypes().getFirst());
                ((TextField)dialog.getDialogPane().lookup("#employee-last")).setText("Тест");
                ((TextField)dialog.getDialogPane().lookup("#employee-first")).setText("Олена");
                ((TextField)dialog.getDialogPane().lookup("#employee-position")).setText("Інженер");
                ((TextField)dialog.getDialogPane().lookup("#employee-salary")).setText("-1"); save.fire(); assertTrue(dialog.isShowing());
                ScreenshotSupport.capture((Stage)dialog.getDialogPane().getScene().getWindow(),Path.of(".review/employee-form.png"));
                ((TextField)dialog.getDialogPane().lookup("#employee-salary")).setText("25000,50");
                save.fire(); assertFalse(dialog.isShowing()); assertEquals(new java.math.BigDecimal("25000.50"),dialog.getResult().salary());
                return null;
            });
        } finally {
            fx(() -> { if (controller != null) controller.close(); if (stage != null) stage.close(); return null; });
            Platform.exit();
        }
    }
}
