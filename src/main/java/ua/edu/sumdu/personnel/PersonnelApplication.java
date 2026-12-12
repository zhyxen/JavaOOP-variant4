package ua.edu.sumdu.personnel;

import javafx.application.Application;
import javafx.scene.text.Font;
import javafx.stage.Stage;
import ua.edu.sumdu.personnel.ui.AppController;

public final class PersonnelApplication extends Application {
    private AppController controller;
    @Override public void start(Stage stage) {
        for (String name : new String[]{"IBMPlexSans-Regular.ttf", "IBMPlexSans-SemiBold.ttf",
                "IBMPlexSansCondensed-SemiBold.ttf", "IBMPlexMono-Regular.ttf"}) {
            var resource = getClass().getResource("/fonts/" + name);
            if (resource != null) Font.loadFont(resource.toExternalForm(), 14);
        }
        controller = new AppController(stage);
        controller.showLogin();
        stage.setTitle("Облік підрозділів і працівників — Варіант 4");
        stage.show();
    }
    @Override public void stop() { if (controller != null) controller.close(); }
    public static void main(String[] args) { launch(args); }
}
