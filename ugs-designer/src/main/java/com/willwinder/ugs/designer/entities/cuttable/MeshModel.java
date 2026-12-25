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
package com.willwinder.ugs.designer.entities.cuttable;

import com.willwinder.ugs.designer.entities.Entity;
import com.willwinder.ugs.designer.entities.EntityEvent;
import com.willwinder.ugs.designer.entities.EntitySetting;
import com.willwinder.ugs.designer.entities.EventType;
import com.willwinder.ugs.designer.io.stl.StlDepthMapRasterizer;
import com.willwinder.ugs.designer.io.stl.StlMesh;
import com.willwinder.ugs.designer.model.Size;

import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

/**
 * A 3D model, such as one imported from an STL file, that is carved as a height map. The model can
 * be aligned by rotating it around the X, Y and Z axes, and the depth map shown in the design is
 * the aligned model as seen from above.
 * <p>
 * With a {@link RotaryAxis} selected the model is instead carved from all sides by turning the
 * stock around that axis. The model is then kept centered on the rotary axis, which is assumed to
 * be where Y (for {@link RotaryAxis#A}) or X (for {@link RotaryAxis#B}) and Z are zero, so it can
 * only be moved along the rotary axis in the design.
 *
 * @author Joacim Breiler
 */
public class MeshModel extends Raster {
    private static final double EPSILON = 1e-9;
    private static final double DIAMETER_TOLERANCE = 1e-3;
    private static final StlDepthMapRasterizer RASTERIZER = new StlDepthMapRasterizer();
    private static final List<EntitySetting> RASTER_ONLY_SETTINGS = List.of(
            EntitySetting.RASTER_POWER_CURVE,
            EntitySetting.RASTER_LEVELS,
            EntitySetting.RASTER_INVERT,
            EntitySetting.RASTER_DEPTH_MAPPING,
            EntitySetting.RASTER_DEPTH_DETAIL,
            EntitySetting.RASTER_DEPTH_SMOOTHING,
            EntitySetting.RASTER_DEPTH_CONTRAST,
            EntitySetting.RASTER_DEPTH_EMPHASIS,
            EntitySetting.ROUGHING);

    private final StlMesh mesh;
    private StlMesh alignedMesh;
    private double rotationX;
    private double rotationY;
    private double rotationZ;
    private RotaryAxis rotaryAxis = RotaryAxis.NONE;
    private double stockDiameter;
    private MeshStrategy strategy = MeshStrategy.FINISH;
    private IndexedSides indexedSides = IndexedSides.FOUR;
    private double toolReach;
    private volatile PlacedMesh placedMesh;

    public MeshModel(StlMesh mesh) {
        this(mesh, 0, 0, 0);
    }

    /**
     * Creates a model aligned by the given rotations, sized to the footprint of the aligned model
     * with its target depth set to the height of the aligned model.
     *
     * @param mesh      the model as it was imported
     * @param rotationX the rotation around the X axis in degrees
     * @param rotationY the rotation around the Y axis in degrees
     * @param rotationZ the rotation around the Z axis in degrees
     */
    public MeshModel(StlMesh mesh, double rotationX, double rotationY, double rotationZ) {
        this(mesh, mesh.rotate(rotationX, rotationY, rotationZ), rotationX, rotationY, rotationZ);
    }

    private MeshModel(StlMesh mesh, StlMesh alignedMesh, double rotationX, double rotationY, double rotationZ) {
        super(RASTERIZER.rasterize(alignedMesh));
        this.mesh = mesh;
        this.alignedMesh = alignedMesh;
        this.rotationX = rotationX;
        this.rotationY = rotationY;
        this.rotationZ = rotationZ;

        setName("3D model");
        setCutType(CutType.HEIGHT_MAP);
        setTargetDepth(alignedMesh.getHeight());
        Rectangle2D.Double bounds = alignedMesh.getBounds();
        setSize(new Size(bounds.width, bounds.height));
    }

    public StlMesh getMesh() {
        return mesh;
    }

    public double getRotationX() {
        return rotationX;
    }

    public void setRotationX(double degrees) {
        setModelRotation(degrees, rotationY, rotationZ);
    }

    public double getRotationY() {
        return rotationY;
    }

    public void setRotationY(double degrees) {
        setModelRotation(rotationX, degrees, rotationZ);
    }

    public double getRotationZ() {
        return rotationZ;
    }

    public void setRotationZ(double degrees) {
        setModelRotation(rotationX, rotationY, degrees);
    }

    /**
     * Aligns the model by rotating it, first around the X axis, then around the Y axis and last
     * around the Z axis. The model keeps its center and scale in the design, and the target depth
     * follows the new height of the model.
     */
    public void setModelRotation(double degreesX, double degreesY, double degreesZ) {
        if (degreesX == rotationX && degreesY == rotationY && degreesZ == rotationZ) {
            return;
        }

        rotationX = degreesX;
        rotationY = degreesY;
        rotationZ = degreesZ;
        applyAlignment(mesh.rotate(degreesX, degreesY, degreesZ));
    }

    private void applyAlignment(StlMesh newAlignedMesh) {
        Rectangle2D oldPixels = getRelativeShape().getBounds2D();
        Rectangle2D.Double oldBounds = alignedMesh.getBounds();
        AffineTransform transform = new AffineTransform(getTransform());
        double pixelScaleX = transform.deltaTransform(new Point2D.Double(1, 0), null).distance(0, 0);
        double pixelScaleY = transform.deltaTransform(new Point2D.Double(0, 1), null).distance(0, 0);
        double worldPerModelX = worldPerModel(pixelScaleX, oldPixels.getWidth(), oldBounds.width);
        double worldPerModelY = worldPerModel(pixelScaleY, oldPixels.getHeight(), oldBounds.height);
        double depthPerModel = alignedMesh.getHeight() > EPSILON
                ? (getTargetDepth() - getStartDepth()) / alignedMesh.getHeight()
                : worldPerModelY;
        Point2D center = getCenter();

        BufferedImage image = RASTERIZER.rasterize(newAlignedMesh);
        Rectangle2D.Double newBounds = newAlignedMesh.getBounds();
        double newPixelScaleX = worldPerModelX * newBounds.width / image.getWidth();
        double newPixelScaleY = worldPerModelY * newBounds.height / image.getHeight();
        if (pixelScaleX > EPSILON && pixelScaleY > EPSILON && newPixelScaleX > EPSILON && newPixelScaleY > EPSILON) {
            transform.scale(newPixelScaleX / pixelScaleX, newPixelScaleY / pixelScaleY);
        }

        alignedMesh = newAlignedMesh;
        replaceImage(image);
        setTransform(transform);
        setCenter(center);
        setTargetDepth(getStartDepth() + newAlignedMesh.getHeight() * depthPerModel);
        notifyEvent(new EntityEvent(this, EventType.RESIZED));
    }

    private static double worldPerModel(double worldPerPixel, double pixels, double modelSize) {
        return modelSize > EPSILON ? worldPerPixel * pixels / modelSize : 1;
    }

    public RotaryAxis getRotaryAxis() {
        return rotaryAxis;
    }

    /**
     * Selects the rotary axis to turn the stock around while carving. The stock diameter is made
     * large enough to hold the model if it is not already.
     */
    public void setRotaryAxis(RotaryAxis rotaryAxis) {
        this.rotaryAxis = rotaryAxis == null ? RotaryAxis.NONE : rotaryAxis;
        if (!isRotary() && strategy == MeshStrategy.INDEXED_FINISH) {
            setStrategy(MeshStrategy.FINISH);
        }
        if (centerOnRotaryAxis()) {
            notifyEvent(new EntityEvent(this, EventType.MOVED));
        }
        double modelDiameter = getModelDiameter();
        if (this.rotaryAxis != RotaryAxis.NONE && stockDiameter < modelDiameter) {
            // The mesh is stored in floats, so a model that is a whole number wide comes out a hair wider
            stockDiameter = Math.ceil(modelDiameter - DIAMETER_TOLERANCE);
        }
        notifyEvent(new EntityEvent(this, EventType.SETTINGS_CHANGED));
    }

    public boolean isRotary() {
        return rotaryAxis != RotaryAxis.NONE;
    }

    @Override
    public void setTransform(AffineTransform transform) {
        super.setTransform(transform);
        centerOnRotaryAxis();
    }

    @Override
    public void applyTransform(AffineTransform transform) {
        super.applyTransform(transform);
        centerOnRotaryAxis();
    }

    @Override
    public void move(Point2D deltaMovement) {
        super.move(deltaMovement);
        centerOnRotaryAxis();
    }

    @Override
    public void scale(double sx, double sy) {
        super.scale(sx, sy);
        centerOnRotaryAxis();
    }

    @Override
    public void rotate(Point2D center, double angle) {
        super.rotate(center, angle);
        centerOnRotaryAxis();
    }

    /**
     * Moves the model across the rotary axis so it is centered on it, where it is carved.
     *
     * @return true if the model was moved
     */
    private boolean centerOnRotaryAxis() {
        // Called by the superclass constructor before the rotary axis is initialized
        if (rotaryAxis == null || !isRotary()) {
            return false;
        }
        Point2D center = getCenter();
        double offsetX = rotaryAxis == RotaryAxis.B ? -center.getX() : 0;
        double offsetY = rotaryAxis == RotaryAxis.A ? -center.getY() : 0;
        if (Math.abs(offsetX) < EPSILON && Math.abs(offsetY) < EPSILON) {
            return false;
        }
        getTransform().preConcatenate(AffineTransform.getTranslateInstance(offsetX, offsetY));
        return true;
    }

    /**
     * @return the diameter of the round stock that is turned by the rotary axis
     */
    public double getStockDiameter() {
        return stockDiameter;
    }

    public void setStockDiameter(double stockDiameter) {
        this.stockDiameter = Math.max(0, stockDiameter);
        notifyEvent(new EntityEvent(this, EventType.SETTINGS_CHANGED));
    }

    public MeshStrategy getStrategy() {
        return strategy;
    }

    /**
     * Selects how the model is carved. The indexed finish needs a rotary axis, and when it is first
     * selected the tool reach is set to reach the rotary axis.
     */
    public void setStrategy(MeshStrategy strategy) {
        this.strategy = strategy == null ? MeshStrategy.FINISH : strategy;
        if (this.strategy == MeshStrategy.INDEXED_FINISH && toolReach <= 0) {
            toolReach = Math.ceil(Math.max(stockDiameter, getModelDiameter()) / 2 - DIAMETER_TOLERANCE);
        }
        super.setRoughing(this.strategy == MeshStrategy.ROUGHING);
    }

    @Override
    public void setRoughing(boolean roughing) {
        if (roughing) {
            setStrategy(MeshStrategy.ROUGHING);
        } else if (strategy == MeshStrategy.ROUGHING) {
            setStrategy(MeshStrategy.FINISH);
        }
    }

    @Override
    public boolean isRoughing() {
        return strategy == MeshStrategy.ROUGHING;
    }

    public IndexedSides getIndexedSides() {
        return indexedSides;
    }

    /**
     * Selects how many fixed sides the indexed finish carves the model from.
     */
    public void setIndexedSides(IndexedSides indexedSides) {
        this.indexedSides = indexedSides == null ? IndexedSides.FOUR : indexedSides;
        notifyEvent(new EntityEvent(this, EventType.SETTINGS_CHANGED));
    }

    /**
     * @return how deep below the surface of the round stock the tool can cut before the tool holder
     * would hit the stock, which limits how deep the indexed sides are carved
     */
    public double getToolReach() {
        return toolReach;
    }

    public void setToolReach(double toolReach) {
        this.toolReach = Math.max(0, toolReach);
        notifyEvent(new EntityEvent(this, EventType.SETTINGS_CHANGED));
    }

    /**
     * @return the diameter the stock needs to hold the whole model when it is turned by the rotary
     * axis, or zero if no rotary axis is selected
     */
    public double getModelDiameter() {
        if (!isRotary()) {
            return 0;
        }

        float[] coordinates = getPlacedMesh().getCoordinates();
        int radialAxis = rotaryAxis == RotaryAxis.A ? 1 : 0;
        double maxRadiusSquared = 0;
        for (int i = 0; i < coordinates.length; i += 3) {
            double radial = coordinates[i + radialAxis];
            double z = coordinates[i + 2];
            maxRadiusSquared = Math.max(maxRadiusSquared, radial * radial + z * z);
        }
        return Math.sqrt(maxRadiusSquared) * 2;
    }

    /**
     * Returns the aligned model where it will be carved, in millimeters. Without a rotary axis
     * the footprint of the model follows the entity in the design, its top is at the start depth
     * and its bottom at the target depth. With a rotary axis the model is centered on the rotary
     * axis and scaled evenly around it.
     *
     * @return the model placed in machine coordinates
     */
    public StlMesh getPlacedMesh() {
        Placement placement = new Placement(alignedMesh, new AffineTransform(getTransform()), getStartDepth(),
                getTargetDepth(), rotaryAxis);
        PlacedMesh cached = placedMesh;
        if (cached != null && cached.placement().equals(placement)) {
            return cached.mesh();
        }
        StlMesh mesh = placeMesh();
        placedMesh = new PlacedMesh(placement, mesh);
        return mesh;
    }

    private StlMesh placeMesh() {
        AffineTransform transform = new AffineTransform(getTransform());
        Rectangle2D pixels = getRelativeShape().getBounds2D();
        Rectangle2D.Double bounds = alignedMesh.getBounds();
        double pixelsPerModelX = pixels.getWidth() / Math.max(bounds.width, EPSILON);
        double pixelsPerModelY = pixels.getHeight() / Math.max(bounds.height, EPSILON);
        double minZ = alignedMesh.getMinZ();
        double maxZ = alignedMesh.getMaxZ();
        double height = alignedMesh.getHeight();
        Point2D.Double point = new Point2D.Double();

        if (!isRotary()) {
            double startDepth = getStartDepth();
            double depth = getTargetDepth() - startDepth;
            return alignedMesh.transform(vertex -> {
                point.setLocation((vertex[0] - bounds.x) * pixelsPerModelX, (vertex[1] - bounds.y) * pixelsPerModelY);
                transform.transform(point, point);
                vertex[0] = point.x;
                vertex[1] = point.y;
                vertex[2] = -startDepth - (height > EPSILON ? (maxZ - vertex[2]) / height * depth : 0);
            });
        }

        double zScale = transform.deltaTransform(new Point2D.Double(0, pixelsPerModelY), null).distance(0, 0);
        double centerZ = (minZ + maxZ) / 2;
        return alignedMesh.transform(vertex -> {
            point.setLocation((vertex[0] - bounds.x) * pixelsPerModelX, (vertex[1] - bounds.y) * pixelsPerModelY);
            transform.transform(point, point);
            vertex[0] = point.x;
            vertex[1] = point.y;
            vertex[2] = (vertex[2] - centerZ) * zScale;
        });
    }

    private record Placement(StlMesh alignedMesh, AffineTransform transform, double startDepth, double targetDepth,
                             RotaryAxis rotaryAxis) {
    }

    private record PlacedMesh(Placement placement, StlMesh mesh) {
    }

    @Override
    public Entity copy() {
        MeshModel copy = new MeshModel(mesh, alignedMesh, rotationX, rotationY, rotationZ);
        copyPropertiesTo(copy);
        copy.setRoughing(isRoughing());
        copy.rotaryAxis = rotaryAxis;
        copy.stockDiameter = stockDiameter;
        copy.strategy = strategy;
        copy.indexedSides = indexedSides;
        copy.toolReach = toolReach;
        return copy;
    }

    @Override
    public EnumSet<EntitySetting> getSettings() {
        EnumSet<EntitySetting> settings = super.getSettings();
        RASTER_ONLY_SETTINGS.forEach(settings::remove);
        settings.addAll(List.of(
                EntitySetting.MODEL_ROTATION_X,
                EntitySetting.MODEL_ROTATION_Y,
                EntitySetting.MODEL_ROTATION_Z,
                EntitySetting.ROTARY_AXIS,
                EntitySetting.MESH_STRATEGY));
        if (isRotary()) {
            settings.add(EntitySetting.ROTARY_STOCK_DIAMETER);
            if (strategy == MeshStrategy.INDEXED_FINISH) {
                settings.add(EntitySetting.ROTARY_INDEXED_SIDES);
                settings.add(EntitySetting.ROTARY_TOOL_REACH);
            }
        }
        return settings;
    }

    @Override
    public Optional<Object> getEntitySetting(EntitySetting entitySetting) {
        return switch (entitySetting) {
            case MODEL_ROTATION_X -> Optional.of(rotationX);
            case MODEL_ROTATION_Y -> Optional.of(rotationY);
            case MODEL_ROTATION_Z -> Optional.of(rotationZ);
            case ROTARY_AXIS -> Optional.of(rotaryAxis);
            case ROTARY_STOCK_DIAMETER -> Optional.of(stockDiameter);
            case MESH_STRATEGY -> Optional.of(strategy);
            case ROTARY_INDEXED_SIDES -> Optional.of(indexedSides);
            case ROTARY_TOOL_REACH -> Optional.of(toolReach);
            default -> super.getEntitySetting(entitySetting);
        };
    }

    @Override
    public void setEntitySetting(EntitySetting entitySetting, Object value) {
        switch (entitySetting) {
            case MODEL_ROTATION_X -> setRotationX(((Number) value).doubleValue());
            case MODEL_ROTATION_Y -> setRotationY(((Number) value).doubleValue());
            case MODEL_ROTATION_Z -> setRotationZ(((Number) value).doubleValue());
            case ROTARY_AXIS -> setRotaryAxis(value instanceof RotaryAxis axis ? axis : RotaryAxis.valueOf(String.valueOf(value)));
            case ROTARY_STOCK_DIAMETER -> setStockDiameter(((Number) value).doubleValue());
            case MESH_STRATEGY -> setStrategy(value instanceof MeshStrategy meshStrategy ? meshStrategy : MeshStrategy.valueOf(String.valueOf(value)));
            case ROTARY_INDEXED_SIDES -> setIndexedSides(value instanceof IndexedSides sides ? sides : IndexedSides.valueOf(String.valueOf(value)));
            case ROTARY_TOOL_REACH -> setToolReach(((Number) value).doubleValue());
            default -> super.setEntitySetting(entitySetting, value);
        }
    }

    @Override
    public List<CutType> getAvailableCutTypes() {
        return List.of(CutType.NONE, CutType.HEIGHT_MAP);
    }
}
