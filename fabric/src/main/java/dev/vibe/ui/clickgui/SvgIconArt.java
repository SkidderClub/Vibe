package dev.vibe.ui.clickgui;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/** Rasterizes symbols from the bundled ClickGUI icon sheets. */
public final class SvgIconArt {
    private static final Pattern PATH_TOKEN = Pattern.compile("[MLCQZ]|[-+]?(?:[0-9]*\\.)?[0-9]+");
    private static final Map<String, Document> SHEETS = new HashMap<>();

    private SvgIconArt() { }

    private static Document symbols(String sheet) throws Exception {
        Document document = SHEETS.get(sheet);
        if (document == null) {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            try (InputStream input = SvgIconArt.class.getResourceAsStream("/assets/vibe/" + sheet + "/icons.svg")) {
                if (input == null) throw new IllegalStateException("Missing SVG icon sheet: " + sheet);
                document = factory.newDocumentBuilder().parse(input);
                SHEETS.put(sheet, document);
            }
        }
        return document;
    }

    public static BufferedImage rasterize(String sheet, String name, int pixels) {
        try {
            Document document = symbols(sheet);
            Element symbol = element(document, "symbol", name);
            BufferedImage image = new BufferedImage(pixels, pixels, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = image.createGraphics();
            try {
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
                graphics.scale(pixels / 24.0, pixels / 24.0);
                graphics.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                graphics.setColor(Color.WHITE);
                NodeList children = symbol.getChildNodes();
                for (int i = 0; i < children.getLength(); i++) {
                    if (!(children.item(i) instanceof Element)) continue;
                    Element child = (Element)children.item(i);
                    Shape shape = shape(child);
                    if ("currentColor".equals(child.getAttribute("fill"))) graphics.fill(shape);
                    if (!"none".equals(child.getAttribute("stroke"))) graphics.draw(shape);
                    if (child.hasAttribute("mask")) mask(document, graphics, child.getAttribute("mask"));
                }
            } finally { graphics.dispose(); }
            int[] data = image.getRGB(0, 0, pixels, pixels, null, 0, pixels);
            for (int i = 0; i < data.length; i++) data[i] |= 0xffffff;
            image.setRGB(0, 0, pixels, pixels, data, 0, pixels);
            return image;
        } catch (RuntimeException error) {
            throw error;
        } catch (Exception error) {
            throw new IllegalStateException("Cannot rasterize icon " + sheet + "/" + name, error);
        }
    }

    private static Element element(Document document, String tag, String id) {
        NodeList candidates = document.getElementsByTagName(tag);
        for (int i = 0; i < candidates.getLength(); i++) {
            Element candidate = (Element)candidates.item(i);
            if (id.equals(candidate.getAttribute("id"))) return candidate;
        }
        throw new IllegalArgumentException("Missing SVG " + tag + " " + id);
    }

    private static void mask(Document document, Graphics2D graphics, String reference) {
        String id = reference.substring(reference.indexOf('#') + 1, reference.indexOf(')'));
        NodeList children = element(document, "mask", id).getChildNodes();
        graphics.setComposite(AlphaComposite.Clear);
        for (int i = 0; i < children.getLength(); i++) {
            if (!(children.item(i) instanceof Element)) continue;
            Element child = (Element)children.item(i);
            if ("black".equals(child.getAttribute("fill"))) graphics.fill(shape(child));
        }
        graphics.setComposite(AlphaComposite.SrcOver);
    }

    private static double number(Element element, String attribute) {
        return element.hasAttribute(attribute) ? Double.parseDouble(element.getAttribute(attribute)) : 0;
    }

    private static Shape shape(Element e) {
        switch (e.getTagName()) {
            case "circle":
                double radius = number(e, "r");
                return new Ellipse2D.Double(number(e, "cx") - radius, number(e, "cy") - radius, radius * 2, radius * 2);
            case "ellipse":
                double rx = number(e, "rx"), ry = number(e, "ry");
                return new Ellipse2D.Double(number(e, "cx") - rx, number(e, "cy") - ry, rx * 2, ry * 2);
            case "rect":
                double corner = number(e, "rx") * 2;
                return new RoundRectangle2D.Double(number(e, "x"), number(e, "y"), number(e, "width"), number(e, "height"), corner, corner);
            case "polygon": return polygon(e.getAttribute("points"));
            case "path": return path(e.getAttribute("d"));
            default: throw new IllegalArgumentException("Unsupported SVG primitive " + e.getTagName());
        }
    }

    private static Shape polygon(String coordinates) {
        Path2D path = new Path2D.Double();
        String[] points = coordinates.split("[ ,]+");
        path.moveTo(Double.parseDouble(points[0]), Double.parseDouble(points[1]));
        for (int i = 2; i < points.length; i += 2)
            path.lineTo(Double.parseDouble(points[i]), Double.parseDouble(points[i + 1]));
        path.closePath();
        return path;
    }

    private static Shape path(String commands) {
        Path2D path = new Path2D.Double();
        ArrayList<String> tokens = new ArrayList<>();
        Matcher matcher = PATH_TOKEN.matcher(commands);
        while (matcher.find()) tokens.add(matcher.group());
        for (int i = 0; i < tokens.size();) {
            String command = tokens.get(i++);
            if (command.equals("Z")) { path.closePath(); continue; }
            int count = command.equals("C") ? 6 : command.equals("Q") ? 4 : 2;
            double[] p = new double[count];
            for (int coordinate = 0; coordinate < count; coordinate++) p[coordinate] = Double.parseDouble(tokens.get(i++));
            switch (command) {
                case "M": path.moveTo(p[0], p[1]); break;
                case "L": path.lineTo(p[0], p[1]); break;
                case "Q": path.quadTo(p[0], p[1], p[2], p[3]); break;
                case "C": path.curveTo(p[0], p[1], p[2], p[3], p[4], p[5]); break;
                default: throw new IllegalArgumentException(command);
            }
        }
        return path;
    }
}
