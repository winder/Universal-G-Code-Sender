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
package com.willwinder.universalgcodesender.fx.component.designer;

import com.willwinder.ugs.designer.actions.ChangeFontAction;
import com.willwinder.ugs.designer.actions.ChangeTextAction;
import com.willwinder.ugs.designer.actions.DepthAction;
import com.willwinder.ugs.designer.actions.MoveAction;
import com.willwinder.ugs.designer.actions.ResizeAction;
import com.willwinder.ugs.designer.actions.RotateAction;
import com.willwinder.ugs.designer.actions.UndoActionList;
import com.willwinder.ugs.designer.actions.UndoableAction;
import com.willwinder.ugs.designer.entities.Anchor;
import com.willwinder.ugs.designer.entities.Entity;
import com.willwinder.ugs.designer.entities.EntityListener;
import com.willwinder.ugs.designer.entities.EventType;
import com.willwinder.ugs.designer.entities.EntitySetting;
import com.willwinder.ugs.designer.entities.cuttable.Cuttable;
import com.willwinder.ugs.designer.entities.cuttable.CutType;
import com.willwinder.ugs.designer.entities.cuttable.Direction;
import com.willwinder.ugs.designer.entities.cuttable.IndexedSides;
import com.willwinder.ugs.designer.entities.cuttable.MeshModel;
import com.willwinder.ugs.designer.entities.cuttable.MeshStrategy;
import com.willwinder.ugs.designer.entities.cuttable.PlungeType;
import com.willwinder.ugs.designer.entities.cuttable.Rectangle;
import com.willwinder.ugs.designer.entities.cuttable.RotaryAxis;
import com.willwinder.ugs.designer.entities.cuttable.Text;
import com.willwinder.ugs.designer.entities.cuttable.ToolPathDirection;
import com.willwinder.ugs.designer.entities.selection.SelectionListener;
import com.willwinder.ugs.designer.entities.selection.SelectionManager;
import com.willwinder.ugs.designer.logic.ControllerFactory;
import com.willwinder.ugs.designer.model.Size;
import com.willwinder.universalgcodesender.fx.actions.Action;
import com.willwinder.universalgcodesender.fx.actions.DesignAlignBottomAction;
import com.willwinder.universalgcodesender.fx.actions.DesignAlignCenterAction;
import com.willwinder.universalgcodesender.fx.actions.DesignAlignLeftAction;
import com.willwinder.universalgcodesender.fx.actions.DesignAlignMiddleAction;
import com.willwinder.universalgcodesender.fx.actions.DesignAlignRightAction;
import com.willwinder.universalgcodesender.fx.actions.DesignAlignTopAction;
import com.willwinder.universalgcodesender.fx.actions.DesignBreakApartAction;
import com.willwinder.universalgcodesender.fx.actions.DesignFlipHorizontalAction;
import com.willwinder.universalgcodesender.fx.actions.DesignFlipVerticalAction;
import com.willwinder.universalgcodesender.fx.actions.DesignGroupAction;
import com.willwinder.universalgcodesender.fx.actions.DesignIntersectionAction;
import com.willwinder.universalgcodesender.fx.actions.DesignNestAction;
import com.willwinder.universalgcodesender.fx.actions.DesignOffsetAction;
import com.willwinder.universalgcodesender.fx.actions.DesignStitchAction;
import com.willwinder.universalgcodesender.fx.actions.DesignSubtractAction;
import com.willwinder.universalgcodesender.fx.actions.DesignUnionAction;
import com.willwinder.universalgcodesender.fx.component.CollapsibleTitledPane;
import com.willwinder.universalgcodesender.fx.component.InfoBox;
import com.willwinder.universalgcodesender.fx.control.ActionButton;
import com.willwinder.universalgcodesender.fx.control.SwitchButton;
import com.willwinder.universalgcodesender.fx.control.UnitTextField;
import com.willwinder.universalgcodesender.fx.helper.Colors;
import com.willwinder.universalgcodesender.fx.helper.SvgLoader;
import com.willwinder.universalgcodesender.fx.stage.ToolSettingsStage;
import com.willwinder.universalgcodesender.fx.service.ActionRegistry;
import com.willwinder.universalgcodesender.model.Unit;
import com.willwinder.universalgcodesender.utils.Debouncer;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Pos;
import javafx.collections.FXCollections;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListCell;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Button;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.util.Duration;

import java.awt.GraphicsEnvironment;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;
import java.util.stream.Stream;

/**
 * Floating panel that displays the entity settings common to all selected Cuttable
 * entities, and applies edits to the entire selection. Hidden when no Cuttable is
 * selected.
 */
public class EntitySettingsPanel extends VBox {
    private static final List<EntitySetting> SPECIAL_KEYS = List.of(
            EntitySetting.TEXT,
            EntitySetting.FONT_FAMILY);

    private static final List<Class<? extends Action>> ALIGN_ACTIONS = List.of(
            DesignAlignLeftAction.class,
            DesignAlignCenterAction.class,
            DesignAlignRightAction.class,
            DesignAlignTopAction.class,
            DesignAlignMiddleAction.class,
            DesignAlignBottomAction.class);

    private static final List<Class<? extends Action>> COMBINE_ACTIONS = List.of(
            DesignUnionAction.class,
            DesignSubtractAction.class,
            DesignIntersectionAction.class,
            DesignBreakApartAction.class,
            DesignOffsetAction.class,
            DesignNestAction.class,
            DesignStitchAction.class,
            DesignGroupAction.class);

    private static final List<EntitySetting> TRANSFORM_KEYS = List.of(
            EntitySetting.POSITION_X,
            EntitySetting.POSITION_Y,
            EntitySetting.WIDTH,
            EntitySetting.HEIGHT,
            EntitySetting.ROTATION,
            EntitySetting.CORNER_RADIUS);

    private static final List<EntitySetting> RASTER_KEYS = List.of(
            EntitySetting.RASTER_POWER_CURVE,
            EntitySetting.RASTER_LEVELS,
            EntitySetting.RASTER_INVERT);

    /**
     * The cut settings that do not apply to a model carved around a rotary axis, where the depth
     * follows from the model and the stock and the lines always run along the rotary axis.
     */
    private static final List<EntitySetting> NON_ROTARY_CUT_KEYS = List.of(
            EntitySetting.START_DEPTH,
            EntitySetting.TARGET_DEPTH,
            EntitySetting.TOOL_PATH_ANGLE);

    /**
     * The cut settings of 3D models, which come from the models rather than the cut type. The
     * strategy takes the place of the roughing switch of other height maps.
     */
    private static final List<EntitySetting> MESH_CUT_KEYS = List.of(
            EntitySetting.MESH_STRATEGY,
            EntitySetting.ROTARY_INDEXED_SIDES);

    /**
     * The rotary axis to carve 3D models around and its stock, which come from the models rather
     * than the cut type.
     */
    private static final List<EntitySetting> ROTARY_CUT_KEYS = List.of(
            EntitySetting.ROTARY_AXIS,
            EntitySetting.ROTARY_STOCK_DIAMETER);

    private static final double QUARTER_TURN = 90;

    private static final List<EntitySetting> CUT_KEYS = List.of(
            EntitySetting.CUT_TYPE,
            EntitySetting.ROTARY_AXIS,
            EntitySetting.ROTARY_STOCK_DIAMETER,
            EntitySetting.START_DEPTH,
            EntitySetting.TARGET_DEPTH,
            EntitySetting.SPINDLE_SPEED,
            EntitySetting.FEED_RATE,
            EntitySetting.PASSES,
            EntitySetting.LEAD_IN_PERCENT,
            EntitySetting.TOOL_PATH_ANGLE,
            EntitySetting.DIRECTION,
            EntitySetting.TOOL_PATH_DIRECTION,
            EntitySetting.PLUNGE_TYPE,
            EntitySetting.ROUGHING,
            EntitySetting.MESH_STRATEGY,
            EntitySetting.ROTARY_INDEXED_SIDES,
            EntitySetting.FINISHING_PASS,
            EntitySetting.STOCK_TO_LEAVE,
            EntitySetting.FINISHING_PASS_DIRECTION,
            EntitySetting.TABS,
            EntitySetting.TAB_COUNT);

    // Pure transforms never change the set of controls, so they only need a cheap value refresh
    // rather than a full (and, during a drag, sluggish) structural rebuild.
    private static final EnumSet<EventType> TRANSFORM_EVENTS = EnumSet.of(
            EventType.MOVED, EventType.RESIZED, EventType.ROTATED);
    public static final int SPACING = 12;
    private static final int ARRANGE_ICON_SIZE = 16;
    private static final double ARRANGE_BUTTON_GAP = 4;
    private static final String MIXED_VALUE_PROMPT = "—";

    /**
     * Whether each section is expanded, by title. Kept for the session so a section stays
     * collapsed when the panel is rebuilt for another selection.
     */
    private static final Map<String, Boolean> SECTION_EXPANDED = new HashMap<>();

    private final SelectionManager selectionManager;
    private final BooleanProperty aspectRatioLocked = new SimpleBooleanProperty(false);
    private final Map<Entity, Double> aspectRatios = new HashMap<>();
    /**
     * The size of the selection and the depth of its 3D models when the aspect ratio was captured,
     * which the depths follow the size from while the aspect ratio is locked.
     */
    private final Map<Entity, Size> aspectSizes = new HashMap<>();
    private final Map<MeshModel, Double> aspectDepths = new HashMap<>();
    /**
     * Shared across all rows so every label grows to the width of the longest label. Kept for the
     * lifetime of the panel (not per rebuild) so labels don't collapse and re-grow on every event.
     */
    private final DoubleProperty labelWidth = new SimpleDoubleProperty(0);

    /**
     * Per-field updaters that re-read the current entity values into the existing controls, rebuilt
     * alongside the rows. Used to refresh values during transforms without recreating the UI.
     */
    private final List<Runnable> valueRefreshers = new ArrayList<>();
    private final EditGuard editGuard = new EditGuard();
    private final EntitySettingsControlFactory controls = new EntitySettingsControlFactory(editGuard, valueRefreshers::add);

    /**
     * Coalesce a burst of transform events (e.g. during a drag) into a single value refresh on the
     * next pulse, so we update the fields at most once per frame instead of once per event.
     */
    private final Debouncer valueRefresh = new Debouncer(Platform::runLater, () -> valueRefreshers.forEach(Runnable::run));
    private Anchor positionAnchor = Anchor.BOTTOM_LEFT;

    /**
     * Whether the reach of the current tool is unknown, kept up to date with the tool settings.
     */
    private final BooleanProperty toolReachUnknown = new SimpleBooleanProperty(false);
    private final Debouncer toolReachRefresh = new Debouncer(Platform::runLater, this::updateToolReachUnknown);

    public EntitySettingsPanel() {
        getStyleClass().add("entity-settings-panel");
        setSpacing(12);
        setPadding(new javafx.geometry.Insets(12));

        this.selectionManager = ControllerFactory.getController().getSelectionManager();
        SelectionListener selectionListener = _ -> Platform.runLater(this::rebuild);
        selectionManager.addSelectionListener(selectionListener);

        // Refresh values (not structure) when the entities themselves change.
        EntityListener entityListener = event -> {
            if (editGuard.isActive()) return;
            if (TRANSFORM_EVENTS.contains(event.getType())) {
                valueRefresh.call();
            } else if (event.getType() == EventType.SETTINGS_CHANGED) {
                Platform.runLater(this::rebuild);
            }
        };
        ControllerFactory.getController().getModel().getRootEntity().addListener(entityListener);
        selectionManager.addListener(entityListener);

        updateToolReachUnknown();
        ControllerFactory.getController().getSettings().addListener(toolReachRefresh::call);

        rebuild();
    }

    private void updateToolReachUnknown() {
        toolReachUnknown.set(!ControllerFactory.getController().getSettings().hasToolReach());
    }

    /**
     * Points out that an indexed finish is cut without knowing how deep the tool can go before its
     * holder hits the stock. Only shown while the tool reach is missing.
     */
    private Region toolReachWarning(DoubleProperty labelWidth) {
        InfoBox warning = new InfoBox("The tool reach is not set, so the tool holder could hit the stock. Click to set it in the tool settings.");
        warning.setOnAction(() -> new ToolSettingsStage(getScene().getWindow(), ControllerFactory.getController()).show());
        EntitySettingsRow row = new EntitySettingsRow(labelWidth, "", warning, true);
        row.visibleProperty().bind(toolReachUnknown);
        row.managedProperty().bind(toolReachUnknown);
        return row;
    }

    private void rebuild() {
        List<Entity> selection = selectionManager.getSelection();
        List<Cuttable> cuttables = selection.stream()
                .filter(Cuttable.class::isInstance)
                .map(Cuttable.class::cast)
                .toList();

        getChildren().clear();
        valueRefreshers.clear();
        if (selection.isEmpty()) {
            Label placeholder = new Label("Select a shape to edit its properties.");
            placeholder.setWrapText(true);
            getChildren().add(placeholder);
            return;
        }

        getChildren().add(section("Arrange", buildArrangeRows(labelWidth)));
        if (cuttables.isEmpty()) {
            return;
        }

        Set<EntitySetting> common = intersection(cuttables);

        VBox transformRows = buildRows(TRANSFORM_KEYS, common, cuttables, labelWidth);
        if (!transformRows.getChildren().isEmpty()) {
            getChildren().add(section("Transform", transformRows));
        }

        VBox textRows = buildTextRows(common, cuttables, labelWidth);
        if (!textRows.getChildren().isEmpty()) {
            getChildren().add(section("Text", textRows));
        }

        VBox rasterRows = buildRows(RASTER_KEYS, common, cuttables, labelWidth);
        if (!rasterRows.getChildren().isEmpty()) {
            getChildren().add(section("Raster", rasterRows));
        }

        VBox modelRows = buildModelRows(common, cuttables, labelWidth);
        if (!modelRows.getChildren().isEmpty()) {
            getChildren().add(section("3D model", modelRows));
        }

        // Which cut settings apply is decided by the cut type alone, as in the classic designer.
        Set<EntitySetting> cutSettings = commonCutTypeSettings(cuttables);
        if (cuttables.stream().noneMatch(Cuttable::hasTabs)) {
            cutSettings.remove(EntitySetting.TAB_COUNT);
        }
        if (cuttables.stream().anyMatch(EntitySettingsPanel::isRotaryModel)) {
            NON_ROTARY_CUT_KEYS.forEach(cutSettings::remove);
        }
        if (!modelsWithDepth(cuttables).isEmpty()) {
            cutSettings.remove(EntitySetting.TARGET_DEPTH);
        }
        if (cutSettings.contains(EntitySetting.ROUGHING) && common.contains(EntitySetting.MESH_STRATEGY)) {
            cutSettings.remove(EntitySetting.ROUGHING);
            MESH_CUT_KEYS.stream().filter(common::contains).forEach(cutSettings::add);
        }
        ROTARY_CUT_KEYS.stream().filter(common::contains).forEach(cutSettings::add);
        boolean finishing = cutSettings.contains(EntitySetting.FINISHING_PASS) && cuttables.stream().anyMatch(Cuttable::isFinishingPass);
        boolean roughing = (cutSettings.contains(EntitySetting.ROUGHING) || cutSettings.contains(EntitySetting.MESH_STRATEGY))
                && cuttables.stream().anyMatch(EntitySettingsPanel::isRoughing);
        if (!finishing) {
            cutSettings.remove(EntitySetting.FINISHING_PASS_DIRECTION);
        }
        // Stock to leave only matters when a later pass clears it, by either a finishing pass or roughing.
        if (!finishing && !roughing) {
            cutSettings.remove(EntitySetting.STOCK_TO_LEAVE);
        }
        VBox cutRows = buildRows(CUT_KEYS, cutSettings, cuttables, labelWidth);
        if (cutSettings.contains(EntitySetting.ROTARY_INDEXED_SIDES)) {
            cutRows.getChildren().add(toolReachWarning(labelWidth));
        }
        if (!cutRows.getChildren().isEmpty()) {
            getChildren().add(section("Cut", cutRows));
        }
    }

    private static CollapsibleTitledPane section(String title, Node content) {
        CollapsibleTitledPane pane = new CollapsibleTitledPane(title, content);
        pane.expandedProperty().set(SECTION_EXPANDED.getOrDefault(title, true));
        pane.expandedProperty().addListener((_, _, expanded) -> SECTION_EXPANDED.put(title, expanded));
        return pane;
    }

    /**
     * The alignment and combining operations on the selection. Each action enables itself from
     * the selection, so the rows only lay them out.
     */
    private VBox buildArrangeRows(DoubleProperty labelWidth) {
        VBox rows = new VBox(SPACING);
        rows.getChildren().add(new EntitySettingsRow(labelWidth, "Align", actionStrip(ALIGN_ACTIONS), true));
        rows.getChildren().add(new EntitySettingsRow(labelWidth, "Combine", actionStrip(COMBINE_ACTIONS), true));
        return rows;
    }

    private static FlowPane actionStrip(List<Class<? extends Action>> actionClasses) {
        FlowPane strip = new FlowPane(ARRANGE_BUTTON_GAP, ARRANGE_BUTTON_GAP);
        strip.setAlignment(Pos.CENTER_LEFT);
        actionClasses.stream()
                .map(actionClass -> ActionRegistry.getInstance().getAction(actionClass.getCanonicalName()))
                .flatMap(Optional::stream)
                .forEach(action -> {
                    ActionButton button = new ActionButton(action, ARRANGE_ICON_SIZE, false);
                    button.getStyleClass().add("arrange-button");
                    strip.getChildren().add(button);
                });
        return strip;
    }

    private static boolean isRotaryModel(Cuttable cuttable) {
        return cuttable instanceof MeshModel model && model.isRotary();
    }

    /**
     * The selected 3D models when all of the selection is 3D models. Their depth is a size like
     * their width and height, and is edited with them instead of as a cut setting.
     */
    private static List<MeshModel> modelsWithDepth(List<Cuttable> cuttables) {
        boolean allModels = cuttables.stream().allMatch(MeshModel.class::isInstance);
        return allModels ? cuttables.stream().map(MeshModel.class::cast).toList() : List.of();
    }

    /**
     * Moves the start depth of a 3D model without changing how deep the model is.
     */
    private static void setStartDepth(Cuttable cuttable, double startDepth) {
        if (cuttable instanceof MeshModel model) {
            double depth = model.getDepth();
            model.setStartDepth(startDepth);
            model.setDepth(depth);
        } else {
            cuttable.setStartDepth(startDepth);
        }
    }

    /**
     * The alignment of the selected 3D models. The rows are only shown when every selected entity
     * is a 3D model.
     */
    private VBox buildModelRows(Set<EntitySetting> common, List<Cuttable> cuttables, DoubleProperty labelWidth) {
        VBox rows = new VBox(SPACING);
        if (!common.contains(EntitySetting.ROTARY_AXIS)) {
            return rows;
        }

        List<MeshModel> models = cuttables.stream().map(MeshModel.class::cast).toList();
        rows.getChildren().addAll(
                modelRotationRow(EntitySetting.MODEL_ROTATION_X, "X", MeshModel::getRotationX, MeshModel::setRotationX, models, labelWidth),
                modelRotationRow(EntitySetting.MODEL_ROTATION_Y, "Y", MeshModel::getRotationY, MeshModel::setRotationY, models, labelWidth),
                modelRotationRow(EntitySetting.MODEL_ROTATION_Z, "Z", MeshModel::getRotationZ, MeshModel::setRotationZ, models, labelWidth));
        return rows;
    }

    private EntitySettingsRowGroup modelRotationRow(EntitySetting setting, String axisName,
                                                    ToDoubleFunction<MeshModel> getter,
                                                    EntitySettingsControlFactory.DoubleSetter<MeshModel> setter,
                                                    List<MeshModel> models, DoubleProperty labelWidth) {
        UnitTextField field = controls.doubleField(getter, setter, models, Unit.DEGREE);
        EntitySettingsRow row = new EntitySettingsRow(labelWidth, setting.getLabel(), field);

        Button quarterTurnButton = new Button("+" + (int) QUARTER_TURN + "°");
        quarterTurnButton.getStyleClass().add("flip-button");
        Tooltip tooltip = new Tooltip("Rotate the model " + (int) QUARTER_TURN + "° around the " + axisName + " axis");
        tooltip.setShowDelay(Duration.millis(100));
        quarterTurnButton.setTooltip(tooltip);
        quarterTurnButton.setOnAction(_ -> turnQuarter(models, getter, setter, setting));
        return new EntitySettingsRowGroup(quarterTurnButton, row);
    }

    private static void turnQuarter(List<MeshModel> models, ToDoubleFunction<MeshModel> getter,
                                    EntitySettingsControlFactory.DoubleSetter<MeshModel> setter, EntitySetting setting) {
        Map<MeshModel, Double> before = new HashMap<>();
        models.forEach(model -> before.put(model, getter.applyAsDouble(model)));
        UndoableAction action = new UndoableAction() {
            @Override
            public void redo() {
                before.forEach((model, rotation) -> setter.set(model, (rotation + QUARTER_TURN) % 360));
            }

            @Override
            public void undo() {
                before.forEach(setter::set);
            }

            @Override
            public String toString() {
                return "Change " + setting.getLabel();
            }
        };
        action.redo();
        ControllerFactory.getController().getUndoManager().addAction(action);
    }

    private static boolean isRoughing(Cuttable cuttable) {
        return cuttable.getEntitySetting(EntitySetting.ROUGHING)
                .map(Boolean.class::cast)
                .orElse(Boolean.FALSE);
    }

    private static Set<EntitySetting> intersection(List<Cuttable> cuttables) {
        return intersect(cuttables.stream().map(Cuttable::getSettings));
    }

    private static Set<EntitySetting> commonCutTypeSettings(List<Cuttable> cuttables) {
        return intersect(cuttables.stream().map(cuttable -> cuttable.getCutType().getSettings()));
    }

    private static Set<EntitySetting> intersect(Stream<? extends Collection<EntitySetting>> settings) {
        return settings
                .<Set<EntitySetting>>map(LinkedHashSet::new)
                .reduce((accumulated, next) -> {
                    accumulated.retainAll(next);
                    return accumulated;
                })
                .orElseGet(LinkedHashSet::new);
    }

    private VBox buildRows(List<EntitySetting> keys, Set<EntitySetting> common, List<Cuttable> cuttables, DoubleProperty labelWidth) {
        TransformTarget target = transformTarget(cuttables);
        boolean groupPosition = common.contains(EntitySetting.POSITION_X) && common.contains(EntitySetting.POSITION_Y);
        boolean positionGroupAdded = false;
        boolean groupSize = common.contains(EntitySetting.WIDTH) && common.contains(EntitySetting.HEIGHT);
        boolean sizeGroupAdded = false;

        VBox rows = new VBox(SPACING);
        for (EntitySetting key : keys) {
            if (!common.contains(key)) continue;

            // Group X and Y into a single block so the anchor selector can sit to the right of both
            // rows. The block takes the position of whichever key comes first.
            if (groupPosition && (key == EntitySetting.POSITION_X || key == EntitySetting.POSITION_Y)) {
                if (!positionGroupAdded) {
                    rows.getChildren().add(buildPositionGroup(target, labelWidth));
                    positionGroupAdded = true;
                }
                continue;
            }

            // Group width and height into a single block so the aspect-ratio lock can sit to the
            // right of both rows. The block takes the position of whichever key comes first.
            if (groupSize && (key == EntitySetting.WIDTH || key == EntitySetting.HEIGHT)) {
                if (!sizeGroupAdded) {
                    rows.getChildren().add(buildSizeGroup(target, modelsWithDepth(cuttables), labelWidth));
                    sizeGroupAdded = true;
                }
                continue;
            }

            // Put the flip buttons to the right of the rotation field.
            if (key == EntitySetting.ROTATION) {
                rows.getChildren().add(buildRotationGroup(target, labelWidth));
                continue;
            }

            Region control = buildControl(key, cuttables);
            if (control != null) {
                boolean isCurve = key == EntitySetting.RASTER_POWER_CURVE;
                EntitySettingsRow row = new EntitySettingsRow(labelWidth, key.getLabel(), control, isCurve);
                if (isCurve) {
                    row.setAlignment(Pos.TOP_LEFT);
                }
                rows.getChildren().add(row);
            }
        }
        return rows;
    }

    /**
     * A single selected entity is edited directly. A group or several entities are edited through
     * the selection as a whole, so the fields show the bounds of the selection rather than the
     * mixed values of its members, and the undo actions apply to the members that were selected.
     */
    private TransformTarget transformTarget(List<Cuttable> cuttables) {
        if (cuttables.size() == 1) {
            return new TransformTarget(cuttables.getFirst(), null);
        }
        return new TransformTarget(selectionManager, new ArrayList<>(selectionManager.getSelection()));
    }

    /**
     * The text and font of the selected text entities. The keys are only common when every
     * selected entity is a text, so the rows are absent for mixed selections.
     */
    private VBox buildTextRows(Set<EntitySetting> common, List<Cuttable> cuttables, DoubleProperty labelWidth) {
        VBox rows = new VBox(SPACING);
        List<Text> texts = cuttables.stream()
                .filter(Text.class::isInstance)
                .map(Text.class::cast)
                .toList();
        for (EntitySetting key : SPECIAL_KEYS) {
            if (!common.contains(key) || texts.isEmpty()) {
                continue;
            }
            Region control = switch (key) {
                case TEXT -> textControl(texts);
                case FONT_FAMILY -> fontControl(texts);
                default -> null;
            };
            if (control != null) {
                rows.getChildren().add(new EntitySettingsRow(labelWidth, key.getLabel(), control));
            }
        }
        return rows;
    }

    private TextField textControl(List<Text> texts) {
        String shared = sharedValue(texts, Text::getText);
        TextField field = new TextField(shared == null ? "" : shared);
        field.setPromptText(shared == null ? MIXED_VALUE_PROMPT : "");
        Runnable commit = () -> {
            String value = field.getText();
            if (value == null || (shared == null && value.isEmpty())) {
                return;
            }
            applyTextChange(texts, text -> value.equals(text.getText()) ? null : new ChangeTextAction(text, value));
        };
        field.setOnAction(_ -> commit.run());
        field.focusedProperty().addListener((_, _, isFocused) -> {
            if (Boolean.FALSE.equals(isFocused)) {
                commit.run();
            }
        });
        return field;
    }

    private ComboBox<String> fontControl(List<Text> texts) {
        ComboBox<String> combo = new ComboBox<>(FXCollections.observableArrayList(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        combo.setMaxWidth(Double.MAX_VALUE);
        combo.setCellFactory(_ -> new FontListCell());
        combo.setButtonCell(new FontListCell());
        String shared = sharedValue(texts, Text::getFontFamily);
        combo.setValue(shared);
        combo.setPromptText(shared == null ? MIXED_VALUE_PROMPT : "");
        combo.valueProperty().addListener((_, oldValue, newValue) -> {
            if (newValue != null && !newValue.equals(oldValue)) {
                applyTextChange(texts, text -> newValue.equals(text.getFontFamily()) ? null : new ChangeFontAction(text, newValue));
            }
        });
        return combo;
    }

    private static <T> T sharedValue(List<Text> texts, Function<Text, T> getter) {
        List<T> distinct = texts.stream().map(getter).distinct().toList();
        return distinct.size() == 1 ? distinct.getFirst() : null;
    }

    /**
     * Applies one change per text that actually changes and records them as a single undo step.
     */
    private void applyTextChange(List<Text> texts, Function<Text, UndoableAction> actionFor) {
        List<UndoableAction> actions = texts.stream().map(actionFor).filter(Objects::nonNull).toList();
        if (actions.isEmpty()) {
            return;
        }
        editGuard.run(() -> actions.forEach(UndoableAction::redo));
        ControllerFactory.getController().getUndoManager().addAction(new UndoableAction() {
            @Override
            public void redo() {
                actions.forEach(UndoableAction::redo);
            }

            @Override
            public void undo() {
                actions.forEach(UndoableAction::undo);
            }
        });
    }

    /**
     * Shows each font family in its own face so the list can be browsed by look.
     */
    private static final class FontListCell extends ListCell<String> {
        @Override
        protected void updateItem(String family, boolean empty) {
            super.updateItem(family, empty);
            if (empty || family == null) {
                setText(null);
                setFont(Font.getDefault());
                return;
            }
            setText(family);
            setFont(Font.font(family, Font.getDefault().getSize()));
        }
    }

    private EntitySettingsRowGroup buildPositionGroup(TransformTarget target, DoubleProperty labelWidth) {
        List<Entity> entities = target.entities;
        UnitTextField xField = controls.doubleField(
                e -> e.getPosition(positionAnchor).getX(),
                (entity, v) -> entity.setPosition(positionAnchor,
                        new java.awt.geom.Point2D.Double(v, entity.getPosition(positionAnchor).getY())),
                entities, Unit.MM, target.moveUndo(true));

        UnitTextField yField = controls.doubleField(
                e -> e.getPosition(positionAnchor).getY(),
                (entity, v) -> entity.setPosition(positionAnchor,
                        new java.awt.geom.Point2D.Double(entity.getPosition(positionAnchor).getX(), v)),
                entities, Unit.MM, target.moveUndo(false));

        // Changing the anchor only changes which point X/Y refer to; the entity does not move, so
        // just refresh the displayed values to the new reference point.
        AnchorSelector anchorSelector = new AnchorSelector();
        anchorSelector.setAnchor(positionAnchor);
        anchorSelector.anchorProperty().addListener((_, _, newAnchor) -> {
            positionAnchor = newAnchor;
            refreshFieldValue(xField, entities, e -> e.getPosition(newAnchor).getX());
            refreshFieldValue(yField, entities, e -> e.getPosition(newAnchor).getY());
        });

        EntitySettingsRow xRow = new EntitySettingsRow(labelWidth, EntitySetting.POSITION_X.getLabel(), xField);
        EntitySettingsRow yRow = new EntitySettingsRow(labelWidth, EntitySetting.POSITION_Y.getLabel(), yField);
        return new EntitySettingsRowGroup(anchorSelector, xRow, yRow);
    }

    private EntitySettingsRowGroup buildRotationGroup(TransformTarget target, DoubleProperty labelWidth) {
        UnitTextField rotationField = controls.doubleField(Entity::getRotation, Entity::setRotation,
                target.entities, Unit.DEGREE, target.rotateUndo());
        EntitySettingsRow rotationRow = new EntitySettingsRow(labelWidth, EntitySetting.ROTATION.getLabel(), rotationField);

        HBox flipButtons = new HBox(4,
                createFlipButton(new DesignFlipHorizontalAction()),
                createFlipButton(new DesignFlipVerticalAction()));
        flipButtons.setAlignment(Pos.CENTER_LEFT);
        return new EntitySettingsRowGroup(flipButtons, rotationRow);
    }

    private ActionButton createFlipButton(Action action) {
        ActionButton button = new ActionButton(action, 16, false);
        button.getStyleClass().add("flip-button");
        return button;
    }

    private void refreshFieldValue(UnitTextField field, List<Entity> entities, ToDoubleFunction<Entity> getter) {
        editGuard.run(() -> field.setValue(getter.applyAsDouble(entities.getFirst())));
    }

    private EntitySettingsRowGroup buildSizeGroup(TransformTarget target, List<MeshModel> models, DoubleProperty labelWidth) {
        List<Entity> entities = target.entities;
        captureAspectRatios(entities, models);

        UnitTextField widthField = controls.doubleField(
                e -> e.getSize().getWidth(),
                (entity, v) -> applySize(entity, v, true),
                entities, Unit.MM, target.resizeUndo(true));

        UnitTextField heightField = controls.doubleField(
                e -> e.getSize().getHeight(),
                (entity, v) -> applySize(entity, v, false),
                entities, Unit.MM, target.resizeUndo(false));

        // When locked, editing one dimension resizes the other in the model. Mirror that change in
        // the sibling field so its displayed value stays correct while typing.
        widthField.unitValueProperty().addListener((_, _, _) ->
                syncSibling(heightField, e -> e.getSize().getHeight(), entities));
        heightField.unitValueProperty().addListener((_, _, _) ->
                syncSibling(widthField, e -> e.getSize().getWidth(), entities));

        EntitySettingsRow widthRow = new EntitySettingsRow(labelWidth, EntitySetting.WIDTH.getLabel(), widthField);
        EntitySettingsRow heightRow = new EntitySettingsRow(labelWidth, EntitySetting.HEIGHT.getLabel(), heightField);
        if (models.isEmpty()) {
            return new EntitySettingsRowGroup(createAspectRatioLock(entities, models), widthRow, heightRow);
        }

        Entity entity = entities.getFirst();
        UnitTextField depthField = controls.doubleField(
                MeshModel::getDepth,
                (model, v) -> applyDepth(entity, model, v),
                models, Unit.MM);
        widthField.unitValueProperty().addListener((_, _, _) -> syncSibling(depthField, MeshModel::getDepth, models));
        heightField.unitValueProperty().addListener((_, _, _) -> syncSibling(depthField, MeshModel::getDepth, models));
        depthField.unitValueProperty().addListener((_, _, _) -> {
            syncSibling(widthField, e -> e.getSize().getWidth(), entities);
            syncSibling(heightField, e -> e.getSize().getHeight(), entities);
        });
        EntitySettingsRow depthRow = new EntitySettingsRow(labelWidth, "Depth", depthField);
        return new EntitySettingsRowGroup(createAspectRatioLock(entities, models), widthRow, heightRow, depthRow);
    }

    private ToggleButton createAspectRatioLock(List<Entity> entities, List<MeshModel> models) {
        ToggleButton toggle = new ToggleButton();
        toggle.getStyleClass().add("aspect-ratio-lock");
        toggle.setMaxHeight(Double.MAX_VALUE);
        SvgLoader.loadImageIcon("icons/lock.svg", 16, Colors.BLACKISH).ifPresent(toggle::setGraphic);

        Tooltip tooltip = new Tooltip("Lock aspect ratio");
        tooltip.setShowDelay(Duration.millis(100));
        toggle.setTooltip(tooltip);

        // The toggle is recreated on every rebuild, so keep the on/off state on the panel and just
        // reflect it here. A one-way listener (living on the toggle, not the panel property) avoids
        // leaking listeners across rebuilds. Re-capture the ratios whenever it is switched on so it
        // uses the sizes as they currently are.
        toggle.setSelected(aspectRatioLocked.get());
        toggle.selectedProperty().addListener((_, _, isSelected) -> {
            aspectRatioLocked.set(isSelected);
            if (isSelected) {
                captureAspectRatios(entities, models);
            }
        });
        return toggle;
    }

    private void captureAspectRatios(List<Entity> entities, List<MeshModel> models) {
        aspectRatios.clear();
        aspectSizes.clear();
        aspectDepths.clear();
        for (Entity entity : entities) {
            double width = entity.getSize().getWidth();
            if (width > 0) {
                aspectRatios.put(entity, entity.getSize().getHeight() / width);
                aspectSizes.put(entity, entity.getSize());
            }
        }
        models.forEach(model -> aspectDepths.put(model, model.getDepth()));
    }

    private boolean isAspectRatioLocked(Entity entity) {
        Double ratio = aspectRatios.get(entity);
        return aspectRatioLocked.get() && ratio != null && ratio > 0;
    }

    private void applySize(Entity entity, double value, boolean isWidth) {
        Size size = entity.getSize();
        if (isAspectRatioLocked(entity)) {
            double ratio = aspectRatios.get(entity);
            entity.setSize(isWidth ? new Size(value, value * ratio) : new Size(value / ratio, value));
            lockedDepths(entity, value, isWidth).forEach(MeshModel::setDepth);
        } else if (isWidth) {
            entity.setSize(new Size(value, size.getHeight()));
        } else {
            entity.setSize(new Size(size.getWidth(), value));
        }
    }

    /**
     * The depths of the 3D models that go with a width or height of the selection while the aspect
     * ratio is locked.
     */
    private Map<MeshModel, Double> lockedDepths(Entity entity, double value, boolean isWidth) {
        Size size = aspectSizes.get(entity);
        double scale = value / (isWidth ? size.getWidth() : size.getHeight());
        Map<MeshModel, Double> depths = new HashMap<>();
        aspectDepths.forEach((model, depth) -> depths.put(model, depth * scale));
        return depths;
    }

    /**
     * Sets the depth of a 3D model. While the aspect ratio is locked the width and height of a
     * single selected model follow its depth. With several models selected they have depths of
     * their own, which the size of the selection as a whole can not follow.
     */
    private void applyDepth(Entity entity, MeshModel model, double value) {
        Double depth = aspectDepths.get(model);
        if (isAspectRatioLocked(entity) && aspectDepths.size() == 1 && depth != null && depth > 0) {
            Size size = aspectSizes.get(entity);
            entity.setSize(new Size(size.getWidth() * value / depth, size.getHeight() * value / depth));
        }
        model.setDepth(value);
    }

    private <T> void syncSibling(UnitTextField sibling, ToDoubleFunction<T> getter, List<T> entities) {
        if (editGuard.isActive() || !aspectRatioLocked.get()) {
            return;
        }
        editGuard.run(() -> sibling.setValue(getter.applyAsDouble(entities.getFirst())));
    }

    private Region buildControl(EntitySetting key, List<Cuttable> entities) {
        return switch (key) {
            case POSITION_X -> controls.doubleField(
                    e -> e.getPosition().getX(),
                    (entity, v) -> entity.setPosition(new java.awt.geom.Point2D.Double(v, entity.getPosition().getY())),
                    entities, Unit.MM);
            case POSITION_Y -> controls.doubleField(
                    e -> e.getPosition().getY(),
                    (entity, v) -> entity.setPosition(new java.awt.geom.Point2D.Double(entity.getPosition().getX(), v)),
                    entities, Unit.MM);
            case WIDTH -> controls.doubleField(
                    e -> e.getSize().getWidth(),
                    (entity, v) -> entity.setSize(new Size(v, entity.getSize().getHeight())),
                    entities, Unit.MM);
            case HEIGHT -> controls.doubleField(
                    e -> e.getSize().getHeight(),
                    (entity, v) -> entity.setSize(new Size(entity.getSize().getWidth(), v)),
                    entities, Unit.MM);
            case ROTATION -> controls.doubleField(Cuttable::getRotation, Cuttable::setRotation, entities, Unit.DEGREE);
            case CORNER_RADIUS -> controls.doubleField(
                    e -> e.getEntitySetting(EntitySetting.CORNER_RADIUS).map(s -> (Double) s).orElse(0d),
                    (entity, v) -> entity.setEntitySetting(EntitySetting.CORNER_RADIUS, v),
                    entities.stream().filter(e -> e instanceof Rectangle).toList(), Unit.MM);
            case CUT_TYPE -> cutTypeControl(entities);
            case ROTARY_AXIS -> rotaryAxisControl(entities);
            case ROTARY_STOCK_DIAMETER -> controls.doubleField(MeshModel::getStockDiameter, MeshModel::setStockDiameter,
                    entities.stream().map(MeshModel.class::cast).toList(), Unit.MM);
            case START_DEPTH ->
                    controls.doubleField(Cuttable::getStartDepth, EntitySettingsPanel::setStartDepth, entities, Unit.MM);
            case TARGET_DEPTH ->
                    controls.doubleField(Cuttable::getTargetDepth, Cuttable::setTargetDepth, entities, Unit.MM);
            case SPINDLE_SPEED ->
                    controls.intField(Cuttable::getSpindleSpeed, Cuttable::setSpindleSpeed, entities, Unit.PERCENT);
            case FEED_RATE ->
                    controls.intField(Cuttable::getFeedRate, Cuttable::setFeedRate, entities, Unit.MM_PER_MINUTE);
            case PASSES -> controls.intField(Cuttable::getPasses, Cuttable::setPasses, entities, Unit.TIMES);
            case LEAD_IN_PERCENT ->
                    controls.intField(Cuttable::getLeadInPercent, Cuttable::setLeadInPercent, entities, Unit.PERCENT);
            case TOOL_PATH_ANGLE ->
                    controls.doubleField(Cuttable::getToolPathAngle, Cuttable::setToolPathAngle, entities, Unit.DEGREE);
            case DIRECTION -> controls.enumCombo(Direction.values(), Direction::getLabel,
                    EntitySettingIcons::direction, Cuttable::getDirection, Cuttable::setDirection, entities);
            case TOOL_PATH_DIRECTION -> controls.enumCombo(ToolPathDirection.values(), ToolPathDirection::getLabel,
                    EntitySettingIcons::toolPathDirection, Cuttable::getToolPathDirection, Cuttable::setToolPathDirection, entities);
            case PLUNGE_TYPE -> controls.enumCombo(availablePlungeTypes(entities), PlungeType::getLabel,
                    EntitySettingIcons::plungeType, Cuttable::getPlungeType, Cuttable::setPlungeType, entities);
            case ROUGHING -> rebuildingSwitch(EntitySettingsPanel::isRoughing,
                    (entity, value) -> entity.setEntitySetting(EntitySetting.ROUGHING, value), entities);
            case MESH_STRATEGY -> strategyControl(entities);
            case ROTARY_INDEXED_SIDES -> controls.enumCombo(IndexedSides.values(), IndexedSides::getLabel, _ -> Optional.empty(),
                    entity -> ((MeshModel) entity).getIndexedSides(),
                    (entity, sides) -> ((MeshModel) entity).setIndexedSides(sides), entities);
            case FINISHING_PASS -> rebuildingSwitch(Cuttable::isFinishingPass, Cuttable::setFinishingPass, entities);
            case STOCK_TO_LEAVE ->
                    controls.doubleField(Cuttable::getStockToLeave, Cuttable::setStockToLeave, entities, Unit.MM);
            case FINISHING_PASS_DIRECTION -> controls.enumCombo(ToolPathDirection.values(), ToolPathDirection::getLabel,
                    EntitySettingIcons::toolPathDirection, Cuttable::getFinishingPassDirection, Cuttable::setFinishingPassDirection, entities);
            case LINE_SPACING ->
                    controls.doubleField(Cuttable::getLineSpacing, Cuttable::setLineSpacing, entities, Unit.MM);
            case TABS -> rebuildingSwitch(Cuttable::hasTabs, Cuttable::setTabs, entities);
            case TAB_COUNT -> controls.intField(Cuttable::getTabCount, Cuttable::setTabCount, entities, Unit.TIMES);
            case RASTER_POWER_CURVE -> controls.curveSetting(EntitySetting.RASTER_POWER_CURVE, entities);
            case RASTER_LEVELS -> controls.intSettingSlider(EntitySetting.RASTER_LEVELS, 2, 255, entities);
            case RASTER_INVERT -> leftAligned(controls.switchControl(
                    e -> e.getEntitySetting(EntitySetting.RASTER_INVERT).map(Boolean.class::cast).orElse(false),
                    (entity, value) -> entity.setEntitySetting(EntitySetting.RASTER_INVERT, value),
                    entities));
            default -> null;
        };
    }

    /**
     * The plunge types supported by every selected entity, so we never set one that the cut type of
     * an entity can not be cut with.
     */
    private static PlungeType[] availablePlungeTypes(List<Cuttable> entities) {
        Set<PlungeType> available = new LinkedHashSet<>(entities.getFirst().getCutType().getPlungeTypes());
        entities.forEach(entity -> available.retainAll(entity.getCutType().getPlungeTypes()));
        return available.toArray(new PlungeType[0]);
    }

    private static Region leftAligned(Region control) {
        HBox box = new HBox(control);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    /**
     * A switch whose state decides which other rows are shown: the number of tabs is only shown
     * while tabs are on, and stock to leave only while a finishing pass is on. That means the rows
     * have to be rebuilt when the switch is flipped.
     */
    private Region rebuildingSwitch(Function<Cuttable, Boolean> getter,
                                    BiConsumer<Cuttable, Boolean> setter,
                                    List<Cuttable> entities) {
        SwitchButton control = controls.switchControl(getter, setter, entities);
        control.selectedProperty().addListener((_, _, _) -> Platform.runLater(this::rebuild));
        return leftAligned(control);
    }

    /**
     * The strategy of 3D models, which decides whether the stock to leave and the indexed settings
     * are shown, so the rows are rebuilt when it changes. The indexed strategies are only offered
     * when every model is on a rotary axis.
     */
    private ComboBox<RotaryAxis> rotaryAxisControl(List<Cuttable> entities) {
        ComboBox<RotaryAxis> combo = controls.enumCombo(RotaryAxis.values(), RotaryAxis::getLabel, _ -> Optional.empty(),
                cuttable -> ((MeshModel) cuttable).getRotaryAxis(),
                (cuttable, rotaryAxis) -> ((MeshModel) cuttable).setRotaryAxis(rotaryAxis), entities);
        // The rotary axis decides which cut settings apply, so the rows are rebuilt when it changes
        combo.valueProperty().addListener((_, oldAxis, newAxis) -> {
            if (newAxis != null && newAxis != oldAxis) {
                Platform.runLater(this::rebuild);
            }
        });
        return combo;
    }

    private ComboBox<MeshStrategy> strategyControl(List<Cuttable> entities) {
        MeshStrategy[] strategies = entities.stream().allMatch(EntitySettingsPanel::isRotaryModel)
                ? MeshStrategy.values()
                : new MeshStrategy[]{MeshStrategy.ROUGHING, MeshStrategy.FINISH};
        ComboBox<MeshStrategy> combo = controls.enumCombo(strategies, MeshStrategy::getLabel, _ -> Optional.empty(),
                entity -> ((MeshModel) entity).getStrategy(),
                (entity, strategy) -> ((MeshModel) entity).setStrategy(strategy), entities);
        combo.valueProperty().addListener((_, oldStrategy, newStrategy) -> {
            if (newStrategy != null && newStrategy != oldStrategy) {
                Platform.runLater(this::rebuild);
            }
        });
        return combo;
    }

    private ComboBox<CutType> cutTypeControl(List<Cuttable> entities) {
        ComboBox<CutType> combo = controls.cutTypeCombo(entities);
        // The cut type determines which cut settings apply, so rebuild the rows when it changes.
        // The value is applied by the factory's own listener (under the edit guard, which suppresses
        // the entity-change rebuild), so we trigger the structural rebuild explicitly here.
        combo.valueProperty().addListener((_, oldType, newType) -> {
            if (newType != null && newType != oldType) {
                Platform.runLater(this::rebuild);
            }
        });
        return combo;
    }

    /**
     * What the transform fields read and write. For a single entity that is the entity itself and
     * the default undo, which sets the value back, is fine. For the selection as a whole the undo
     * actions are recorded against the entities that were selected, as the selection may have
     * changed by the time the edit is undone.
     */
    private final class TransformTarget {
        private final List<Entity> entities;
        private final List<Entity> selected;

        TransformTarget(Entity target, List<Entity> selected) {
            this.entities = List.of(target);
            this.selected = selected;
        }

        EntitySettingsControlFactory.UndoRecorder<Entity> moveUndo(boolean isX) {
            if (selected == null) {
                return null;
            }
            return (targets, before, value) -> {
                double delta = value - before.get(targets.getFirst());
                return new MoveAction(selected, isX ? new java.awt.geom.Point2D.Double(delta, 0) : new java.awt.geom.Point2D.Double(0, delta));
            };
        }

        EntitySettingsControlFactory.UndoRecorder<Entity> rotateUndo() {
            if (selected == null) {
                return null;
            }
            return (targets, before, value) -> {
                Entity target = targets.getFirst();
                return new RotateAction(selected, target.getCenter(), value - before.get(target));
            };
        }

        EntitySettingsControlFactory.UndoRecorder<Entity> resizeUndo(boolean isWidth) {
            if (selected == null) {
                return null;
            }
            return (targets, before, _) -> {
                Entity target = targets.getFirst();
                Size after = target.getSize();
                double original = before.get(target);
                Double ratio = aspectRatios.get(target);
                boolean locked = isAspectRatioLocked(target);
                Size originalSize = isWidth
                        ? new Size(original, locked ? original * ratio : after.getHeight())
                        : new Size(locked ? original / ratio : after.getWidth(), original);
                ResizeAction resize = new ResizeAction(selected, Anchor.BOTTOM_LEFT, originalSize, after);
                if (!locked || aspectDepths.isEmpty()) {
                    return resize;
                }
                double value = isWidth ? after.getWidth() : after.getHeight();
                return new UndoActionList(List.of(resize,
                        new DepthAction(lockedDepths(target, original, isWidth), lockedDepths(target, value, isWidth))));
            };
        }
    }
}
