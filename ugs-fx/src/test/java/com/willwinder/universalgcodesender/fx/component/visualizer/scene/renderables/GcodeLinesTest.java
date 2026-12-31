package com.willwinder.universalgcodesender.fx.component.visualizer.scene.renderables;

import com.willwinder.universalgcodesender.model.Position;
import javafx.scene.paint.Color;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.file.Files;

import static org.assertj.core.api.Assertions.assertThat;

public class GcodeLinesTest {
    private static final Position UP = new Position(0, 0, 1);

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void brightness_shouldKeepALevelLineAtFullBrightness() {
        double result = GcodeLines.brightness(new Position(0, 0, 0), new Position(10, 5, 0), UP);

        assertThat(result).isEqualTo(1);
    }

    @Test
    public void brightness_shouldDarkenASlopeFacingAwayFromTheLight() {
        double towardsLight = GcodeLines.brightness(new Position(0, 0, 0), new Position(10, 0, -10), UP);
        double awayFromLight = GcodeLines.brightness(new Position(0, 0, 0), new Position(10, 0, 10), UP);

        assertThat(awayFromLight).isLessThan(towardsLight).isGreaterThan(0);
    }

    @Test
    public void brightness_shouldBeTheSameInBothDirectionsOfALine() {
        double forward = GcodeLines.brightness(new Position(0, 0, 0), new Position(10, 0, 4), UP);
        double backward = GcodeLines.brightness(new Position(10, 0, 4), new Position(0, 0, 0), UP);

        assertThat(backward).isEqualTo(forward);
    }

    @Test
    public void brightness_shouldNotShadeALineAlongTheToolAxis() {
        double result = GcodeLines.brightness(new Position(0, 0, 0), new Position(0, 0, -5), UP);

        assertThat(result).isEqualTo(1);
    }

    @Test
    public void brightness_shouldFollowTheToolAxisOfTurnedWork() {
        Position sideways = new Position(0, 1, 0);

        double result = GcodeLines.brightness(new Position(0, 0, 0), new Position(10, 0, 0), sideways);

        assertThat(result).isLessThan(1);
    }

    @Test
    public void load_shouldKeepSpindleSpeedColorsWhenShadingAProgramWithoutZ() throws Exception {
        File file = temporaryFolder.newFile("laser.gcode");
        Files.writeString(file.toPath(), "G21 G90\nG0 X0 Y0\nM4\nG1 X10 F1000 S100\nG1 X20 S1000\n");

        float[] unshaded = GcodeLines.load(file, palette(false)).vertices();
        float[] shaded = GcodeLines.load(file, palette(true)).vertices();

        assertThat(shaded).doesNotContain(Float.NaN).containsExactly(unshaded);
    }

    private static GcodeLines.Palette palette(boolean shaded) {
        return new GcodeLines.Palette(Color.YELLOW, Color.RED, Color.GREEN, Color.WHITE, Color.BLUE,
                Color.WHITE, Color.BLUE, shaded);
    }
}
