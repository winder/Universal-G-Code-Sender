/*
    Copyright 2017-2026 Will Winder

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
package com.willwinder.ugs.platform.surfacescanner;

import com.willwinder.ugs.nbm.visualizer.shared.RenderableUtils;
import com.willwinder.ugs.nbp.lib.Mode;
import com.willwinder.ugs.nbp.lib.services.LocalizingService;
import com.willwinder.ugs.nbp.lib.services.TopComponentLocalizer;
import com.willwinder.ugs.platform.surfacescanner.renderable.AutoLevelPreview;
import com.willwinder.ugs.platform.surfacescanner.ui.AutoLevelerPanel;
import com.willwinder.ugs.platform.surfacescanner.ui.AutoLevelerToolbar;
import com.willwinder.universalgcodesender.i18n.Localization;
import com.willwinder.universalgcodesender.listeners.UGSEventListener;
import com.willwinder.universalgcodesender.model.BackendAPI;
import com.willwinder.universalgcodesender.model.UGSEvent;
import com.willwinder.universalgcodesender.model.events.ControllerStatusEvent;
import com.willwinder.universalgcodesender.model.events.FileState;
import com.willwinder.universalgcodesender.model.events.FileStateEvent;
import com.willwinder.universalgcodesender.model.events.ProbeEvent;
import com.willwinder.universalgcodesender.model.events.SettingChangedEvent;
import com.willwinder.universalgcodesender.services.LookupService;
import com.willwinder.universalgcodesender.utils.GUIHelpers;
import org.apache.commons.lang3.StringUtils;
import org.openide.awt.ActionID;
import org.openide.awt.ActionReference;
import org.openide.modules.OnStart;
import org.openide.util.Lookup;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

import java.awt.BorderLayout;
import java.awt.Dimension;

import static com.willwinder.ugs.nbp.lib.services.LocalizingService.lang;

@TopComponent.Description(preferredID = AutoLevelerTopComponent.preferredId)
@TopComponent.Registration(mode = Mode.RIGHT_TOP, openAtStartup = false)
@ActionID(category = AutoLevelerTopComponent.AutoLevelerCategory, id = AutoLevelerTopComponent.AutoLevelerActionId)
@ActionReference(path = LocalizingService.MENU_WINDOW_PLUGIN)
@TopComponent.OpenActionRegistration(
        displayName = "<Not localized:AutoLevelerTopComponent>",
        preferredID = AutoLevelerTopComponent.preferredId
)
public final class AutoLevelerTopComponent extends TopComponent implements UGSEventListener {
    /**
     * Renamed from AutoLevelerTopComponent so existing users lose the old
     * bottom-dock Windows2Local placement and pick up {@link Mode#RIGHT_TOP}.
     */
    public static final String preferredId = "AutoLevelerVerticalComponent";
    public static final String AutoLevelerTitle = Localization.getString("platform.window.autoleveler", lang);
    public static final String AutoLevelerActionId = "com.willwinder.ugs.platform.surfacescanner.AutoLevelerTopComponent";
    public static final String AutoLevelerCategory = LocalizingService.CATEGORY_WINDOW;
    private transient BackendAPI backend;
    private transient AutoLevelPreview autoLevelPreview;
    private transient SurfaceScanner scanner;
    private transient MeshLevelManager meshLevelManager;
    private transient AutoLevelerPanel autoLevelerPanel;
    private transient AutoLevelerSession session;
    private final SurfaceScannerListener previewListener = this::updatePreview;

    public AutoLevelerTopComponent() {
        setName(AutoLevelerTitle);
        // The window system will not restore a dock smaller than this minimum.
        // The content can be squeezed narrower than its natural minimum, so keep
        // this small or a narrowed panel opens wider on the next start.
        setMinimumSize(new Dimension(50, 50));
        // First open defaults to a tall side dock; the layout is optimized for portrait.
        setPreferredSize(new Dimension(150, 480));
    }

    @Override
    public void UGSEvent(UGSEvent evt) {
        if (evt instanceof ProbeEvent) {
            if (scanner == null) {
                return;
            }
            try {
                scanner.handleEvent((ProbeEvent) evt);
            } catch (Exception e) {
                // TODO make this error message more descriptive
                e.printStackTrace();
                GUIHelpers.displayErrorDialog(Localization.getString("autoleveler.probe-failed"));
            } finally {
                updatePreview();
            }
        } else if (evt instanceof SettingChangedEvent) {
            if (autoLevelerPanel != null) {
                autoLevelerPanel.setSettings(backend.getSettings().getAutoLevelSettings());
                autoLevelerPanel.setUnits(backend.getSettings().getPreferredUnits());
            }
            // Refresh preview so touch-plate thickness and other probe settings apply.
            updatePreview();
        } else if (evt instanceof FileStateEvent) {
            FileState fileState = ((FileStateEvent) evt).getFileState();
            if (fileState == FileState.OPENING_FILE && meshLevelManager != null) {
                // Opening or reloading a file resets the gcode parser and drops the surface
                // processor. Install it again from the points that are already sampled.
                meshLevelManager.reapply();
                updatePreview();
            }
        } else if (evt instanceof ControllerStatusEvent) {
            if (autoLevelerPanel != null) {
                boolean isIdle = (backend.isConnected() && backend.isIdle()) || !backend.isConnected();
                autoLevelerPanel.setEnabled(isIdle);
            }
        }
    }

    @Override
    public void componentOpened() {
        // Cleanup after renamed preferredId: close ghost instances which might get restored
        // from the old Windows2Local entry (bottom output dock).
        String id = WindowManager.getDefault().findTopComponentID(this);
        if (id != null && !StringUtils.equals(id, preferredId)) {
            close();
            return;
        }

        backend = LookupService.lookup(BackendAPI.class);
        backend.addUGSEventListener(this);

        session = Lookup.getDefault().lookup(AutoLevelerSession.class);
        if (session == null) {
            // Standalone test harnesses may not have the NetBeans lookup populated.
            session = new AutoLevelerSession();
        }
        session.initialize(backend);
        scanner = session.getScanner();
        meshLevelManager = session.getMeshLevelManager();
        // Keep the visualizer preview in sync with clear / test-data / capture.
        scanner.addListener(previewListener);

        if (autoLevelPreview == null) {
            autoLevelPreview = new AutoLevelPreview(Localization.getString("platform.visualizer.renderable.autolevel-preview"));
        }

        if (autoLevelerPanel == null) {
            initComponents();
        }
        updateSettingsAndRefresh();
    }

    @Override
    public void componentClosed() {
        // Keep sampled points and the active mesh-level processors so gcode
        // correction continues after the window is closed. Also keep listening
        // for file-open events so the processor can be reinstalled after a reload.
        if (scanner != null) {
            scanner.removeListener(previewListener);
        }
        if (autoLevelPreview != null) {
            RenderableUtils.removeRenderable(autoLevelPreview);
        }
    }

    @Override
    protected void componentHidden() {
        if (autoLevelPreview != null) {
            RenderableUtils.removeRenderable(autoLevelPreview);
        }
    }

    @Override
    protected void componentShowing() {
        if (autoLevelPreview != null) {
            RenderableUtils.registerRenderable(autoLevelPreview);
        }
    }

    private void updatePreview() {
        if (autoLevelPreview != null && scanner != null) {
            autoLevelPreview.updateSettings(
                    scanner.getProbeStartPositions(),
                    scanner.getScannedPoints(),
                    scanner.getProbeAreaMinZ(),
                    scanner.getTouchPlateThickness(),
                    backend.getSettings().getAutoLevelSettings().getZSurface()
            );
        }
    }

    /**
     * This method is called from within the constructor to initialize the form. WARNING: Do NOT modify this code. The
     * content of this method is always regenerated by the Form Editor.
     */
    private void initComponents() {
        autoLevelerPanel = new AutoLevelerPanel(scanner, meshLevelManager, autoLevelPreview, backend.getSettings().getAutoLevelSettings(), backend.getSettings().getPreferredUnits());
        autoLevelerPanel.addAutoLevelerPanelListener(this::updateSettingsAndRefresh);

        this.setLayout(new BorderLayout());
        this.add(new AutoLevelerToolbar(scanner), BorderLayout.NORTH);
        this.add(autoLevelerPanel, BorderLayout.CENTER);
    }

    private void updateSettingsAndRefresh() {
        // Update the settings
        backend.getSettings().getAutoLevelSettings().apply(autoLevelerPanel.getSettings());
        scanner.update(autoLevelerPanel.getMinPosition(), autoLevelerPanel.getMaxPosition());
        updatePreview();
    }

    @OnStart
    public static class Localizer extends TopComponentLocalizer {
        public Localizer() {
            super(AutoLevelerCategory, AutoLevelerActionId, AutoLevelerTitle);
        }
    }
}
