package com.willwinder.ugs.designer.io.ugsd;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.willwinder.ugs.designer.constraint.Constraint;
import com.willwinder.ugs.designer.entities.Entity;
import com.willwinder.ugs.designer.entities.EntityGroup;
import com.willwinder.ugs.designer.entities.cuttable.Cuttable;
import com.willwinder.ugs.designer.entities.cuttable.Ellipse;
import com.willwinder.ugs.designer.entities.cuttable.Path;
import com.willwinder.ugs.designer.entities.cuttable.Point;
import com.willwinder.ugs.designer.entities.cuttable.MeshModel;
import com.willwinder.ugs.designer.entities.cuttable.Raster;
import com.willwinder.ugs.designer.entities.cuttable.Rectangle;
import com.willwinder.ugs.designer.entities.cuttable.Text;
import com.willwinder.ugs.designer.io.AffineTransformSerializer;
import com.willwinder.ugs.designer.io.DesignWriter;
import com.willwinder.ugs.designer.io.DesignWriterException;
import com.willwinder.ugs.designer.io.ugsd.v1.ConstraintV1;
import com.willwinder.ugs.designer.io.ugsd.v1.CutTypeV1;
import com.willwinder.ugs.designer.io.ugsd.v1.CuttableEntityV1;
import com.willwinder.ugs.designer.io.ugsd.v1.DesignV1;
import com.willwinder.ugs.designer.io.ugsd.v1.DirectionTypeV1;
import com.willwinder.ugs.designer.io.ugsd.v1.EntityEllipseV1;
import com.willwinder.ugs.designer.io.ugsd.v1.EntityGroupV1;
import com.willwinder.ugs.designer.io.ugsd.v1.EntityPathSegmentV1;
import com.willwinder.ugs.designer.io.ugsd.v1.EntityPathTypeV1;
import com.willwinder.ugs.designer.io.ugsd.v1.EntityPathV1;
import com.willwinder.ugs.designer.io.ugsd.v1.EntityPointV1;
import com.willwinder.ugs.designer.io.ugsd.v1.EntityMeshV1;
import com.willwinder.ugs.designer.io.ugsd.v1.EntityRasterV1;
import com.willwinder.ugs.designer.io.ugsd.v1.EntityRectangleV1;
import com.willwinder.ugs.designer.io.ugsd.v1.EntityTextV1;
import com.willwinder.ugs.designer.io.ugsd.v1.EntityV1;
import com.willwinder.ugs.designer.io.ugsd.v1.PlungeTypeV1;
import com.willwinder.ugs.designer.io.ugsd.v1.SettingsV1;
import com.willwinder.ugs.designer.io.ugsd.v1.ToolPathDirectionTypeV1;
import com.willwinder.ugs.designer.logic.Controller;
import org.apache.commons.io.IOUtils;
import org.apache.commons.lang3.StringUtils;

import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.PathIterator;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Writes the design to a stream or file in the latest design format.
 *
 * @author Joacim Breiler
 */
public class UgsDesignWriter implements DesignWriter {
    @Override
    public void write(File file, Controller controller) {
        try {
            write(new FileOutputStream(file), controller);
        } catch (FileNotFoundException e) {
            throw new DesignWriterException("Could not write to file", e);
        }
    }

    @Override
    public void write(OutputStream outputStream, Controller controller) {
        try {
            Gson gson = createGsonParser();
            DesignV1 design = new DesignV1();

            EntityGroup rootEntity = controller.getModel().getRootEntity();
            List<Constraint> constraints = controller.getModel().getConstraintManager().getActiveConstraints();
            Map<Entity, String> ids = assignIds(constraints);
            Map<Entity, String> writtenIds = new IdentityHashMap<>();
            design.setEntities(rootEntity.getChildren().stream().map(entity -> convertToEntity(entity, ids, writtenIds)).toList());
            List<ConstraintV1> constraintsV1 = convertConstraints(constraints, writtenIds);
            design.setConstraints(constraintsV1.isEmpty() ? null : constraintsV1);
            design.setTool(controller.getSettings().getCurrentToolSnapshot());
            design.setSettings(SettingsV1.fromInternal(controller.getSettings()));
            IOUtils.write(gson.toJson(design), outputStream, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new DesignWriterException("Could not write to file", e);
        }
    }

    private static Gson createGsonParser() {
        return new GsonBuilder()
                .registerTypeAdapter(AffineTransform.class, new AffineTransformSerializer())
                .setPrettyPrinting()
                .create();
    }

    private static Map<Entity, String> assignIds(List<Constraint> constraints) {
        Map<Entity, String> ids = new IdentityHashMap<>();
        constraints.forEach(constraint -> {
            ids.computeIfAbsent(constraint.getReference(), _ -> String.valueOf(ids.size() + 1));
            ids.computeIfAbsent(constraint.getTarget(), _ -> String.valueOf(ids.size() + 1));
        });
        return ids;
    }

    private static List<ConstraintV1> convertConstraints(List<Constraint> constraints, Map<Entity, String> writtenIds) {
        return constraints.stream()
                .filter(constraint -> writtenIds.containsKey(constraint.getReference()) && writtenIds.containsKey(constraint.getTarget()))
                .map(constraint -> ConstraintV1.fromInternal(constraint, writtenIds.get(constraint.getReference()), writtenIds.get(constraint.getTarget())))
                .toList();
    }

    private EntityV1 convertToEntity(Entity entity) {
        return convertToEntity(entity, Map.of(), new IdentityHashMap<>());
    }

    private EntityV1 convertToEntity(Entity entity, Map<Entity, String> ids, Map<Entity, String> writtenIds) {
        EntityV1 result;
        switch (entity) {
            case EntityGroup entityGroup -> result = parseGroup(entityGroup, ids, writtenIds);
            case Rectangle rectangle -> result = parseRectangle(rectangle);
            case Ellipse _ -> result = parseEllipse(entity);
            case Path _ -> result = parsePath(entity);
            case Point _ -> result = parsePoint(entity);
            case Text text -> result = parseText(text);
            case MeshModel meshModel -> result = parseMeshModel(meshModel);
            case Raster raster -> result = parseRaster(raster);
            case null, default -> {
                return null;
            }
        }

        if (StringUtils.isNotEmpty(entity.getName())) {
            result.setName(entity.getName());
        }

        String id = ids.get(entity);
        if (id != null) {
            result.setId(id);
            writtenIds.put(entity, id);
        }

        if (entity instanceof Cuttable cuttable && result instanceof CuttableEntityV1 cuttableEntity) {
            cuttableEntity.setName(cuttableEntity.getName());
            cuttableEntity.setStartDepth(cuttable.getStartDepth());
            cuttableEntity.setCutDepth(cuttable.getTargetDepth());
            cuttableEntity.setCutType(CutTypeV1.fromCutType(cuttable.getCutType()));
            cuttableEntity.setHidden(cuttable.isHidden());
            cuttableEntity.setSpindleSpeed(cuttable.getSpindleSpeed());
            cuttableEntity.setPasses(cuttable.getPasses());
            cuttableEntity.setFeedRate(cuttable.getFeedRate());
            cuttableEntity.setLeadInPercent(cuttable.getLeadInPercent());
            cuttableEntity.setToolPathAngle(cuttable.getToolPathAngle());
            cuttableEntity.setDirection(DirectionTypeV1.fromDirection(cuttable.getDirection()));
            cuttableEntity.setPlungeType(PlungeTypeV1.fromPlungeType(cuttable.getPlungeType()));
            cuttableEntity.setToolPathDirection(ToolPathDirectionTypeV1.fromDirection(cuttable.getToolPathDirection()));
            cuttableEntity.setFinishingPass(cuttable.isFinishingPass());
            cuttableEntity.setStockToLeave(cuttable.getStockToLeave());
            cuttableEntity.setFinishingPassDirection(ToolPathDirectionTypeV1.fromDirection(cuttable.getFinishingPassDirection()));
            cuttableEntity.setLineSpacing(cuttable.getLineSpacing());
            cuttableEntity.setTabs(cuttable.hasTabs());
            cuttableEntity.setTabCount(cuttable.getTabCount());
        }
        return result;
    }

    private EntityV1 parseMeshModel(MeshModel meshModel) {
        EntityMeshV1 entity = new EntityMeshV1();
        entity.setTransform(meshModel.getTransform());
        entity.setMesh(meshModel.getMesh().toBinaryStl());
        entity.setRotation(meshModel.getRotationX(), meshModel.getRotationY(), meshModel.getRotationZ());
        entity.setRotaryAxis(meshModel.getRotaryAxis());
        entity.setStockDiameter(meshModel.getStockDiameter());
        entity.setRoughing(meshModel.isRoughing());
        entity.setStrategy(meshModel.getStrategy());
        entity.setIndexedSides(meshModel.getIndexedSides(), meshModel.getToolReach());
        return entity;
    }

    private EntityV1 parseRaster(Raster raster) {
        EntityRasterV1 entity = new EntityRasterV1();
        entity.setTransform(raster.getTransform());
        entity.setImage(raster.getImageData());
        entity.setLevels(raster.getLevels());
        entity.setInvert(raster.isInvert());
        entity.setRoughing(raster.isRoughing());
        entity.setDepthMapping(raster.isDepthMapping());
        entity.setDepthDetail(raster.getDepthDetail());
        entity.setDepthSmoothing(raster.getDepthSmoothing());
        entity.setDepthContrast(raster.getDepthContrast());
        entity.setDepthEmphasis(raster.getDepthEmphasis());
        entity.setRawDepthData(raster.getRawDepthData());
        entity.setPowerCurveControlPoints(raster.getPowerCurveControlPoints());
        return entity;
    }

    private EntityV1 parseText(Text entity) {
        EntityTextV1 text = new EntityTextV1();
        text.setTransform(entity.getTransform());
        text.setText(entity.getText());
        text.setFontName(entity.getFontFamily());
        return text;
    }

    private EntityV1 parsePath(Entity entity) {
        EntityPathV1 path = new EntityPathV1();
        path.setTransform(entity.getTransform());
        path.setSegments(convertPathToSegments(entity));
        return path;
    }

    private EntityV1 parseEllipse(Entity entity) {
        EntityEllipseV1 ellipse = new EntityEllipseV1();
        ellipse.setTransform(entity.getTransform());
        return ellipse;
    }

    private EntityV1 parseRectangle(Rectangle entity) {
        EntityRectangleV1 rectangle = new EntityRectangleV1();
        rectangle.setTransform(entity.getTransform());
        rectangle.setCornerRadius(entity.getCornerRadius());
        return rectangle;
    }

    private EntityV1 parsePoint(Entity entity) {
        EntityPointV1 point = new EntityPointV1();
        point.setTransform(entity.getTransform());
        return point;
    }

    private EntityV1 parseGroup(EntityGroup entity, Map<Entity, String> ids, Map<Entity, String> writtenIds) {
        EntityGroupV1 group = new EntityGroupV1();
        group.setChildren(entity.getChildren().stream()
                .filter(Cuttable.class::isInstance)
                .map(child -> convertToEntity(child, ids, writtenIds))
                .toList());
        return group;
    }

    private List<EntityPathSegmentV1> convertPathToSegments(Entity entity) {
        List<EntityPathSegmentV1> segments = new ArrayList<>();
        Shape shape = entity.getRelativeShape();
        PathIterator pathIterator = shape.getPathIterator(new AffineTransform());
        double[] coordinates = new double[8];
        while (!pathIterator.isDone()) {
            Arrays.fill(coordinates, 0);
            int segmentType = pathIterator.currentSegment(coordinates);
            segments.add(convertCoordinatesToPathSegment(segmentType, coordinates));
            pathIterator.next();
        }
        return segments;
    }

    private EntityPathSegmentV1 convertCoordinatesToPathSegment(int segmentType, double[] coordinates) {
        EntityPathSegmentV1 segment = new EntityPathSegmentV1();
        List<Double[]> coordinateList = new ArrayList<>();

        if (segmentType == PathIterator.SEG_CUBICTO) {
            segment.setType(EntityPathTypeV1.CUBIC_TO);
            coordinateList.add(new Double[]{coordinates[0], coordinates[1]});
            coordinateList.add(new Double[]{coordinates[2], coordinates[3]});
            coordinateList.add(new Double[]{coordinates[4], coordinates[5]});
        } else if (segmentType == PathIterator.SEG_QUADTO) {
            segment.setType(EntityPathTypeV1.QUAD_TO);
            coordinateList.add(new Double[]{coordinates[0], coordinates[1]});
            coordinateList.add(new Double[]{coordinates[2], coordinates[3]});
        } else if (segmentType == PathIterator.SEG_LINETO) {
            segment.setType(EntityPathTypeV1.LINE_TO);
            coordinateList.add(new Double[]{coordinates[0], coordinates[1]});
        } else if (segmentType == PathIterator.SEG_MOVETO) {
            segment.setType(EntityPathTypeV1.MOVE_TO);
            coordinateList.add(new Double[]{coordinates[0], coordinates[1]});
        } else {
            segment.setType(EntityPathTypeV1.CLOSE);
        }
        segment.setCoordinates(coordinateList);
        return segment;
    }

    public String serialize(List<Entity> entities) {
        Gson gson = createGsonParser();
        return gson.toJson(entities.stream()
                .map(this::convertToEntity)
                .toList());
    }
}
