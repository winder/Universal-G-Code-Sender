package com.willwinder.universalgcodesender.fx.model;

import com.willwinder.universalgcodesender.gcode.GcodeState;
import com.willwinder.universalgcodesender.gcode.processors.Stats;
import com.willwinder.universalgcodesender.model.BackendAPI;
import com.willwinder.universalgcodesender.model.Position;
import com.willwinder.universalgcodesender.model.UnitUtils;
import com.willwinder.universalgcodesender.services.LookupService;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;

import java.io.File;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

public class GcodeWorkspaceContextTest {
    private MockedStatic<LookupService> lookupService;
    private Stats stats;
    private GcodeWorkspaceContext workspace;

    @Before
    public void setUp() {
        stats = new Stats();
        BackendAPI backend = mock(BackendAPI.class);
        when(backend.getGcodeStats()).thenReturn(stats);
        lookupService = mockStatic(LookupService.class);
        lookupService.when(() -> LookupService.lookup(BackendAPI.class)).thenReturn(backend);
        workspace = new GcodeWorkspaceContext(new File("test.gcode"));
    }

    @After
    public void tearDown() {
        lookupService.close();
    }

    @Test
    public void getBounds_shouldBeEmptyForAProgramWithoutMotion() {
        Optional<WorkspaceBounds> bounds = workspace.getBounds();

        assertThat(bounds).isEmpty();
    }

    @Test
    public void getBounds_shouldReturnTheExtentsOfTheProgram() throws Exception {
        moveTo(10, 20);
        moveTo(50, 60);

        Optional<WorkspaceBounds> bounds = workspace.getBounds();

        assertThat(bounds).contains(new WorkspaceBounds(10, 20, 50, 60));
    }

    @Test
    public void getBounds_shouldUseZeroForAnAxisThatIsNeverMoved() throws Exception {
        moveTo(10, Double.NaN);
        moveTo(50, Double.NaN);

        Optional<WorkspaceBounds> bounds = workspace.getBounds();

        assertThat(bounds).contains(new WorkspaceBounds(10, 0, 50, 0));
    }

    private void moveTo(double x, double y) throws Exception {
        GcodeState state = new GcodeState();
        state.isMetric = true;
        state.currentPoint = new Position(x, y, 0, UnitUtils.Units.MM);
        stats.processCommand("G0", state);
    }
}
