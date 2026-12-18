package com.careflow.app;

import javafx.application.Application;

/**
 * Entry point of the program. It is a separate class that does not extend
 * Application, which avoids a known JavaFX start-up error when the program
 * is packaged as a JAR.
 */
public class Launcher {

    public static void main(String[] args) {
        Application.launch(MainApp.class, args);
    }
}
