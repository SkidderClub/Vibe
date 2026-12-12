package dev.vibe.hud;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/** Source paths used by the three bundled LiquidBounce health and armor symbols. */
public final class TargetHudIconArt {
    private static final Pattern TOKEN = Pattern.compile("[MLCHVZ]|[-+]?(?:[0-9]*\\.)?[0-9]+(?:[eE][-+]?[0-9]+)?");
    private TargetHudIconArt() { }

    public static BufferedImage load(String name) {
        String path = "/assets/vibe/targethud/liquidbounce/" + name + ".svg";
        try (InputStream stream = TargetHudIconArt.class.getResourceAsStream(path)) {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            Element root = factory.newDocumentBuilder().parse(stream).getDocumentElement();
            String[] box = root.getAttribute("viewBox").split(" +");
            BufferedImage image = new BufferedImage(72, 72, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = image.createGraphics();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.scale(72 / Double.parseDouble(box[2]), 72 / Double.parseDouble(box[3]));
                NodeList paths = root.getElementsByTagName("path");
                for (int i = 0; i < paths.getLength(); i++) {
                    Element e = (Element)paths.item(i);
                    g.setColor(Color.decode(e.getAttribute("fill")));
                    g.fill(shape(e.getAttribute("d")));
                }
            } finally { g.dispose(); }
            return image;
        } catch (Exception error) {
            throw new IllegalStateException("Cannot load TargetHUD icon " + name, error);
        }
    }

    private static Path2D shape(String data) {
        Path2D path = new Path2D.Double();
        List<String> tokens = new ArrayList<>();
        Matcher matcher = TOKEN.matcher(data);
        while (matcher.find()) tokens.add(matcher.group());
        String command = "M";
        for (int i = 0; i < tokens.size();) {
            if (Character.isLetter(tokens.get(i).charAt(0))) command = tokens.get(i++);
            if ("Z".equals(command)) {
                path.closePath();
                command = "M";
                continue;
            }
            int count = "C".equals(command) ? 6 : "H".equals(command) || "V".equals(command) ? 1 : 2;
            double[] v = new double[count];
            for (int j = 0; j < count; j++) v[j] = Double.parseDouble(tokens.get(i++));
            switch (command) {
                case "M": path.moveTo(v[0], v[1]); command = "L"; break;
                case "L": path.lineTo(v[0], v[1]); break;
                case "H": path.lineTo(v[0], path.getCurrentPoint().getY()); break;
                case "V": path.lineTo(path.getCurrentPoint().getX(), v[0]); break;
                case "C": path.curveTo(v[0], v[1], v[2], v[3], v[4], v[5]); break;
                default: throw new IllegalArgumentException(command);
            }
        }
        return path;
    }
}
