package org.example.PaginaPrincipal;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.io.IOException;
import java.io.InputStream;

public class PaginaPrincipal extends Application {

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

    public static void abrirDashboard(Stage stage, String usuario, String email) throws IOException {
        FXMLLoader loader = new FXMLLoader(PaginaPrincipal.class.getResource("/PaginaPrincipal.fxml"));
        Parent root = loader.load();

        PaginaPrincipalController controller = loader.getController();
        if (controller != null) {
            controller.atualizarSessaoUsuario(usuario, email);
        }

        Scene scene = new Scene(root);
        stage.setScene(scene);

        String titulo = "Stjernestøv Cloud - 26.12.1";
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
        InputStream stream = PaginaPrincipal.class.getResourceAsStream("logo.png");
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