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
package com.willwinder.ugs.platform.surfacescanner.renderable;

import com.google.common.collect.ImmutableCollection;
import com.google.common.collect.Iterables;
import com.jogamp.opengl.GL2;
import com.jogamp.opengl.GLAutoDrawable;
import com.jogamp.opengl.util.gl2.GLUT;
import com.willwinder.ugs.nbm.visualizer.options.VisualizerOptions;
import static com.willwinder.ugs.nbm.visualizer.options.VisualizerOptions.VISUALIZER_OPTION_AUTOLEVEL_PREVIEW;
import com.willwinder.ugs.nbm.visualizer.shared.Renderable;
import com.willwinder.universalgcodesender.model.CNCPoint;
import com.willwinder.universalgcodesender.model.Position;
import com.willwinder.universalgcodesender.model.UnitUtils;
import com.willwinder.universalgcodesender.model.UnitUtils.Units;

import java.util.List;
import java.util.stream.DoubleStream;

/**
 * @author wwinder
 */
public class AutoLevelPreview extends Renderable {

    private static final String TOUCH_PLATE_VISIBLE_OPTION = "platform.visualizer.autolevel.touch-plate";
    private static final String OFFSETS_VISIBLE_OPTION = "platform.visualizer.autolevel.offsets";

    private final GLUT glut;

    private ImmutableCollection<Position> positions;
    private List<Position> measuredPoints = List.of();
    private List<Position[]> triangles = List.of();
    private double touchPlateThickness = 0;
    private double probeAreaMinZ = 0;
    private double zSurface = 0;
    private boolean errorPlaneVisible = VisualizerOptions.getBooleanOption(VISUALIZER_OPTION_AUTOLEVEL_PREVIEW, true);
    private boolean offsetsVisible = VisualizerOptions.getBooleanOption(OFFSETS_VISIBLE_OPTION, true);
    private boolean touchPlateVisible = VisualizerOptions.getBooleanOption(TOUCH_PLATE_VISIBLE_OPTION, true);
    private int selectedMeasuredIndex = -1;

    // The maximum distance of a probe used for coloring.
    private double maxZ;
    private double minZ;

    private float[] high = {0, 255, 0}; // green
    private float[] low = {255, 0, 0}; // red
    private static final float[] touchPlateColor = {0.4f, 0.5f, 0.8f, 0.35f};
    private static final float[] probeAreaColor = {0.3f, 0, 0, 0.2f};

    public AutoLevelPreview(String title) {
        super(10, title, VISUALIZER_OPTION_AUTOLEVEL_PREVIEW);

        glut = new GLUT();

        reloadPreferences(new VisualizerOptions());
    }

    @Override
    public boolean rotate() {
        return true;
    }

    @Override
    public boolean center() {
        return true;
    }

    @Override
    public void init(GLAutoDrawable drawable) {
    }

    @Override
    public boolean isEnabled() {
        return errorPlaneVisible || offsetsVisible;
    }

    @Override
    public void setEnabled(boolean enabled) {
        setErrorPlaneVisible(enabled);
    }

    @Override
    public final void reloadPreferences(VisualizerOptions vo) {
        super.reloadPreferences(vo);
        errorPlaneVisible = VisualizerOptions.getBooleanOption(VISUALIZER_OPTION_AUTOLEVEL_PREVIEW, true);
        offsetsVisible = VisualizerOptions.getBooleanOption(OFFSETS_VISIBLE_OPTION, true);
        high = VisualizerOptions.colorToFloatArray(vo.getOptionForKey(VisualizerOptions.VISUALIZER_OPTION_HIGH).value);
        low = VisualizerOptions.colorToFloatArray(vo.getOptionForKey(VisualizerOptions.VISUALIZER_OPTION_LOW).value);
    }

    public boolean isErrorPlaneVisible() {
        return errorPlaneVisible;
    }

    public void setErrorPlaneVisible(boolean errorPlaneVisible) {
        this.errorPlaneVisible = errorPlaneVisible;
        VisualizerOptions.setBooleanOption(VISUALIZER_OPTION_AUTOLEVEL_PREVIEW, errorPlaneVisible);
        notifyListeners();
    }

    public boolean isOffsetsVisible() {
        return offsetsVisible;
    }

    public void setOffsetsVisible(boolean offsetsVisible) {
        this.offsetsVisible = offsetsVisible;
        VisualizerOptions.setBooleanOption(OFFSETS_VISIBLE_OPTION, offsetsVisible);
        notifyListeners();
    }

    public boolean isTouchPlateVisible() {
        return touchPlateVisible;
    }

    public void setTouchPlateVisible(boolean touchPlateVisible) {
        this.touchPlateVisible = touchPlateVisible;
        VisualizerOptions.setBooleanOption(TOUCH_PLATE_VISIBLE_OPTION, touchPlateVisible);
    }

    /**
     * Highlights the offset line for the selected row in the captured-points table.
     * Pass {@code -1} to clear the highlight.
     */
    public void setSelectedMeasuredIndex(int selectedMeasuredIndex) {
        this.selectedMeasuredIndex = selectedMeasuredIndex;
    }

    public void updateSettings(
            ImmutableCollection<Position> positions,
            final List<Position> surfacePoints,
            double probeAreaMinZ,
            double touchPlateThickness,
            double zSurface) {
        this.probeAreaMinZ = probeAreaMinZ;
        this.touchPlateThickness = touchPlateThickness;
        this.zSurface = zSurface;
        this.measuredPoints = surfacePoints == null || surfacePoints.isEmpty()
                ? List.of()
                : List.copyOf(surfacePoints);
        if (selectedMeasuredIndex >= measuredPoints.size()) {
            selectedMeasuredIndex = -1;
        }
        boolean hasSurface = measuredPoints.size() >= 3;
        if (hasSurface) {
            this.positions = com.google.common.collect.ImmutableList.copyOf(measuredPoints);
        } else if (positions != null && !positions.isEmpty()) {
            // No sampled surface yet: show the planned probe grid only.
            this.positions = positions;
        } else if (!measuredPoints.isEmpty()) {
            this.positions = com.google.common.collect.ImmutableList.copyOf(measuredPoints);
        } else {
            this.positions = null;
        }
        try {
            this.triangles = hasSurface
                    ? new com.willwinder.universalgcodesender.gcode.processors.DelaunaySurfaceInterpolator(measuredPoints).getTriangles()
                    : List.of();
        } catch (IllegalArgumentException e) {
            this.triangles = List.of();
        }
        updateMinMaxZ(measuredPoints);
    }

    @Override
    public void draw(GLAutoDrawable drawable, boolean idle, Position machineCoord, Position workCoord, Position objectMin, Position objectMax, double scaleFactor, Position mouseWorldCoordinates, Position rotation) {
        boolean hasPositions = positions != null && !positions.isEmpty();
        boolean hasMeasured = !measuredPoints.isEmpty();
        if ((!errorPlaneVisible || !hasPositions) && (!offsetsVisible || !hasMeasured)) {
            return;
        }

        Position first = hasPositions ? Iterables.getFirst(positions, null) : measuredPoints.get(0);
        Units unit = first.getUnits();

        double objectX = objectMax.x - objectMin.x;
        double objectY = objectMax.y - objectMin.y;
        double diameter = Math.max(objectX * 0.005, objectY * 0.005);

        GL2 gl = drawable.getGL().getGL2();
        gl.glPushMatrix();
        // Scale inch to mm if needed
        double scale = UnitUtils.scaleUnits(unit, Units.MM);
        if (unit != Units.MM) {
            gl.glScaled(scale, scale, scale);
        }

        if (errorPlaneVisible && hasPositions) {
            drawErrorPlane(gl, diameter, scale);
        }

        // With lighting enabled the alpha channel is taken from the diffuse material instead of the
        // current color, so translucent geometry would be drawn opaque
        gl.glDisable(GL2.GL_LIGHTING);
        if (offsetsVisible && hasMeasured) {
            drawOffsets(gl);
        }
        if (errorPlaneVisible && hasPositions) {
            double minx = first.x;
            double maxx = first.x;
            double miny = first.y;
            double maxy = first.y;
            double maxz = first.z;
            for (Position p : positions) {
                minx = Math.min(minx, p.x);
                maxx = Math.max(maxx, p.x);
                miny = Math.min(miny, p.y);
                maxy = Math.max(maxy, p.y);
                maxz = Math.max(maxz, p.z);
            }
            drawProbeAreaOutline(gl, minx, maxx, miny, maxy, maxz);
            drawProbeAreaOutline(gl, minx, maxx, miny, maxy, probeAreaMinZ);
            drawTouchPlate(gl, minx, maxx, miny, maxy);
        }
        gl.glEnable(GL2.GL_LIGHTING);

        gl.glPopMatrix();
    }

    private void drawErrorPlane(GL2 gl, double diameter, double scale) {
        Position selected = selectedMeasuredPoint();
        double selectedDiameter = diameter * 1.5;

        // Balls indicating the probe start locations / measured points.
        for (Position p : positions) {
            boolean selectedPoint = selected != null && sameXy(p, selected);
            gl.glColor4fv(selectedPoint
                    ? new float[]{0.05f, 0.05f, 0.05f, 1.0f}
                    : new float[]{0.1f, 0.1f, 0.1f, 0.8f}, 0);
            gl.glPushMatrix();
            gl.glTranslated(p.x, p.y, p.z);
            glut.glutSolidSphere((selectedPoint ? selectedDiameter : diameter) / scale, 7, 7);
            gl.glPopMatrix();
        }

        drawProbedSurface(gl);
        drawSelectedVertexEdges(gl, selected);
    }

    private void drawOffsets(GL2 gl) {
        gl.glLineWidth(2f);
        gl.glBegin(GL2.GL_LINES);
        for (int i = 0; i < measuredPoints.size(); i++) {
            if (i == selectedMeasuredIndex) {
                continue;
            }
            drawOffsetLine(gl, measuredPoints.get(i));
        }
        gl.glEnd();

        if (selectedMeasuredIndex >= 0 && selectedMeasuredIndex < measuredPoints.size()) {
            gl.glLineWidth(6f);
            gl.glBegin(GL2.GL_LINES);
            drawOffsetLine(gl, measuredPoints.get(selectedMeasuredIndex));
            gl.glEnd();
        }
        gl.glLineWidth(1f);
    }

    private void drawOffsetLine(GL2 gl, Position point) {
        double offset = point.z - zSurface;
        if (Math.abs(offset) < 1e-9) {
            return;
        }
        if (offset > 0) {
            gl.glColor4fv(high, 0);
        } else {
            gl.glColor4fv(low, 0);
        }
        gl.glVertex3d(point.x, point.y, zSurface);
        gl.glVertex3d(point.x, point.y, point.z);
    }

    private void drawProbeAreaOutline(GL2 gl, double minx, double maxx, double miny, double maxy, double z) {
        gl.glPushMatrix();
        gl.glTranslated(
                (minx + maxx) / 2,
                (miny + maxy) / 2,
                z);
        gl.glScaled(maxx - minx, maxy - miny, 0);
        gl.glColor4fv(probeAreaColor, 0);
        glut.glutWireCube((float) 1.);
        gl.glPopMatrix();
    }

    private void drawTouchPlate(GL2 gl, double minx, double maxx, double miny, double maxy) {
        if (!touchPlateVisible || touchPlateThickness <= 0) {
            return;
        }

        // Translucent geometry must not hide anything drawn after it
        gl.glDepthMask(false);
        gl.glPushMatrix();
        gl.glTranslated(
                (minx + maxx) / 2,
                (miny + maxy) / 2,
                touchPlateThickness / 2);
        gl.glScaled(maxx - minx, maxy - miny, touchPlateThickness);
        gl.glColor4fv(touchPlateColor, 0);
        glut.glutSolidCube((float) 1.);
        gl.glPopMatrix();
        gl.glDepthMask(true);
    }

    private void setColorForZ(GL2 gl, double zPos) {
        float ratio = (maxZ == minZ) ? 0.5f : (float) ((zPos - minZ) / (maxZ - minZ));
        float r = ratio * high[0] + (1 - ratio) * low[0];
        float g = ratio * high[1] + (1 - ratio) * low[1];
        float b = ratio * high[2] + (1 - ratio) * low[2];
        float a = ratio * high[3] + (1 - ratio) * low[3];

        gl.glColor4f(r, g, b, a);
    }

    private void drawProbedSurface(GL2 gl) {
        if (this.triangles == null || this.triangles.isEmpty()) {
            return;
        }

        gl.glBegin(GL2.GL_TRIANGLES);
        for (Position[] triangle : triangles) {
            for (Position point : triangle) {
                setColorForZ(gl, point.z);
                gl.glVertex3d(point.x, point.y, point.z);
            }
        }
        gl.glEnd();
    }

    /**
     * Draws the triangulation edges that meet at the selected measured point.
     */
    private void drawSelectedVertexEdges(GL2 gl, Position selected) {
        if (selected == null || triangles == null || triangles.isEmpty()) {
            return;
        }

        gl.glDisable(GL2.GL_LIGHTING);
        gl.glLineWidth(1.0f);
        gl.glColor4fv(new float[]{0.05f, 0.05f, 0.05f, 0.4f}, 0);
        gl.glBegin(GL2.GL_LINES);
        for (Position[] triangle : triangles) {
            for (int i = 0; i < 3; i++) {
                Position a = triangle[i];
                Position b = triangle[(i + 1) % 3];
                if (sameXy(a, selected) || sameXy(b, selected)) {
                    gl.glVertex3d(a.x, a.y, a.z);
                    gl.glVertex3d(b.x, b.y, b.z);
                }
            }
        }
        gl.glEnd();
        gl.glLineWidth(1f);
        gl.glEnable(GL2.GL_LIGHTING);
    }

    private Position selectedMeasuredPoint() {
        if (selectedMeasuredIndex < 0 || selectedMeasuredIndex >= measuredPoints.size()) {
            return null;
        }
        return measuredPoints.get(selectedMeasuredIndex);
    }

    private static boolean sameXy(Position a, Position b) {
        return a.x == b.x && a.y == b.y;
    }

    private void updateMinMaxZ(List<Position> surfacePoints) {
        DoubleStream zValues = surfacePoints == null ? DoubleStream.empty() : surfacePoints.stream()
                .mapToDouble(CNCPoint::getZ)
                .filter(Double::isFinite);
        double[] values = zValues.toArray();
        minZ = java.util.Arrays.stream(values).min().orElse(0);
        maxZ = java.util.Arrays.stream(values).max().orElse(0);
    }
}
