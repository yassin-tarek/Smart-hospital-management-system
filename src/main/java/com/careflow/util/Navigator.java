package com.careflow.util;

import com.careflow.app.AppContext;
import com.careflow.controller.PlaceholderController;
import com.careflow.exception.HospitalException;
import com.careflow.exception.UnauthorizedException;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.io.IOException;
import java.net.URL;
import java.util.List;
import java.util.function.Consumer;

/**
 * Loads FXML files and switches what the window shows.
 * Controllers ask the Navigator to move; they never load FXML themselves.
 */
public class Navigator {

    private static final String LOGIN_FXML = "/fxml/login.fxml";
    private static final String MAIN_FXML = "/fxml/main.fxml";
    private static final String THEME_CSS = "/css/theme.css";
    private static final String COMPONENTS_CSS = "/css/components.css";

    private final Stage stage;
    private final AppContext context;

    // The area of the main window that screens are loaded into.
    private StackPane contentArea;

    public Navigator(Stage stage, AppContext context) {
        this.stage = stage;
        this.context = context;
    }

    /** Shows the login window. */
    public void showLogin() {
        contentArea = null;
        showWindow(LOGIN_FXML, 900, 600, 760, 520);
    }

    /** Shows the main window (sidebar and content). */
    public void showMain() {
        showWindow(MAIN_FXML, 1200, 760, 1000, 650);
    }

    /** MainController calls this once, so goTo knows where to load screens. */
    public void setContentArea(StackPane contentArea) {
        this.contentArea = contentArea;
    }

    /** Shows one screen inside the main window. */
    public void goTo(Screen screen) {

        if (contentArea == null) {
            throw new IllegalStateException("The main window is not open.");
        }

        // Second line of defence: the sidebar already hides this screen.
        if (!context.getAccessControl().canAny(screen.getAnyOf())) {
            throw new UnauthorizedException(
                    "You do not have access to " + screen.getTitle() + ".");
        }

        FXMLLoader loader = createLoader(screen.getFxmlPath());
        Parent content = load(loader, screen.getFxmlPath());

        Object controller = loader.getController();
        if (controller instanceof PlaceholderController placeholder) {
            placeholder.setScreen(screen);
        }

        contentArea.getChildren().setAll(content);
    }

    /**
     * Opens a window that blocks the main window until it is closed.
     * "setup" receives the dialog's controller before the window is shown,
     * so the caller can hand it data (for example the patient to edit).
     * This method returns after the dialog has been closed.
     */
    @SuppressWarnings("unchecked")
    public <C> void openDialog(
            String fxmlPath, String title, Consumer<C> setup) {

        FXMLLoader loader = createLoader(fxmlPath);
        Parent root = load(loader, fxmlPath);

        if (setup != null) {
            setup.accept((C) loader.getController());
        }

        Stage dialog = new Stage();
        dialog.initOwner(stage);
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.setTitle(title);

        Scene scene = new Scene(root);
        scene.getStylesheets().addAll(stylesheets());
        dialog.setScene(scene);

        dialog.showAndWait();
    }

    // ----- helpers -----

    private void showWindow(
            String fxmlPath,
            double width, double height,
            double minWidth, double minHeight) {

        FXMLLoader loader = createLoader(fxmlPath);
        Parent root = load(loader, fxmlPath);

        Scene scene = new Scene(root, width, height);
        scene.getStylesheets().addAll(stylesheets());

        stage.setScene(scene);
        stage.setMinWidth(minWidth);
        stage.setMinHeight(minHeight);
        stage.centerOnScreen();
    }

    private FXMLLoader createLoader(String fxmlPath) {

        URL url = Navigator.class.getResource(fxmlPath);
        if (url == null) {
            throw new HospitalException(
                    "Screen file not found: " + fxmlPath);
        }

        FXMLLoader loader = new FXMLLoader(url);
        // Lets AppContext build each controller with its dependencies.
        loader.setControllerFactory(context::createController);
        return loader;
    }

   
private Parent load(FXMLLoader loader, String fxmlPath) {
    try {
        return loader.load();
    } catch (IOException | RuntimeException e) {
        System.err.println("FAILED TO LOAD FXML: " + fxmlPath);
        e.printStackTrace();

        throw new HospitalException(
                "The screen could not be opened: " + fxmlPath, e);
    }
}


    private List<String> stylesheets() {
        return List.of(resourceUrl(THEME_CSS), resourceUrl(COMPONENTS_CSS));
    }

    private String resourceUrl(String path) {
        URL url = Navigator.class.getResource(path);
        if (url == null) {
            throw new HospitalException("Style file not found: " + path);
        }
        return url.toExternalForm();
    }
}
