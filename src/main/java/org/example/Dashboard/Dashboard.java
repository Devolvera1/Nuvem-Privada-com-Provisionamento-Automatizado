package org.example.Dashboard;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.io.IOException;
import java.io.InputStream;

public class Dashboard extends Application {

    @Override
    public void start(Stage primaryStage) throws Exception {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/Login.fxml"));
        Parent root = loader.load();
        Scene scene = new Scene(root);

        primaryStage.setTitle("Stjernestøv Cloud - Login");
        primaryStage.setScene(scene);
        aplicarIcone(primaryStage);
        primaryStage.centerOnScreen();
        primaryStage.show();
    }

    public static void abrirDashboard(Stage stage, String usuario) throws IOException {
        FXMLLoader loader = new FXMLLoader(Dashboard.class.getResource("/Dashboard.fxml"));
        Parent root = loader.load();

        Scene scene = new Scene(root);
        stage.setScene(scene);

        String titulo = "Stjernestøv Cloud - Dashboard";
        if (usuario != null && !usuario.isBlank()) {
            titulo += " - " + usuario;
        }
        stage.setTitle(titulo);
        aplicarIcone(stage);

        stage.show();
        Platform.runLater(() -> {
            stage.setMaximized(false);
            stage.setMaximized(true);
        });
    }

    private static void aplicarIcone(Stage stage) {
        if (!stage.getIcons().isEmpty()) {
            return;
        }
        InputStream stream = Dashboard.class.getResourceAsStream("/imagens/logo.jpeg");
        if (stream != null) {
            try (stream) {
                stage.getIcons().add(new Image(stream));
            } catch (IOException ignored) {
            }
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}