import javafx.scene.effect.DropShadow;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.*;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.transform.Scale;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.jcodec.api.awt.AWTSequenceEncoder;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

public class MKWInputViewer extends Application {

    private Canvas canvas;
    private final int WIDTH = 300;
    private final int HEIGHT = 200;
    private Font customFont;

    // Smoothing State
    private double smoothX = 0;
    private double smoothY = 0;

    private enum Layout { GAMECUBE, NUNCHUK }
    private Layout currentLayout = Layout.GAMECUBE;
    private List<InputFrame> ghostInputs = new ArrayList<>();

    @Override
    public void start(Stage stage) {
        try {
            customFont = Font.loadFont(Files.newInputStream(new File("mkw_font.ttf").toPath()), 24);
        } catch (Exception e) {
            customFont = Font.font("Arial", FontWeight.BOLD, 24);
        }

        VBox root = new VBox(15);
        root.setAlignment(Pos.CENTER);
        root.setStyle("-fx-background-color: #222; -fx-padding: 20;");

        canvas = new Canvas(WIDTH, HEIGHT);
        drawFrame(new InputFrame(0, 0, false, false, false, 0));

        ComboBox<String> layoutSelect = new ComboBox<>();
        layoutSelect.getItems().addAll("GameCube / Classic", "Nunchuk");
        layoutSelect.setValue("GameCube / Classic");
        layoutSelect.setOnAction(e -> {
            currentLayout = layoutSelect.getValue().equals("Nunchuk") ? Layout.NUNCHUK : Layout.GAMECUBE;
            refreshView();
        });

        Button btnLoad = new Button("Load .rkg File");
        Button btnExport = new Button("Export to MP4");
        btnExport.setDisable(true);
        Label statusLabel = new Label("No file loaded");
        statusLabel.setTextFill(Color.WHITE);

        HBox controls = new HBox(10, layoutSelect, btnLoad);
        controls.setAlignment(Pos.CENTER);

        btnLoad.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("MKW Ghost Files", "*.rkg"));
            File file = fc.showOpenDialog(stage);
            if (file != null) {
                try {
                    ghostInputs = RKGParser.parse(file);
                    statusLabel.setText("Loaded: " + ghostInputs.size() + " frames");
                    btnExport.setDisable(false);
                    refreshView();
                } catch (Exception ex) {
                    ex.printStackTrace();
                    statusLabel.setText("Error loading file!");
                }
            }
        });

        btnExport.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("MP4 Video", "*.mp4"));
            File saveFile = fc.showSaveDialog(stage);
            if (saveFile != null) {
                statusLabel.setText("Rendering Video... Please wait.");
                btnExport.setDisable(true);
                new Thread(() -> exportVideo(saveFile, statusLabel, btnExport)).start();
            }
        });

        root.getChildren().addAll(canvas, controls, statusLabel, btnExport);
        Scene scene = new Scene(root, 400, 450);
        stage.setTitle("MKWii Input Viewer");
        stage.setScene(scene);
        stage.show();
    }

    private void refreshView() {
        if (!ghostInputs.isEmpty()) drawFrame(ghostInputs.get(0));
        else drawFrame(new InputFrame(0, 0, false, false, false, 0));
    }

    private double lerp(double start, double end, double alpha) {
        return start + alpha * (end - start);
    }

    private void drawFrame(InputFrame input) {
        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.setEffect(null);
        gc.setFill(Color.MAGENTA);
        gc.fillRect(0, 0, WIDTH, HEIGHT);

        // Increased alpha to 0.55 for faster "spinning" and snappier motion
        smoothX = lerp(smoothX, input.x, 0.55);
        smoothY = lerp(smoothY, input.y, 0.55);

        InputFrame smoothInput = new InputFrame(smoothX, smoothY, input.isAccelerating, input.isDrifting, input.isItem, input.trickType);

        DropShadow outline = new DropShadow();
        outline.setColor(Color.BLACK);
        outline.setRadius(1);
        outline.setSpread(1.0);
        gc.setEffect(outline);
        gc.setLineWidth(5);

        if (currentLayout == Layout.GAMECUBE) drawGameCube(gc, smoothInput);
        else drawNunchuk(gc, smoothInput);
    }

    private void drawGameCube(GraphicsContext gc, InputFrame input) {
        // Triggers
        gc.setStroke(Color.WHITE);
        gc.strokeRoundRect(40, 20, 80, 25, 20, 20);
        if (input.isItem) { gc.setFill(Color.WHITE); gc.fillRoundRect(40, 20, 80, 25, 20, 20); }

        gc.setStroke(Color.RED);
        gc.strokeRoundRect(180, 20, 80, 25, 20, 20);
        if (input.isDrifting) { gc.setFill(Color.RED); gc.fillRoundRect(180, 20, 80, 25, 20, 20); }

        // D-Pad
        double dpadX = 60, dpadY = 100, inner = 10, outer = 30;
        gc.setStroke(Color.WHITE);
        gc.strokePolygon(new double[]{dpadX-inner, dpadX+inner, dpadX+inner, dpadX+outer, dpadX+outer, dpadX+inner, dpadX+inner, dpadX-inner, dpadX-inner, dpadX-outer, dpadX-outer, dpadX-inner},
                new double[]{dpadY-outer, dpadY-outer, dpadY-inner, dpadY-inner, dpadY+inner, dpadY+inner, dpadY+outer, dpadY+outer, dpadY+inner, dpadY+inner, dpadY-inner, dpadY-inner}, 12);

        if (input.trickType > 0) {
            gc.setFill(Color.WHITE);
            double gap = 4, fSize = (inner * 2) - (gap * 2);
            if (input.trickType == 1) gc.fillRect(dpadX - inner + gap, dpadY - outer + gap, fSize, fSize);
            else if (input.trickType == 2) gc.fillRect(dpadX - inner + gap, dpadY + inner + gap, fSize, fSize);
            else if (input.trickType == 3) gc.fillRect(dpadX - outer + gap, dpadY - inner + gap, fSize, fSize);
            else if (input.trickType == 4) gc.fillRect(dpadX + inner + gap, dpadY - inner + gap, fSize, fSize);
        }

        // Analog Stick
        double stickCX = 150, stickCY = 100, radius = 35;
        gc.setStroke(Color.WHITE);
        double[] ox = new double[8], oy = new double[8];
        for(int i=0; i<8; i++) { ox[i]=stickCX+radius*Math.cos(i*Math.PI/4); oy[i]=stickCY+radius*Math.sin(i*Math.PI/4); }
        gc.strokePolygon(ox, oy, 8);

        double stickX = stickCX + (input.x * (radius * 0.55 / 7.0));
        double stickY = stickCY - (input.y * (radius * 0.55 / 7.0));

        gc.setFill(Color.BLACK); gc.fillOval(stickX-22, stickY-22, 44, 44);
        gc.setStroke(Color.WHITE); gc.strokeOval(stickX-22, stickY-22, 44, 44);
        gc.setFill(Color.WHITE); gc.fillOval(stickX-18, stickY-18, 36, 36);

        // A Button
        gc.setStroke(Color.LIME);
        gc.strokeOval(225, 80, 35, 35);
        if (input.isAccelerating) { gc.setFill(Color.LIME); gc.fillOval(225, 80, 35, 35); }

        // Coordinates
        gc.setEffect(null);
        gc.setFont(Font.font("Arial", FontWeight.NORMAL, 18));
        gc.setFill(Color.WHITE);
        gc.fillText(String.format("%.4f, %.4f", input.x, input.y), 150, 165);
    }

    private void drawNunchuk(GraphicsContext gc, InputFrame input) {
        // Z Trigger
        gc.setStroke(Color.WHITE);
        gc.strokeRoundRect(55, 30, 70, 20, 20, 20);
        if (input.isItem) { gc.setFill(Color.WHITE); gc.fillRoundRect(58, 33, 64, 14, 14, 14); }

        // Analog Stick
        double stickCX = 90, stickCY = 110, radius = 35;
        gc.setStroke(Color.WHITE);
        double[] ox = new double[8], oy = new double[8];
        for(int i=0; i<8; i++) { ox[i]=stickCX+radius*Math.cos(i*Math.PI/4); oy[i]=stickCY+radius*Math.sin(i*Math.PI/4); }
        gc.strokePolygon(ox, oy, 8);

        double stickX = stickCX + (input.x * (radius * 0.7 / 7.0));
        double stickY = stickCY - (input.y * (radius * 0.7 / 7.0));

        gc.setFill(Color.BLACK); gc.fillOval(stickX-22, stickY-22, 44, 44);
        gc.setStroke(Color.WHITE); gc.strokeOval(stickX-22, stickY-22, 44, 44);
        gc.setFill(Color.WHITE); gc.fillOval(stickX-18, stickY-18, 36, 36);

        // Wiimote
        gc.setStroke(Color.WHITE);
        gc.strokeRoundRect(180, 30, 60, 130, 15, 15);
        gc.setFill(Color.WHITE);
        if (input.trickType == 1) gc.fillRoundRect(180, 15, 60, 10, 10, 10);
        else if (input.trickType == 2) gc.fillRoundRect(180, 165, 60, 10, 10, 10);
        else if (input.trickType == 3) gc.fillRoundRect(165, 35, 10, 120, 10, 10);
        else if (input.trickType == 4) gc.fillRoundRect(245, 35, 10, 120, 10, 10);

        // Buttons
        gc.setStroke(Color.LIME); gc.strokeOval(195, 45, 30, 30);
        if (input.isAccelerating) { gc.setFill(Color.LIME); gc.fillOval(198, 48, 24, 24); }
        gc.setStroke(Color.RED); gc.strokeRoundRect(195, 95, 30, 45, 10, 10);
        if (input.isDrifting) { gc.setFill(Color.RED); gc.fillRoundRect(198, 98, 24, 39, 5, 5); }

        // Coordinates
        gc.setEffect(null);
        gc.setFont(Font.font("Arial", FontWeight.NORMAL, 18));
        gc.setFill(Color.WHITE);
        gc.fillText(String.format("%.4f, %.4f", input.x, input.y), 90, 175);
    }

    private void exportVideo(File outputFile, Label status, Button exportBtn) {
        try {
            AWTSequenceEncoder encoder = AWTSequenceEncoder.createSequenceEncoder(outputFile, 60);
            SnapshotParameters params = new SnapshotParameters();
            params.setTransform(new Scale(1, 1));

            smoothX = 0; smoothY = 0; // Reset for export

            for (int i = 0; i < ghostInputs.size(); i++) {
                final int idx = i;
                java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
                Platform.runLater(() -> {
                    drawFrame(ghostInputs.get(idx));
                    WritableImage snapshot = canvas.snapshot(params, null);
                    BufferedImage image = SwingFXUtils.fromFXImage(snapshot, null);
                    int w = image.getWidth() & ~1, h = image.getHeight() & ~1;
                    try { encoder.encodeImage(image.getSubimage(0, 0, w, h)); } catch (IOException e) { e.printStackTrace(); }
                    finally { latch.countDown(); }
                });
                latch.await();
                if (i % 60 == 0) {
                    final int percent = (int)((i / (double)ghostInputs.size()) * 100);
                    Platform.runLater(() -> status.setText("Exporting: " + percent + "%"));
                }
            }
            encoder.finish();
            Platform.runLater(() -> { status.setText("Export Complete!"); exportBtn.setDisable(false); });
        } catch (Exception e) {
            e.printStackTrace();
            Platform.runLater(() -> { status.setText("Export Failed!"); exportBtn.setDisable(false); });
        }
    }

    public static void main(String[] args) { launch(args); }
}