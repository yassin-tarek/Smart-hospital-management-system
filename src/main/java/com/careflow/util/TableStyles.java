package com.careflow.util;

import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;

import java.util.function.Predicate;

/** Small helpers shared by every table screen. */
public final class TableStyles {

    private TableStyles() {
        // Prevent creating objects from this class.
    }

    /** Greys out the rows that match, such as deactivated records. */
    public static <T> void dimRows(TableView<T> table, Predicate<T> isInactive) {

        table.setRowFactory(view -> new TableRow<>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().remove("inactive-row");
                if (!empty && item != null && isInactive.test(item)) {
                    getStyleClass().add("inactive-row");
                }
            }
        });
    }
}
