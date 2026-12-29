package com.willwinder.universalgcodesender.fx.component.visualizer.scene.renderables;

import com.willwinder.universalgcodesender.model.Position;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class GcodeLinesTest {
    private static final Position UP = new Position(0, 0, 1);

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
}
