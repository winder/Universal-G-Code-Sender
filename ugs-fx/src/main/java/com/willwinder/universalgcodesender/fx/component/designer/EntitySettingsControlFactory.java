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

import com.willwinder.ugs.designer.actions.UndoableAction;
import com.willwinder.ugs.designer.entities.EntitySetting;
import com.willwinder.ugs.designer.entities.cuttable.Cuttable;
import com.willwinder.ugs.designer.entities.cuttable.CutType;
import com.willwinder.ugs.designer.logic.ControllerFactory;
import com.willwinder.universalgcodesender.fx.control.CurveEditor;
import com.willwinder.universalgcodesender.fx.control.SwitchButton;
import com.willwinder.universalgcodesender.fx.control.UnitTextField;
import com.willwinder.universalgcodesender.i18n.Localization;
import com.willwinder.universalgcodesender.model.Unit;
import com.willwinder.universalgcodesender.model.UnitValue;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;

/**
 * Builds the controls used by {@link EntitySettingsPanel}, each bound to the whole selection.
 * Numeric fields preview edits live in the visualizer and record a single undoable action per edit;
 * combos and switches apply immediately. Writes back into the controls are wrapped in a shared
 * {@link EditGuard} so the panel's own updates don't loop back through these listeners.
 */
class EntitySettingsControlFactory {
    private static final String MIXED_VALUE_PROMPT = "—";

    private final EditGuard guard;
    private final Consumer<Runnable> valueRefresherRegistry;

    EntitySettingsControlFactory(EditGuard guard, Consumer<Runnable> valueRefresherRegistry) {
        this.guard = guard;
        this.valueRefresherRegistry = valueRefresherRegistry;
    }

    <T> UnitTextField doubleField(ToDoubleFunction<T> getter,
                                  DoubleSetter<T> setter,
                                  List<T> entities, Unit units) {
        return doubleField(getter, setter, entities, units, null);
    }

    /**
     * @param undo builds the undoable action for a committed edit; {@code null} records an action
     *             that simply sets the values back through the setter
     */
    <T> UnitTextField doubleField(ToDoubleFunction<T> getter,
                                  DoubleSetter<T> setter,
                                  List<T> entities, Unit units,
                                  UndoRecorder<T> undo) {
        UnitTextField field = numericField(entities, getter, units);
        bindLivePreviewWithUndo(field, getter, setter, entities, undo);
        valueRefresherRegistry.accept(() -> refreshDoubleField(field, getter, entities));
        return field;
    }

    TextField intField(ToIntFunction<Cuttable> getter,
                       CuttableIntSetter setter,
                       List<Cuttable> entities, Unit units) {
        boolean mixed = entities.stream().mapToInt(getter).distinct().count() > 1;
        UnitTextField field = new UnitTextField(new UnitValue(units, mixed ? 0 : getter.applyAsInt(entities.getFirst())), units);
        field.setPromptText(mixed ? MIXED_VALUE_PROMPT : "");
        commitOnEditInt(field, parsed -> applyToAll(entities, e -> setter.set(e, parsed)));
        return field;
    }

    ComboBox<CutType> cutTypeCombo(List<Cuttable> entities) {
        // Show the intersection of available cut types so we never set an invalid value.
        Set<CutType> available = new LinkedHashSet<>(entities.getFirst().getAvailableCutTypes());
        for (int i = 1; i < entities.size(); i++) {
            available.retainAll(entities.get(i).getAvailableCutTypes());
        }
        return enumCombo(available.toArray(new CutType[0]), CutType::getName, EntitySettingIcons::cutType,
                Cuttable::getCutType, Cuttable::setCutType, entities);
    }

    /**
     * @param iconFn the icon shown in front of each value's label, both in the list and for the
     *               selected value
     */
    <E> ComboBox<E> enumCombo(E[] values,
                              Function<E, String> labelFn,
                              Function<E, Optional<ImageView>> iconFn,
                              Function<Cuttable, E> getter,
                              BiConsumer<Cuttable, E> setter,
                              List<Cuttable> entities) {
        ComboBox<E> combo = new ComboBox<>(FXCollections.observableArrayList(values));
        combo.setCellFactory(_ -> iconCell(labelFn, iconFn));
        combo.setButtonCell(iconCell(labelFn, iconFn));
        boolean mixed = entities.stream().map(getter).distinct().count() > 1;
        combo.setValue(mixed ? null : getter.apply(entities.getFirst()));
        combo.setPromptText(mixed ? MIXED_VALUE_PROMPT : "");
        combo.setConverter(new StringConverter<>() {
            @Override
            public String toString(E value) {
                return value == null ? "" : labelFn.apply(value);
            }

            @Override
            public E fromString(String s) {
                return null;
            }
        });
        combo.valueProperty().addListener((_, oldVal, newVal) -> {
            if (newVal != null && newVal != oldVal) {
                applyToAll(entities, e -> setter.accept(e, newVal));
            }
        });
        return combo;
    }

    private static <E> ListCell<E> iconCell(Function<E, String> labelFn, Function<E, Optional<ImageView>> iconFn) {
        return new ListCell<>() {
            @Override
            protected void updateItem(E value, boolean empty) {
                super.updateItem(value, empty);
                if (empty || value == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                setText(labelFn.apply(value));
                setGraphic(iconFn.apply(value).orElse(null));
            }
        };
    }

    SwitchButton switchControl(Function<Cuttable, Boolean> getter,
                               BiConsumer<Cuttable, Boolean> setter,
                               List<Cuttable> entities) {
        SwitchButton sw = new SwitchButton();
        boolean mixed = entities.stream().map(getter).distinct().count() > 1;
        // SwitchButton has no tri-state; show as off when mixed.
        sw.selectedProperty().set(!mixed && getter.apply(entities.getFirst()));
        sw.selectedProperty().addListener((_, _, newVal) ->
                applyToAll(entities, e -> setter.accept(e, newVal)));
        return sw;
    }

    /**
     * A slider for an integer entity setting. The value is applied live while dragging, and a
     * single undoable action is recorded when the drag ends.
     */
    Region intSettingSlider(EntitySetting setting, int min, int max, List<Cuttable> entities) {
        int initial = entities.getFirst().getEntitySetting(setting).map(Integer.class::cast).orElse(min);
        Slider slider = new Slider(min, max, initial);
        Label valueLabel = new Label(Integer.toString(initial));
        valueLabel.setMinWidth(Region.USE_PREF_SIZE);
        HBox.setHgrow(slider, Priority.ALWAYS);

        Map<Cuttable, Object> originalValues = new HashMap<>();
        IntegerProperty appliedValue = new SimpleIntegerProperty(initial);
        slider.valueProperty().addListener((_, _, newValue) -> {
            int value = (int) Math.round(newValue.doubleValue());
            if (value == appliedValue.get()) {
                return;
            }
            appliedValue.set(value);
            valueLabel.setText(Integer.toString(value));
            if (originalValues.isEmpty()) {
                captureSettingValues(setting, entities, originalValues);
            }
            applyToAll(entities, e -> e.setEntitySetting(setting, value));
            if (!slider.isValueChanging()) {
                recordSettingChange(setting, entities, originalValues, value);
            }
        });
        slider.valueChangingProperty().addListener((_, _, changing) -> {
            if (!changing) {
                recordSettingChange(setting, entities, originalValues, appliedValue.get());
            }
        });

        HBox box = new HBox(8, slider, valueLabel);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    /**
     * A curve editor for a curve entity setting, with a button for resetting it to a linear curve.
     * Every change of the curve is recorded as an undoable action.
     */
    Region curveSetting(EntitySetting setting, List<Cuttable> entities) {
        CurveEditor editor = new CurveEditor(
                Localization.getString("platform.plugin.designer.curve.x-axis"),
                Localization.getString("platform.plugin.designer.curve.y-axis"));
        editor.setTooltipText(Localization.getString("platform.plugin.designer.curve.hint"));
        entities.getFirst().getEntitySetting(setting)
                .map(int[][].class::cast)
                .ifPresent(editor::setControlPoints);
        editor.setOnCurveChanged(points -> {
            Map<Cuttable, Object> originalValues = new HashMap<>();
            captureSettingValues(setting, entities, originalValues);
            applyToAll(entities, e -> e.setEntitySetting(setting, points));
            recordSettingChange(setting, entities, originalValues, points);
        });

        Button resetButton = new Button(Localization.getString("platform.plugin.designer.curve.reset"));
        resetButton.setOnAction(_ -> editor.resetToLinear());

        VBox box = new VBox(4, editor, resetButton);
        box.setFillWidth(true);
        return box;
    }

    private static void captureSettingValues(EntitySetting setting, List<Cuttable> entities, Map<Cuttable, Object> originalValues) {
        originalValues.clear();
        entities.forEach(e -> e.getEntitySetting(setting).ifPresent(value -> originalValues.put(e, value)));
    }

    private static void recordSettingChange(EntitySetting setting, List<Cuttable> entities, Map<Cuttable, Object> originalValues, Object finalValue) {
        if (originalValues.isEmpty()) {
            return;
        }

        Map<Cuttable, Object> before = new HashMap<>(originalValues);
        originalValues.clear();
        if (before.values().stream().allMatch(original -> Objects.deepEquals(original, finalValue))) {
            return;
        }

        ControllerFactory.getController().getUndoManager().addAction(new UndoableAction() {
            @Override
            public void redo() {
                entities.forEach(e -> e.setEntitySetting(setting, finalValue));
            }

            @Override
            public void undo() {
                before.forEach((e, value) -> e.setEntitySetting(setting, value));
            }

            @Override
            public String toString() {
                return "Change " + setting.getLabel();
            }
        });
    }

    private <T> UnitTextField numericField(List<T> entities, ToDoubleFunction<T> getter, Unit units) {
        boolean mixed = entities.stream().mapToDouble(getter).distinct().count() > 1;
        UnitTextField field = new UnitTextField(new UnitValue(units, mixed ? 0 : getter.applyAsDouble(entities.getFirst())), units);
        field.setPromptText(mixed ? MIXED_VALUE_PROMPT : "");
        return field;
    }

    /**
     * Applies a numeric field's value to the whole selection on every valid keystroke so the
     * change is shown live in the visualizer, but only records a single undoable action when the
     * edit is committed (the field is blurred, or Enter is pressed). This keeps the undo stack to
     * one entry per edit instead of one per keystroke.
     */
    private <T> void bindLivePreviewWithUndo(UnitTextField field,
                                             ToDoubleFunction<T> getter,
                                             DoubleSetter<T> setter,
                                             List<T> entities,
                                             UndoRecorder<T> undo) {
        // The per-entity values captured when the edit session begins; used to build the undo action.
        Map<T, Double> originalValues = new HashMap<>();

        // Live preview: push every valid value straight to the entities (no undo entry yet).
        field.unitValueProperty().addListener((_, _, newVal) -> {
            if (guard.isActive() || newVal == null) return;
            applyToAll(entities, e -> setter.set(e, newVal.value().doubleValue()));
        });

        field.focusedProperty().addListener((_, _, isFocused) -> {
            if (Boolean.TRUE.equals(isFocused)) {
                captureOriginalValues(getter, entities, originalValues);
            } else {
                commitEdit(setter, entities, originalValues, field.getValue(), undo);
            }
        });

        // Enter commits without waiting for the field to lose focus, then starts a fresh session.
        field.setOnAction(_ -> {
            commitEdit(setter, entities, originalValues, field.getValue(), undo);
            captureOriginalValues(getter, entities, originalValues);
        });
    }

    private <T> void captureOriginalValues(ToDoubleFunction<T> getter,
                                           List<T> entities,
                                           Map<T, Double> originalValues) {
        originalValues.clear();
        entities.forEach(e -> originalValues.put(e, getter.applyAsDouble(e)));
    }

    private <T> void commitEdit(DoubleSetter<T> setter,
                                List<T> entities,
                                Map<T, Double> originalValues,
                                double finalValue,
                                UndoRecorder<T> undo) {
        if (originalValues.isEmpty()) {
            return;
        }

        Map<T, Double> before = new HashMap<>(originalValues);
        originalValues.clear();

        boolean changed = before.values().stream().anyMatch(original -> original != finalValue);
        if (!changed) {
            return;
        }

        // The live preview has already applied finalValue, so the action only needs to record how
        // to redo it and how to revert each entity to the value it had before the edit started.
        UndoableAction action = undo != null ? undo.record(entities, before, finalValue) : new UndoableAction() {
            @Override
            public void redo() {
                entities.forEach(e -> setter.set(e, finalValue));
            }

            @Override
            public void undo() {
                entities.forEach(e -> setter.set(e, before.get(e)));
            }
        };
        ControllerFactory.getController().getUndoManager().addAction(action);
    }

    private void commitOnEditInt(TextField field, IntConsumer commit) {
        Runnable doCommit = () -> {
            String text = field.getText();
            if (text == null || text.isBlank()) return;
            try {
                commit.accept(Integer.parseInt(text.trim()));
            } catch (NumberFormatException ignore) {
            }
        };
        field.setOnAction(_ -> doCommit.run());
        field.focusedProperty().addListener((_, _, newVal) -> {
            if (Boolean.FALSE.equals(newVal)) doCommit.run();
        });
    }

    private <T> void refreshDoubleField(UnitTextField field, ToDoubleFunction<T> getter, List<T> entities) {
        // Don't stomp on a value the user is currently editing.
        if (field.isFocused()) {
            return;
        }
        boolean mixed = entities.stream().mapToDouble(getter).distinct().count() > 1;
        guard.run(() -> {
            field.setValue(mixed ? 0 : getter.applyAsDouble(entities.getFirst()));
            field.setPromptText(mixed ? MIXED_VALUE_PROMPT : "");
        });
    }

    private <T> void applyToAll(List<T> entities, Consumer<T> action) {
        guard.run(() -> entities.forEach(action));
    }

    @FunctionalInterface
    interface DoubleSetter<T> {
        void set(T entity, double value);
    }

    /**
     * Builds the undoable action for an edit that has already been applied to the targets.
     */
    @FunctionalInterface
    interface UndoRecorder<T> {
        UndoableAction record(List<T> targets, Map<T, Double> before, double finalValue);
    }

    @FunctionalInterface
    interface CuttableIntSetter {
        void set(Cuttable entity, int value);
    }
}
