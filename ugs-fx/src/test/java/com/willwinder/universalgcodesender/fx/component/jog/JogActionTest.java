/*
    Copyright 2026 Joacim Breiler

    This file is part of Universal Gcode Sender (UGS).

    UGS is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    UGS is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with UGS.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.willwinder.universalgcodesender.fx.component.jog;

import com.willwinder.universalgcodesender.Capabilities;
import com.willwinder.universalgcodesender.CapabilitiesConstants;
import com.willwinder.universalgcodesender.IController;
import static com.willwinder.universalgcodesender.fx.actions.LongPressMouseEventProxy.MOUSE_LONG_PRESSED;
import com.willwinder.universalgcodesender.model.BackendAPI;
import com.willwinder.universalgcodesender.services.JogService;
import com.willwinder.universalgcodesender.utils.ContinuousJogWorker;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import static org.assertj.core.api.Assertions.assertThat;
import org.junit.Before;
import org.junit.Test;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class JogActionTest {
    private final BackendAPI backend = mock(BackendAPI.class);
    private final JogService jogService = mock(JogService.class);
    private final ContinuousJogWorker worker = mock(ContinuousJogWorker.class);
    private final Capabilities capabilities = new Capabilities();

    @Before
    public void setUp() {
        IController controller = mock(IController.class);
        when(controller.getCapabilities()).thenReturn(capabilities);
        when(backend.getController()).thenReturn(controller);
        when(backend.isConnected()).thenReturn(true);
    }

    @Test
    public void isContinuous_shouldBeTrueWhenControllerSupportsContinuousJogging() {
        capabilities.addCapability(CapabilitiesConstants.CONTINUOUS_JOGGING);

        boolean result = createAction(JogButtonEnum.BUTTON_XPOS).isContinuous();

        assertThat(result).isTrue();
    }

    @Test
    public void isContinuous_shouldBeFalseWhenControllerDoesNotSupportContinuousJogging() {
        capabilities.addCapability(CapabilitiesConstants.JOGGING);

        boolean result = createAction(JogButtonEnum.BUTTON_XPOS).isContinuous();

        assertThat(result).isFalse();
    }

    @Test
    public void isContinuous_shouldBeFalseWhenNotConnected() {
        when(backend.isConnected()).thenReturn(false);
        when(backend.getController()).thenReturn(null);

        boolean result = createAction(JogButtonEnum.BUTTON_XPOS).isContinuous();

        assertThat(result).isFalse();
    }

    @Test
    public void isContinuous_shouldBeFalseForCancel() {
        capabilities.addCapability(CapabilitiesConstants.CONTINUOUS_JOGGING);

        boolean result = createAction(JogButtonEnum.BUTTON_CANCEL).isContinuous();

        assertThat(result).isFalse();
    }

    @Test
    public void handleMouseEvent_shouldStartContinuousJogOnLongPress() {
        capabilities.addCapability(CapabilitiesConstants.CONTINUOUS_JOGGING);

        createAction(JogButtonEnum.BUTTON_XPOS).handleMouseEvent(createLongPress());

        verify(worker).start();
    }

    @Test
    public void handleMouseEvent_shouldNotStartContinuousJogWhenNotSupported() {
        createAction(JogButtonEnum.BUTTON_XPOS).handleMouseEvent(createLongPress());

        verify(worker, never()).start();
    }

    private JogAction createAction(JogButtonEnum button) {
        return new JogAction(button, backend, jogService, worker);
    }

    private static MouseEvent createLongPress() {
        return new MouseEvent(MOUSE_LONG_PRESSED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, false, false, false, null);
    }
}
