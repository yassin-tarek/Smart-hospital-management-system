package com.careflow.app;

import com.careflow.database.DatabaseInitializer;
import com.careflow.util.Dialogs;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.stage.Stage;

import java.nio.file.Files;
import java.nio.file.Path;

/** The JavaFX application: prepares the database, then shows the login. */
public class MainApp extends Application {

    private AppContext context;

    @Override
    public void start(Stage stage) {

        try {
            // SQLite creates the file, but not the folder around it.
            Files.createDirectories(Path.of("data"));

            DatabaseInitializer.initialize();
            DemoDataSeeder.seed();

        } catch (Exception e) {
            e.printStackTrace();
            Dialogs.error(
                    "CareFlow cannot start",
                    "The hospital database could not be opened.\n"
                            + describe(e));
            Platform.exit();
            return;
        }

        stage.setTitle("CareFlow - Smart Hospital Management System");

        context = new AppContext(stage);
        context.getNavigator().showLogin();
        stage.show();
    }

    @Override
    public void stop() {
        if (context != null) {
            context.shutdown();
        }
    }

    // Shows the innermost cause, which is usually the useful one.
    private static String describe(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        return root.getMessage() == null
                ? root.getClass().getSimpleName()
                : root.getMessage();
    }

    public static void main(String[] args) {
        launch(MainApp.class, args);
    }
}
