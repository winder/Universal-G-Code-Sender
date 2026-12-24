package com.willwinder.ugs.designer.io.dxf;

import com.willwinder.ugs.designer.entities.cuttable.Group;
import com.willwinder.ugs.designer.entities.cuttable.Path;
import com.willwinder.ugs.designer.model.Design;
import com.willwinder.ugs.designer.model.path.Segment;
import com.willwinder.ugs.designer.utils.PathUtils;
import com.willwinder.universalgcodesender.utils.Settings;
import org.apache.commons.io.IOUtils;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.awt.geom.PathIterator;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class DxfReaderTest  {
    @Test
    public void readDxf11() {
        DxfReader reader = new DxfReader(new Settings());
        Design design = reader.read(DxfReader.class.getResourceAsStream("/R11.dxf")).orElse(null);
        assertNotNull(design);

        Group root = (Group) design.getEntities().get(0);
        Group layer = (Group) root.getChildren().get(0);

        assertEquals("LAYER_1", layer.getName());
        assertEquals(1, layer.getChildren().size());

        Group polylines = (Group) layer.getChildren().get(0);
        assertEquals(21, polylines.getChildren().size());
    }

    @Test
    public void readDxf14() {
        DxfReader reader = new DxfReader(new Settings());
        Design design = reader.read(DxfReader.class.getResourceAsStream("/R14.dxf")).orElse(null);
        assertNotNull(design);

        Group root = (Group) design.getEntities().get(0);
        Group layer = (Group) root.getChildren().get(0);

        assertEquals("LAYER_1", layer.getName());
        assertEquals(2, layer.getChildren().size());

        Group polylines = (Group) layer.getChildren().get(0);
        assertEquals(19, polylines.getChildren().size());

        Group ellipses = (Group) layer.getChildren().get(1);
        assertEquals(2, ellipses.getChildren().size());
    }

    @Test
    public void readClosedPolylineShouldAddLineToFirstVertex() {
        Path path = readPolyline(lwPolyline(1, "0 0 0", "20 0 0", "20 10 0", "0 10 0"));

        List<Segment> segments = PathUtils.getSegments(path.getShape());
        assertEquals(6, segments.size());
        assertEquals(new Point2D.Double(0, 0), segments.get(4).getPoint(0));
        assertTrue(path.isClosed());
    }

    @Test
    public void readOpenPolylineShouldNotBeClosed() {
        Path path = readPolyline(lwPolyline(0, "0 0 0", "20 0 0", "20 10 0", "0 10 0"));

        assertEquals(4, PathUtils.getSegments(path.getShape()).size());
        assertFalse(path.isClosed());
    }

    @Test
    public void readPolylineWithBulgesShouldAddArcs() {
        // A slot going counter clockwise with a half circle to the right and one to the left
        Path path = readPolyline(lwPolyline(1, "0 0 0", "20 0 1", "20 10 0", "0 10 1"));

        assertBounds(path, -5, 0, 30, 10);
        assertTrue(path.isClosed());
    }

    @Test
    public void readPolylineWithNegativeBulgeShouldAddClockwiseArc() {
        double quarterCircle = Math.tan(Math.toRadians(90) / 4);

        Path counterClockwise = readPolyline(lwPolyline(0, "0 0 " + quarterCircle, "10 10 0"));
        assertPointsOnCircle(counterClockwise, 0, 10, 10);

        Path clockwise = readPolyline(lwPolyline(0, "0 0 " + -quarterCircle, "10 10 0"));
        assertPointsOnCircle(clockwise, 10, 0, 10);
    }

    @Test
    public void readPolylineWithVertexEntitiesShouldAddArcs() {
        Path path = readPolyline("""
                0
                POLYLINE
                8
                0
                66
                1
                70
                1
                0
                VERTEX
                8
                0
                10
                0.0
                20
                0.0
                42
                1.0
                0
                VERTEX
                8
                0
                10
                10.0
                20
                0.0
                42
                1.0
                0
                SEQEND
                """);

        assertBounds(path, 0, -5, 10, 10);
        assertPointsOnCircle(path, 5, 0, 5);
        assertTrue(path.isClosed());
    }

    private static Path readPolyline(String entity) {
        String dxf = "0\nSECTION\n2\nENTITIES\n" + entity + "0\nENDSEC\n0\nEOF\n";
        DxfReader reader = new DxfReader(new Settings());
        Design design = reader.read(IOUtils.toInputStream(dxf, StandardCharsets.UTF_8)).orElseThrow();

        Group root = (Group) design.getEntities().get(0);
        Group layer = (Group) root.getChildren().get(0);
        Group polylines = (Group) layer.getChildren().get(0);
        assertEquals(1, polylines.getChildren().size());
        return (Path) polylines.getChildren().get(0);
    }

    /**
     * Creates a LWPOLYLINE entity with vertices given as "x y bulge"
     */
    private static String lwPolyline(int flags, String... vertices) {
        StringBuilder result = new StringBuilder("0\nLWPOLYLINE\n8\n0\n90\n" + vertices.length + "\n70\n" + flags + "\n");
        for (String vertex : vertices) {
            String[] values = vertex.split(" ");
            result.append("10\n").append(values[0])
                    .append("\n20\n").append(values[1])
                    .append("\n42\n").append(values[2]).append("\n");
        }
        return result.toString();
    }

    private static void assertBounds(Path path, double x, double y, double width, double height) {
        Rectangle2D bounds = path.getShape().getBounds2D();
        assertEquals(x, bounds.getX(), 0.01);
        assertEquals(y, bounds.getY(), 0.01);
        assertEquals(width, bounds.getWidth(), 0.01);
        assertEquals(height, bounds.getHeight(), 0.01);
    }

    private static void assertPointsOnCircle(Path path, double centerX, double centerY, double radius) {
        PathIterator iterator = path.getShape().getPathIterator(null, 0.001);
        double[] point = new double[6];
        int count = 0;
        for (; !iterator.isDone(); iterator.next()) {
            if (iterator.currentSegment(point) != PathIterator.SEG_CLOSE) {
                assertEquals(radius, Point2D.distance(centerX, centerY, point[0], point[1]), 0.01);
                count++;
            }
        }
        assertTrue("Expected an arc but got " + count + " points", count > 4);
    }
}
