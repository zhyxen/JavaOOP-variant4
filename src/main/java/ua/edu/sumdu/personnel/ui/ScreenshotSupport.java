package ua.edu.sumdu.personnel.ui;

import javafx.stage.Stage;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** Optional development capture, enabled only by an explicit JVM property. */
public final class ScreenshotSupport {
    private ScreenshotSupport() { }
    public static void capture(Stage stage, Path path) throws Exception {
        Files.createDirectories(path.toAbsolutePath().getParent());
        var image = stage.getScene().snapshot(null);
        BufferedImage output = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        var pixels = image.getPixelReader();
        for (int y=0; y<output.getHeight(); y++) for (int x=0; x<output.getWidth(); x++) output.setRGB(x,y,pixels.getArgb(x,y));
        ImageIO.write(output,"png",path.toFile());
    }
}
