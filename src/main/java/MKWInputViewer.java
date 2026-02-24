import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.*;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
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

    // Data
    private List<InputFrame> ghostInputs = new ArrayList<>();

    @Override
    public void start(Stage stage) {
        // Try to load a custom font if it exists locally, else default
        try {
            // Place 'mkw_font.ttf' in your resources or project root
            customFont = Font.loadFont(Files.newInputStream(new File("mkw_font.ttf").toPath()), 20);
        } catch (Exception e) {
            customFont = Font.font("Arial", 20);
        }

        VBox root = new VBox(15);
        root.setAlignment(Pos.CENTER);
        root.setStyle("-fx-background-color: #222; -fx-padding: 20;");

        // Preview Canvas
        canvas = new Canvas(WIDTH, HEIGHT);
        drawFrame(new InputFrame(0, 0, false, false, false, false)); // Draw idle state

        Button btnLoad = new Button("Load .rkg File");
        Button btnExport = new Button("Export to MP4");
        btnExport.setDisable(true);
        Label statusLabel = new Label("No file loaded");
        statusLabel.setTextFill(Color.WHITE);

        btnLoad.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("MKW Ghost Files", "*.rkg"));
            File file = fc.showOpenDialog(stage);
            if (file != null) {
                try {
                    ghostInputs = RKGParser.parse(file);
                    statusLabel.setText("Loaded: " + ghostInputs.size() + " frames");
                    btnExport.setDisable(false);
                    // Preview the first frame
                    if (!ghostInputs.isEmpty()) drawFrame(ghostInputs.get(0));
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
                statusLabel.setText("Rendering... Please wait.");
                new Thread(() -> {
                    exportVideo(saveFile, statusLabel);
                }).start();
            }
        });

        root.getChildren().addAll(canvas, btnLoad, statusLabel, btnExport);
        Scene scene = new Scene(root, 400, 400);
        stage.setTitle("MKWii Input Viewer");
        stage.setScene(scene);
        stage.show();
    }

    // --- RENDERING LOGIC ---
    // --- RENDERING LOGIC ---
    private void drawFrame(InputFrame input) {
        GraphicsContext gc = canvas.getGraphicsContext2D();

        // 1. Clear Background (Solid Black)
        gc.setFill(Color.BLACK);
        gc.fillRect(0, 0, WIDTH, HEIGHT);

        // Set default stroke for outlines
        gc.setStroke(Color.WHITE);
        gc.setLineWidth(3);
        gc.setFill(Color.TRANSPARENT);

        // 2. Render L and R Triggers (Top ovals)
        // L Trigger
        gc.strokeRoundRect(40, 30, 80, 25, 20, 20);
        if (input.isDrifting) { // Assuming L/R is drift
            gc.setFill(Color.WHITE);
            gc.fillRoundRect(40, 30, 80, 25, 20, 20);
            gc.setFill(Color.TRANSPARENT); // Reset fill
        }

        // R Trigger
        gc.strokeRoundRect(180, 30, 80, 25, 20, 20);
        if (input.isItem) { // Assuming L is Item or Drift depending on mapping
            gc.setFill(Color.WHITE);
            gc.fillRoundRect(180, 30, 80, 25, 20, 20);
            gc.setFill(Color.TRANSPARENT); // Reset fill
        }

        // 3. D-Pad (Left)
        double dpadX = 60;
        double dpadY = 110;

        // Change these two numbers to scale the D-Pad!
        // 'inner' is half the thickness of the arms. 'outer' is the length of the arms.
        // (The original sizes were inner = 15, outer = 45)
        double inner = 10;
        double outer = 30;

        // Draw outline (Cross shape)
        gc.strokePolygon(
                new double[]{dpadX-inner, dpadX+inner, dpadX+inner, dpadX+outer, dpadX+outer, dpadX+inner, dpadX+inner, dpadX-inner, dpadX-inner, dpadX-outer, dpadX-outer, dpadX-inner},
                new double[]{dpadY-outer, dpadY-outer, dpadY-inner, dpadY-inner, dpadY+inner, dpadY+inner, dpadY+outer, dpadY+outer, dpadY+inner, dpadY+inner, dpadY-inner, dpadY-inner},
                12
        );

        // 4. Analog Stick (Center Octagon)
        double stickCX = 150;
        double stickCY = 110;
        double radius = 35;

        // Draw Octagon Gate
        double[] octX = new double[8];
        double[] octY = new double[8];
        for (int i = 0; i < 8; i++) {
            octX[i] = stickCX + radius * Math.cos(i * Math.PI / 4 + Math.PI / 8);
            octY[i] = stickCY + radius * Math.sin(i * Math.PI / 4 + Math.PI / 8);
        }
        gc.setStroke(Color.WHITE);
        gc.strokePolygon(octX, octY, 8);

        // Draw Stick Position
        double stickX = stickCX + (input.x * (radius / 7.0));
        double stickY = stickCY - (input.y * (radius / 7.0));

        // Fill the stick with solid white
        gc.setFill(Color.WHITE);

        // Change this number to make the circle bigger or smaller! (Original was 12)
        double stickDotRadius = 20;

        gc.fillOval(stickX - stickDotRadius, stickY - stickDotRadius, stickDotRadius * 2, stickDotRadius * 2);

        // 5. A Button (Right)
        double btnX = 240;
        double btnY = 110;
        gc.setFill(Color.TRANSPARENT); // Reset fill for outline
        gc.strokeOval(btnX - 15, btnY - 15, 30, 30);
        if (input.isAccelerating) {
            gc.setFill(Color.WHITE);
            gc.fillOval(btnX - 15, btnY - 15, 30, 30);
        }

        // 6. Text Coordinates
        gc.setFill(Color.WHITE);
        if (customFont != null) gc.setFont(customFont);
        gc.setTextAlign(javafx.scene.text.TextAlignment.CENTER);
        gc.fillText("(" + input.x + ", " + input.y + ")", WIDTH / 2.0, HEIGHT - 20);
    }

    // --- VIDEO EXPORT ---
    private void exportVideo(File outputFile, Label status) {
        try {
            AWTSequenceEncoder encoder = AWTSequenceEncoder.createSequenceEncoder(outputFile, 60); // 60 FPS

            for (int i = 0; i < ghostInputs.size(); i++) {
                final int idx = i;
                // Run drawing on FX thread, then snapshot
                // Note: For large exports, doing this on FX thread might freeze UI.
                // A more advanced method uses off-screen buffers.

                // We use a latch to wait for the FX thread to render the frame
                java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);

                Platform.runLater(() -> {
                    drawFrame(ghostInputs.get(idx));
                    WritableImage snapshot = canvas.snapshot(null, null);
                    BufferedImage image = SwingFXUtils.fromFXImage(snapshot, null);

                    // --- THE FIX: Ensure even dimensions for JCodec ---
                    int w = image.getWidth();
                    int h = image.getHeight();
                    if (w % 2 != 0 || h % 2 != 0) {
                        // If odd, subtract 1 to make it even
                        w = (w % 2 == 0) ? w : w - 1;
                        h = (h % 2 == 0) ? h : h - 1;
                        image = image.getSubimage(0, 0, w, h);
                    }
                    // --------------------------------------------------

                    try {
                        encoder.encodeImage(image);
                    } catch (IOException e) {
                        e.printStackTrace();
                    } finally {
                        latch.countDown();
                    }
                });
                latch.await();

                // Update UI every 60 frames
                if (i % 60 == 0) {
                    final int percent = (int)((i / (double)ghostInputs.size()) * 100);
                    Platform.runLater(() -> status.setText("Exporting: " + percent + "%"));
                }
            }

            encoder.finish();
            Platform.runLater(() -> status.setText("Export Complete!"));

        } catch (Exception e) {
            e.printStackTrace();
            Platform.runLater(() -> status.setText("Export Failed: " + e.getMessage()));
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}