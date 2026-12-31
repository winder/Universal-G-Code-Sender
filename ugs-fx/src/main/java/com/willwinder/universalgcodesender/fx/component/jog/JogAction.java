/*
    Copyright 2025 Joacim Breiler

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

import com.willwinder.universalgcodesender.fx.actions.BaseAction;
import com.willwinder.universalgcodesender.fx.actions.ContinuousAction;
import static com.willwinder.universalgcodesender.fx.actions.LongPressMouseEventProxy.MOUSE_LONG_PRESSED;
import static com.willwinder.universalgcodesender.fx.actions.LongPressMouseEventProxy.MOUSE_LONG_RELEASE;
import com.willwinder.universalgcodesender.services.LookupService;
import com.willwinder.universalgcodesender.i18n.Localization;
import com.willwinder.universalgcodesender.model.BackendAPI;
import com.willwinder.universalgcodesender.model.PartialPosition;
import com.willwinder.universalgcodesender.model.UnitUtils;
import com.willwinder.universalgcodesender.services.JogService;
import com.willwinder.universalgcodesender.utils.ContinuousJogWorker;
import javafx.event.ActionEvent;
import javafx.scene.input.MouseEvent;

public class JogAction extends BaseAction implements ContinuousAction {
    // Shared by all jog actions
    private static ContinuousJogWorker sharedJogWorker;
    private static JogService sharedJogService;

    private final JogButtonEnum jogButtonEnum;
    private final BackendAPI backend;
    private final JogService jogService;
    private final ContinuousJogWorker continuousJogWorker;

    public JogAction(JogButtonEnum jogButtonEnum) {
        this(jogButtonEnum, LookupService.lookup(BackendAPI.class), getSharedJogService(), getSharedJogWorker());
    }

    JogAction(JogButtonEnum jogButtonEnum, BackendAPI backend, JogService jogService, ContinuousJogWorker continuousJogWorker) {
        super(jogButtonEnum.getLabel(), jogButtonEnum.getTitle(), Localization.getString("actions.category.jogging"), jogButtonEnum.getIconUrl());
        this.jogButtonEnum = jogButtonEnum;
        this.backend = backend;
        this.jogService = jogService;
        this.continuousJogWorker = continuousJogWorker;
    }

    private static JogService getSharedJogService() {
        if (sharedJogService == null) {
            sharedJogService = new JogService(LookupService.lookup(BackendAPI.class));
        }
        return sharedJogService;
    }

    private static ContinuousJogWorker getSharedJogWorker() {
        if (sharedJogWorker == null) {
            sharedJogWorker = new ContinuousJogWorker(LookupService.lookup(BackendAPI.class), getSharedJogService());
        }
        return sharedJogWorker;
    }

    @Override
    public String getId() {
        return super.getId() + jogButtonEnum.name();
    }

    @Override
    public void handleAction(ActionEvent event) {
        if (jogButtonEnum == JogButtonEnum.BUTTON_CANCEL) {
            continuousJogWorker.stop();
            jogService.cancelJog();
            return;
        }

        PartialPosition distance = getJogDistance();
        jogService.adjustManualLocation(distance, 1);
    }

    private PartialPosition getJogDistance() {
        PartialPosition.Builder builder = PartialPosition.builder(UnitUtils.Units.MM);

        if (jogButtonEnum.getX() != 0) {
            builder.setX(jogButtonEnum.getX() * jogService.getStepSizeXY());
        }

        if (jogButtonEnum.getY() != 0) {
            builder.setY(jogButtonEnum.getY() * jogService.getStepSizeXY());
        }

        if (jogButtonEnum.getZ() != 0) {
            builder.setZ(jogButtonEnum.getZ() * jogService.getStepSizeZ());
        }

        if (jogButtonEnum.getA() != 0) {
            builder.setA(jogButtonEnum.getA() * jogService.getStepSizeABC());
        }

        if (jogButtonEnum.getB() != 0) {
            builder.setB(jogButtonEnum.getB() * jogService.getStepSizeABC());
        }

        if (jogButtonEnum.getC() != 0) {
            builder.setC(jogButtonEnum.getC() * jogService.getStepSizeABC());
        }

        return builder.build();
    }

    @Override
    public boolean isContinuous() {
        return jogButtonEnum != JogButtonEnum.BUTTON_CANCEL
                && backend.isConnected()
                && backend.getController().getCapabilities().hasContinuousJogging();
    }

    @Override
    public void activate() {
        // Unlike the jog buttons, the shortcuts are not disabled when the machine can't be jogged
        if (jogService.canJog()) {
            startContinuousJog();
        }
    }

    @Override
    public void deactivate() {
        continuousJogWorker.stop();
    }

    private void startContinuousJog() {
        continuousJogWorker.setDirection(jogButtonEnum.getX(), jogButtonEnum.getY(), jogButtonEnum.getZ(), jogButtonEnum.getA(), jogButtonEnum.getB(), jogButtonEnum.getC());
        continuousJogWorker.start();
    }

    @Override
    public void handleMouseEvent(MouseEvent mouseEvent) {
        if (mouseEvent.getEventType() == MOUSE_LONG_PRESSED) {
            if (isContinuous()) {
                startContinuousJog();
            }
        } else if (continuousJogWorker.isWorking() && (mouseEvent.getEventType() == MouseEvent.MOUSE_RELEASED || mouseEvent.getEventType() == MOUSE_LONG_RELEASE)) {
            continuousJogWorker.stop();
        } else if (mouseEvent.getEventType() == MouseEvent.MOUSE_PRESSED) {
            handleAction(new ActionEvent());
        }
    }
}
