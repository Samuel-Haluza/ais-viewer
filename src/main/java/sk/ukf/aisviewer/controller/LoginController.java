package sk.ukf.aisviewer.controller;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import sk.ukf.aisviewer.App;
import sk.ukf.aisviewer.service.AisClient;
import sk.ukf.aisviewer.service.LocalCacheService;
import sk.ukf.aisviewer.AppLog;

import java.util.logging.Level;
import java.util.logging.Logger;

public class LoginController {
    private static final Logger LOG = AppLog.get(LoginController.class);

    @FXML private TextField usernameField;
    @FXML private PasswordField passwordField;
    @FXML private Button loginButton;
    @FXML private Label statusLabel;

    @FXML
    public void initialize() {
        TableUi.show(statusLabel, false);
        passwordField.setOnAction(event -> handleLogin());
        usernameField.setOnAction(event -> passwordField.requestFocus());
    }

    @FXML
    private void handleLogin() {
        String username = usernameField.getText().trim();
        String password = passwordField.getText();

        if (username.isEmpty() || password.isEmpty()) {
            showError("Zadaj používateľské meno aj heslo.");
            return;
        }

        LocalCacheService.CacheSnapshot snapshot =
                new LocalCacheService().load().orElse(null);
        boolean usableCache = snapshot != null && snapshot.hasStudentData();
        if (!usableCache && !UiDialogs.showFirstLoginNotice(loginButton.getScene().getWindow())) {
            return;
        }

        loginButton.setDisable(true);
        usernameField.setDisable(true);
        passwordField.setDisable(true);
        showInfo("Prihlasujem sa do AIS. Môže to trvať pol minúty.");

        Thread loginThread = new Thread(() -> {
            try {
                AisClient client = new AisClient();
                boolean success = client.login(username, password);

                Platform.runLater(() -> {
                    if (success) {
                        try {
                            MainController.setAisClient(client);
                            MainController.setRuntimePassword(password);
                            App.showMainScreen();
                        } catch (Exception e) {
                            LOG.log(Level.WARNING, "Hlavné okno sa nepodarilo otvoriť.", e);
                            showError("Hlavné okno sa nepodarilo otvoriť: " + e.getMessage());
                            enableControls();
                        }
                    } else {
                        showError("AIS neprijal meno alebo heslo. Skontroluj ich a skús znova.");
                        enableControls();
                    }
                });
            } catch (Exception e) {
                // v logu sa tak odlíši výpadok siete od chyby v programe
                LOG.log(Level.WARNING, "Prihlásenie do AIS zlyhalo.", e);
                Platform.runLater(() -> {
                    showError("K AIS sa nepodarilo pripojiť. Skontroluj internet a skús znova.");
                    enableControls();
                });
            }
        });
        loginThread.setDaemon(true);
        loginThread.start();
    }

    private void showError(String message) {
        showStatus(message, true);
    }

    private void showInfo(String message) {
        showStatus(message, false);
    }

    /** Stav pod formulárom: chyba (červená) alebo informácia; trieda druhého typu sa odstráni. */
    private void showStatus(String message, boolean error) {
        statusLabel.setText(message);
        statusLabel.getStyleClass().removeAll(error ? "info-label" : "error-label");
        statusLabel.getStyleClass().add(error ? "error-label" : "info-label");
        TableUi.show(statusLabel, true);
    }

    private void enableControls() {
        loginButton.setDisable(false);
        usernameField.setDisable(false);
        passwordField.setDisable(false);
    }
}