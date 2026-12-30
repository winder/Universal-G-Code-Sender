/*
    Copyright 2018 Will Winder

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
package com.willwinder.universalgcodesender;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Constants for defining capabilities that a controller may support. The constants
 * may be added to a {@link Capabilities} object.
 *
 * @author Joacim Breiler
 */
public class CapabilitiesConstants {
    /**
     * A key for identifying if the hardware have support for jogging.
     */
    public static final String JOGGING = "JOGGING";

    /**
     * A key for identifying if the hardware have support for continuous jogging.
     */
    public static final String CONTINUOUS_JOGGING = "CONTINUOUS_JOGGING";

    /**
     * A key for identifying if the hardware have support for overrides
     */
    public static final String OVERRIDES = "OVERRIDES";

    /**
     * A key for identifying if the hardware have support for homing
     */
    public static final String HOMING = "HOMING";

    /**
     * A key for identifying if the hardware have support for hard limits
     */
    public static final String HARD_LIMITS = "HARD_LIMITS";

    /**
     * A key for identifying if the hardware have support for soft limits
     */
    public static final String SOFT_LIMITS = "SOFT_LIMITS";

    /**
     * A key for identifying if the hardware have support for the setup wizard
     */
    public static final String SETUP_WIZARD = "SETUP_WIZARD";

    /**
     * A key for identifying if the hardware have support for motor wiring
     */
    public static final String MOTOR_WIRING = "MOTOR_WIRING";

    /**
     * A key for identifying if the hardware have support for Config Persistence
     */
    public static final String CONFIG_PERSISTANCE = "CONFIG_PERSISTENCE";  
    
    /**
     * A key for identifying if the hardware have support for Advanced Homing
     */
    public static final String ADVANCED_HOMING = "ADVANCED_HOMING";  
    
    /**
     * A key for identifying if the hardware have support for Advanced Homing
     */
    public static final String PER_AXIS_ENDSTOP_INVERSION = "PER_AXIS_ENDSTOP_INVERSION";  

    /**
     * A key for identifying if the hardware have support for Step Calibration
     */
    public static final String STEP_CALIBRATION = "STEP_CALIBRATION";        
    
    /**
     * A key for identifying if the firmware has functions for checking the gcode
     */
    public static final String CHECK_MODE = "CHECK_MODE";

    /**
     * A key for identifying if the firmware has support for settings
     */
    public static final String FIRMWARE_SETTINGS = "FIRMWARE_SETTINGS";

    /**
     * A key for identifying if the firmware supports returning to zero
     */
    public static final String RETURN_TO_ZERO = "RETURN_TO_ZERO";

    /**
     * A key for identifying if the firmware supports triggering the DOOR state
     * from the sender.
     */
    public static final String OPEN_DOOR = "OPEN_DOOR";

    public static final String X_AXIS = "AXIS_X";
    public static final String Y_AXIS = "AXIS_Y";
    public static final String Z_AXIS = "AXIS_Z";
    public static final String A_AXIS = "AXIS_A";
    public static final String B_AXIS = "AXIS_B";
    public static final String C_AXIS = "AXIS_C";

    public static final String DUAL_X_AXIS = "AXIS_X_DUAL";
    public static final String DUAL_Y_AXIS = "AXIS_Y_DUAL";
    public static final String DUAL_Z_AXIS = "AXIS_Z_DUAL";

    /**
     * A key for identifying if the firmware supports handling the device file system
     */
    public static final String FILE_SYSTEM = "FILE_SYSTEM";

    /**
     * Traditionally CNC:s works in a negative machine space. When the machine is homed it is usually done
     * in the right, far, upper corner which is then set to 0, therefore all coordinates in the machine space is
     * defined with negative values.
     * <p>
     * Some controllers have the option to set the homed position as machine zero.
     * <p>
     * By defining this capability we can account for this in the visualizer.
     */
    public static final String HOMING_SETS_MACHINE_ZERO_POSITION = "HOMING_SETS_ZERO_POSITION";

    /**
     * Does the controller support variable spindles (typically PWM or through RS484 interfaces)
     */
    public static final String VARIABLE_SPINDLE = "VARIABLE_SPINDLE";

    /**
     * Does the controller support reporting the controllers current feed rate
     */
    public static final String REPORT_FEED_RATE = "REPORT_FEED_RATE";

    /**
     * Does the controller support reporting the controllers current spindle speed
     */
    public static final String REPORT_SPINDLE_SPEED = "REPORT_SPINDLE_SPEED";

    private CapabilitiesConstants() {
    }

    /**
     * Returns all the generic capabilities defined in this class. A controller may have more
     * capabilities of its own.
     *
     * @return a sorted set with the keys of the capabilities
     */
    public static SortedSet<String> getAll() {
        return Arrays.stream(CapabilitiesConstants.class.getFields())
                .filter(field -> field.getType() == String.class)
                .map(CapabilitiesConstants::getValue)
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private static String getValue(Field field) {
        try {
            return (String) field.get(null);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Could not read the capability " + field.getName(), e);
        }
    }
}
