package dev.vibe.fabric.screen;

import org.junit.Test;
import static org.junit.Assert.*;

public class CalcGraphTest {
    @Test public void acceptsCommonGraphNotation() {
        assertEquals("2*x^2", CalcGraph.expression("y=2x²"));
        assertEquals("(x+1)*(x-1)", CalcGraph.expression("f(x)=(x+1)(x-1)"));
        assertEquals("2*sin(x)", CalcGraph.expression("2sin(x)"));
    }
    @Test public void zoomKeepsThePointerAnchoredAndPanUsesWorldUnits() {
        var graph = new CalcGraph();
        double x = graph.worldX(131, 500), y = graph.worldY(83, 280);
        graph.zoom(.3, 131, 83, 500, 280);
        assertEquals(x, graph.worldX(131, 500), 1e-10);
        assertEquals(y, graph.worldY(83, 280), 1e-10);
        double center = graph.centerX;
        graph.pan(100, 0);
        assertEquals(center - 100 * graph.units, graph.centerX, 1e-10);
    }

    @Test public void curvesDoNotBridgePolesAndRetainDomainBoundaries() {
        var graph = new CalcGraph();
        var hyperbola = graph.sample(x -> 1 / (x - .0137), 500, 280);
        double pole = graph.pixelX(.0137, 500);
        assertFalse(hyperbola.isEmpty());
        assertTrue(hyperbola.stream().noneMatch(s -> s.x1() < pole && s.x2() > pole));
        var sqrt = graph.sample(Math::sqrt, 500, 280);
        assertFalse(sqrt.isEmpty());
        assertTrue(sqrt.stream().allMatch(s -> s.x1() >= 250));
        var steep = graph.sample(x -> 1000 * x, 500, 280);
        assertFalse(steep.isEmpty());
        assertTrue(steep.stream().allMatch(s -> s.y1() >= 0 && s.y2() <= 280));
    }
}
