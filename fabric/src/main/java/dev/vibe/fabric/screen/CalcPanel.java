package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.google.gson.JsonParser;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Calculator hosted by the themed inventory. */
public final class CalcPanel extends AbstractWidget {
    private static final String TITLE = "Calc (Short for Calculator)";
    private static final int FIELD_HEIGHT = 16;
    private static final List<String> HISTORY = new ArrayList<>();
    private static final List<BigDecimal> MEMORY = new ArrayList<>();
    private static final int[] RADICES = {10, 16, 8, 2}, WORDS = {64, 32, 16, 8};
    private static final String[] BASES = {"DEC", "HEX", "OCT", "BIN"};
    private static final int[] CURVES = {0xff75e4c6, 0xffffb1d5, 0xffffd990, 0xff9fbeff};
    private static CalcPanel inventory;
    private enum Mode { Standard, Scientific, Graphing, Programmer, Date, Convert }
    private record Key(int x, int y, int width, int height, Runnable action) {
        boolean contains(double mx, double my) { return mx >= x && my >= y && mx < x + width && my < y + height; }
    }
    private record Field(EditBox box, int x, int y, int width) {
        boolean contains(double mx, double my) { return mx >= x && mx < x + width && my >= y && my < y + FIELD_HEIGHT; }
    }

    private final Minecraft client;
    private final Font font;
    private final EditBox input, second, baseCurrency, quoteCurrency;
    private final List<Key> keys = new ArrayList<>();
    private final List<Field> fields = new ArrayList<>();
    private Mode mode = Mode.Standard;
    private CalcArithmetic.Angle angle = CalcArithmetic.Angle.DEG;
    private EditBox selected;
    private List<String> details = List.of();
    private BigDecimal answer = BigDecimal.ZERO;
    private int base, word, category, from, to = 1, revision;
    private boolean open = true, expanded, menu, history, memories, evaluated, secondFunctions;
    private String result = "", graph = "sin(x)", lastGraphKey = "";
    private final CalcGraph viewport = new CalcGraph();
    private List<List<CalcGraph.Segment>> curves = List.of();
    private String[] functions = {"sin(x)"};
    private int graphX, graphY, graphW, graphH;
    private boolean graphDragging;
    private String graphError = "";

    public static CalcPanel forInventory(Minecraft client) {
        if (inventory == null) inventory = new CalcPanel(client);
        inventory.setFocused(false);
        inventory.visible = false;
        inventory.graphDragging = false;
        inventory.keys.clear();
        inventory.fields.clear();
        return inventory;
    }

    private CalcPanel(Minecraft client) {
        super(0, 0, 130, 166, Component.literal(TITLE));
        this.client = client;
        this.font = client.font;
        input = field("Expression", 220);
        second = field("Second date or offset", 16);
        baseCurrency = field("From currency", 3);
        quoteCurrency = field("To currency", 3);
        baseCurrency.setValue("EUR");
        quoteCurrency.setValue("USD");
    }

    private EditBox field(String hint, int limit) {
        var box = new EditBox(font, 0, 0, 80, 14, Component.literal(hint));
        box.setMaxLength(limit);
        box.setBordered(false);
        box.setHint(wii() ? Component.literal(hint).withStyle(style -> style.withColor(0x85878d).withShadowColor(0)) : Component.literal(hint));
        box.setResponder(text -> revision++);
        return box;
    }

    public void place(int inventoryLeft, int inventoryTop, int inventoryHeight, int screenWidth, boolean recipeBookOpen) {
        visible = !recipeBookOpen;
        if (!visible) setFocused(false);
        boolean compact = inventoryLeft < 102;
        expanded = open && (!compact || isFocused());
        if (!expanded) {
            setX(4);
            setY(Math.max(4, inventoryTop - 20));
            setWidth(Math.min(font.width(TITLE) + 14, screenWidth - 8));
            height = 16;
            return;
        }
        int w = compact ? Math.min(154, screenWidth - 8) : Math.min(171, inventoryLeft - 11);
        setWidth(w);
        height = inventoryHeight;
        setX(compact ? 4 : inventoryLeft - w - 7);
        setY(inventoryTop);
    }

    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
        keys.clear();
        fields.clear();
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        if (!expanded) {
            key(g, x, y, w, h, TITLE, true, () -> open = true);
            return;
        }
        dev.vibe.fabric.VibeFabric.HUD.containers.calculator(g, x, y, w, h);
        if (!xp()) {
            float titleScale = Math.min(1, (w - 30f) / font.width(TITLE));
            g.pose().pushMatrix().translate(x + 7, y + 10 - 7 * titleScale / 2).scale(titleScale);
            g.text(font, TITLE, 0, 0, wii() ? Wii.INK : Glass.TEXT, !wii());
            g.pose().popMatrix();
        }
        int head = xp() ? 4 : 20;
        key(g, x + w - (xp() ? 21 : 20), y + (xp() ? head : 3), 16, xp() ? 15 : 14, "−", false, () -> { open = false; select(null); });
        key(g, x + 5, y + head, w - (xp() ? 28 : 10), 15, mode.name() + "  ▾", menu, () -> {
            menu = !menu;
            history = memories = false;
        });
        if (menu) {
            int row = Math.min(19, (h - head - 22) / Mode.values().length);
            for (int i = 0; i < Mode.values().length; i++) {
                var entry = Mode.values()[i];
                key(g, x + 5, y + head + 19 + i * row, w - 10, row - 2, entry.name(), entry == mode, () -> mode(entry));
            }
            return;
        }
        int top = y + head + 18, left = x + 5;
        w -= 10;
        drawField(g, input, left, top, w);
        switch (mode) {
            case Standard, Scientific, Programmer -> arithmetic(g, left, top + 18, w, y + h - 5);
            case Graphing -> graph(g, left, top + 18, w, y + h - 5);
            case Date -> {
                drawField(g, second, left, top + 19, w);
                key(g, left, top + 41, w, 17, "Calculate date", true, this::evaluate);
                multiline(g, left + 3, top + 63, w - 6, result.isEmpty()
                        ? List.of("YYYY-MM-DD", "To date or offset", "e.g. +30d  −1m  +2y") : List.of(result));
                multiline(g, left + 3, top + 77, w - 6, details);
            }
            case Convert -> converter(g, left, top + 19, w);
        }
    }

    private void arithmetic(GuiGraphicsExtractor g, int x, int y, int w, int bottom) {
        line(g, result, x + 3, y + 5, w - 6);
        if (mode == Mode.Programmer && !details.isEmpty()) {
            multiline(g, x + 3, y + 10, w - 6, details);
            y += 10 * details.size();
        }
        String[] memory = {"MC", "MR", "M+", "M−", "MS", "H"};
        int memWidth = w / memory.length;
        for (int i = 0; i < memory.length; i++) {
            String label = memory[i];
            key(g, x + i * memWidth, y + 12, memWidth - 1, 13, label, false, () -> press(label));
        }
        y += 28;
        if (history || memories) {
            List<String> list = history ? HISTORY : MEMORY.stream().map(CalcArithmetic::format).toList();
            if (list.isEmpty()) multiline(g, x + 2, y + 3, w, List.of(history ? "No history" : "Memory is empty"));
            int capacity = Math.max(0, (bottom - y - 15) / 15);
            for (int i = 0; i < Math.min(capacity, list.size()); i++) {
                String row = list.get(i);
                key(g, x, y + i * 15, w, 14, row, false, () -> {
                    input.setValue(history ? row.substring(0, row.lastIndexOf(" = ")) : row);
                    history = memories = evaluated = false;
                });
            }
            if (history) key(g, x, bottom - 14, w, 14, "Clear history", false, HISTORY::clear);
            return;
        }
        String[][] pad = switch (mode) {
            case Scientific -> new String[][]{
                    {angle.label, "2nd", "π", "e", "C", "⌫"},
                    secondFunctions ? new String[]{"asin", "acos", "atan", "sinh", "cosh", "tanh"} : new String[]{"sin", "cos", "tan", "log", "ln", "exp"},
                    secondFunctions ? new String[]{"log2", "cbrt", "floor", "ceil", "rand", "mod"} : new String[]{"√", "x²", "^", "1/x", "|x|", "!"},
                    {"7", "8", "9", "(", ")", "÷"}, {"4", "5", "6", "−", "+", "×"},
                    {"1", "2", "3", "0", ".", "="}
            };
            case Programmer -> new String[][]{
                    {BASES[base], WORDS[word] + " bit", "&", "|", "xor", "~"}, {"<<", ">>", "%", "(", ")", "⌫"},
                    {"A", "B", "C", "D", "E", "F"}, {"7", "8", "9", "÷", "×", "CE"},
                    {"4", "5", "6", "−", "+", "="}, {"1", "2", "3", "0", "±", "AC"}
            };
            default -> new String[][]{
                    {"%", "CE", "C", "⌫"}, {"1/x", "x²", "√", "÷"}, {"7", "8", "9", "×"},
                    {"4", "5", "6", "−"}, {"1", "2", "3", "+"}, {"±", "0", ".", "="}
            };
        };
        int step = (bottom - y) / pad.length;
        for (int row = 0; row < pad.length; row++) for (int col = 0; col < pad[row].length; col++) {
            int dx = w * col / pad[row].length, width = w * (col + 1) / pad[row].length - dx;
            String label = pad[row][col];
            key(g, x + dx, y + row * step, width - 1, step - 1, label, label.equals("="), () -> press(label));
        }
    }

    private void press(String label) {
        String source = input.getValue();
        switch (label) {
            case "=" -> evaluate();
            case "H" -> { history = !history; memories = false; }
            case "MR" -> { memories = !memories; history = false; }
            case "MC" -> { MEMORY.clear(); memories = false; }
            case "MS" -> { MEMORY.addFirst(answer); if (MEMORY.size() > 25) MEMORY.removeLast(); }
            case "M+", "M−" -> {
                BigDecimal value = MEMORY.isEmpty() ? BigDecimal.ZERO : MEMORY.removeFirst();
                MEMORY.addFirst(label.equals("M+") ? value.add(answer) : value.subtract(answer));
            }
            case "C", "AC", "CE" -> {
                if (mode == Mode.Programmer && label.equals("C")) { insert("C", true); break; }
                if (label.equals("CE") && !evaluated) input.setValue(source.replaceFirst("[0-9A-Fa-f.]+$", ""));
                else input.setValue("");
                result = "";
                details = List.of();
                evaluated = false;
            }
            case "⌫" -> { if (!source.isEmpty()) { input.deleteChars(-1); evaluated = false; } }
            case "±" -> input.setValue(source.startsWith("-") ? source.substring(1) : "-" + source);
            case "DEG", "RAD", "GRAD" -> angle = CalcArithmetic.Angle.values()[(angle.ordinal() + 1) % 3];
            case "DEC", "HEX", "OCT", "BIN" -> {
                BigDecimal value = source.isBlank() ? BigDecimal.ZERO : number();
                base = (base + 1) % BASES.length;
                input.setValue(base == 0 ? value.toBigInteger().toString()
                        : CalcArithmetic.unsigned(value, WORDS[word]).toString(RADICES[base]).toUpperCase(Locale.ROOT));
                evaluate();
            }
            case "64 bit", "32 bit", "16 bit", "8 bit" -> { word = (word + 1) % WORDS.length; evaluate(); }
            case "2nd" -> secondFunctions = !secondFunctions;
            case "x²", "1/x", "√", "|x|" -> {
                if (evaluated) source = replacementAnswer();
                String pattern = switch (label) { case "x²" -> "(%s)^2"; case "1/x" -> "1/(%s)"; case "√" -> "sqrt(%s)"; default -> "abs(%s)"; };
                input.setValue(source.isBlank() && (label.equals("√") || label.equals("|x|"))
                        ? (label.equals("√") ? "sqrt(" : "abs(") : pattern.formatted(source.isBlank() ? "0" : source));
                evaluated = false;
            }
            case "sin", "cos", "tan", "asin", "acos", "atan", "sinh", "cosh", "tanh", "log", "log2", "ln", "exp",
                 "cbrt", "floor", "ceil", "rand" -> insert(label + "(", true);
            case "xor", "mod" -> insert(" " + label + " ", false);
            default -> insert(label, label.length() == 1 && (Character.isLetterOrDigit(label.charAt(0)) || ".π(".contains(label)));
        }
    }

    private void mode(Mode next) {
        mode = next;
        if (next == Mode.Graphing) angle = CalcArithmetic.Angle.RAD;
        menu = history = memories = evaluated = false;
        result = "";
        details = List.of();
        input.setValue(switch (next) {
            case Date -> LocalDate.now().toString();
            case Graphing -> graph;
            case Convert -> "1";
            default -> "";
        });
        if (next == Mode.Date) second.setValue("+1d");
        select(input);
    }

    private BigDecimal number() {
        return CalcArithmetic.evaluate(input.getValue(), angle, answer, BigDecimal.ZERO,
                mode == Mode.Programmer ? RADICES[base] : 10, mode == Mode.Programmer ? WORDS[word] : 0);
    }

    private void evaluate() {
        details = List.of();
        try {
            switch (mode) {
                case Date -> {
                    var values = CalcConversions.dates(input.getValue(), second.getValue());
                    result = values.getFirst();
                    details = values.subList(1, values.size());
                }
                case Convert -> {
                    var units = CalcConversions.CATEGORIES.get(category);
                    if (units.units().isEmpty()) { currency(number()); return; }
                    BigDecimal converted = CalcConversions.convert(number(), units, from, to);
                    result = CalcArithmetic.format(converted) + " " + units.units().get(to).name();
                }
                case Graphing -> {
                    String expression = input.getValue().strip();
                    if (expression.split(";", -1).length > CURVES.length) throw new IllegalArgumentException("Up to four functions");
                    graph = expression;
                    lastGraphKey = "";
                }
                default -> {
                    if (input.getValue().isBlank()) return;
                    answer = number();
                    result = replacementAnswer();
                    if (mode == Mode.Programmer) {
                        var unsigned = CalcArithmetic.unsigned(answer, WORDS[word]);
                        details = List.of("DEC " + answer.toBigInteger(), "HEX " + unsigned.toString(16).toUpperCase(Locale.ROOT));
                    }
                    HISTORY.addFirst(input.getValue() + " = " + result);
                    if (HISTORY.size() > 30) HISTORY.removeLast();
                    evaluated = true;
                }
            }
        } catch (IllegalArgumentException | ArithmeticException | java.time.DateTimeException bad) {
            result = mode == Mode.Date ? "Invalid date or offset" : "Invalid calculation";
            evaluated = false;
        }
    }

    private String replacementAnswer() {
        return mode == Mode.Programmer && base != 0
                ? CalcArithmetic.unsigned(answer, WORDS[word]).toString(RADICES[base]).toUpperCase(Locale.ROOT)
                : CalcArithmetic.format(answer);
    }

    private void insert(String value, boolean startsNew) {
        if (evaluated) input.setValue(startsNew ? "" : replacementAnswer());
        input.insertText(value);
        evaluated = false;
    }

    private void converter(GuiGraphicsExtractor g, int x, int y, int w) {
        var selectedCategory = CalcConversions.CATEGORIES.get(category);
        key(g, x, y, w, 15, selectedCategory.name() + "  ▾", false, this::nextCategory);
        if (selectedCategory.units().isEmpty()) {
            drawField(g, baseCurrency, x, y + 18, w / 2 - 2);
            drawField(g, quoteCurrency, x + w / 2 + 2, y + 18, w / 2 - 2);
            multiline(g, x + 3, y + 37, w - 6, List.of("Frankfurter reference rates"));
        } else {
            var units = selectedCategory.units();
            key(g, x, y + 18, w / 2 - 1, 15, units.get(from).name() + " ▾", false, () -> {
                from = Math.floorMod(from + pointerDirection, units.size());
                evaluate();
            });
            key(g, x + w / 2, y + 18, w / 2, 15, units.get(to).name() + " ▾", false, () -> {
                to = Math.floorMod(to + pointerDirection, units.size());
                evaluate();
            });
            key(g, x, y + 36, w, 14, "Swap units", false, () -> { int old = from; from = to; to = old; evaluate(); });
        }
        key(g, x, y + 54, w, 17, "Convert", true, this::evaluate);
        multiline(g, x + 3, y + 76, w - 6, List.of(result));
        if (!details.isEmpty()) multiline(g, x + 3, y + 90, w - 6, details);
    }

    private int pointerDirection = 1;
    private void nextCategory() {
        category = Math.floorMod(category + pointerDirection, CalcConversions.CATEGORIES.size());
        from = 0;
        to = 1;
        revision++;
        result = "";
        details = List.of();
    }

    private void currency(BigDecimal amount) {
        String base = baseCurrency.getValue().toUpperCase(Locale.ROOT), quote = quoteCurrency.getValue().toUpperCase(Locale.ROOT);
        if (!base.matches("[A-Z]{3}") || !quote.matches("[A-Z]{3}")) throw new IllegalArgumentException("Invalid ISO code");
        if (base.equals(quote)) { result = CalcArithmetic.format(amount) + " " + quote; return; }
        int token = ++revision;
        result = "Getting rate…";
        details = List.of();
        var request = HttpRequest.newBuilder(URI.create("https://api.frankfurter.dev/v2/rate/" + base + "/" + quote))
                .timeout(Duration.ofSeconds(6)).GET().build();
        CurrencyClient.HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .whenComplete((response, error) -> client.execute(() -> {
                    if (token != revision || mode != Mode.Convert) return;
                    try {
                        if (error != null || response.statusCode() != 200) throw new IllegalStateException();
                        var rate = JsonParser.parseString(response.body()).getAsJsonObject();
                        result = CalcArithmetic.format(amount.multiply(rate.get("rate").getAsBigDecimal(), CalcArithmetic.PRECISION)) + " " + quote;
                        details = List.of("Rate date " + rate.get("date").getAsString());
                    } catch (RuntimeException unavailable) { result = "Rate unavailable"; }
                }));
    }

    private static final class CurrencyClient {
        private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    }

    private void graph(GuiGraphicsExtractor g, int x, int y, int w, int bottom) {
        int h = Math.max(20, bottom - y - 30);
        graphX = x; graphY = y; graphW = w; graphH = h;
        Glass.field(g, MenuBackdrops.screenTheme(), x, y, w, h, false);
        Glass.round(g, x + 1, y + 1, w - 2, h - 2, 7, 0xee091920);
        String key = graph + "/" + viewport.centerX + "/" + viewport.centerY + "/" + viewport.units + "/" + w + "/" + h + "/" + angle + "/" + answer;
        if (!key.equals(lastGraphKey)) {
            lastGraphKey = key;
            functions = graph.split(";", CURVES.length);
            for (int i = 0; i < functions.length; i++) functions[i] = CalcGraph.expression(functions[i]);
            var sampled = new ArrayList<List<CalcGraph.Segment>>();
            graphError = "";
            for (String fn : functions) {
                try { CalcArithmetic.evaluate(fn, angle, answer, BigDecimal.ONE, 10, 0); }
                catch (IllegalArgumentException invalid) { graphError = "Check expression: " + fn; }
                catch (ArithmeticException domain) { /* Valid expression outside its domain at x = 1. */ }
                sampled.add(viewport.sample(value -> graphValue(fn, value), w, h));
            }
            curves = List.copyOf(sampled);
        }
        g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
        double step = viewport.gridStep();
        int axisX = (int)Math.round(viewport.pixelX(0, w)), axisY = (int)Math.round(viewport.pixelY(0, h));
        for (double value = Math.ceil(viewport.worldX(0, w) / step) * step; value <= viewport.worldX(w, w); value += step) {
            int px = x + (int)Math.round(viewport.pixelX(value, w));
            g.fill(px, y, px + 1, y + h, 0x284badaf);
            if (w >= 220) g.text(font, coord(value), px + 3, y + Math.clamp(axisY + 3, 3, h - 11), Glass.MUTED, false);
        }
        for (double value = Math.floor(viewport.worldY(0, h) / step) * step; value >= viewport.worldY(h, h); value -= step) {
            int py = y + (int)Math.round(viewport.pixelY(value, h));
            g.fill(x, py, x + w, py + 1, 0x284badaf);
            if (w >= 220 && Math.abs(value) > step * .01) g.text(font, coord(value), x + Math.clamp(axisX + 4, 3, w - 42), py + 2, Glass.MUTED, false);
        }
        if (axisX >= 0 && axisX < w) g.fill(x + axisX, y, x + axisX + 1, y + h, 0x998ccfce);
        if (axisY >= 0 && axisY < h) g.fill(x, y + axisY, x + w, y + axisY + 1, 0x998ccfce);
        for (int f = 0; f < curves.size(); f++) for (var line : curves.get(f))
            HudPrimitives.line(g, (float)(x + line.x1()), (float)(y + line.y1()),
                    (float)(x + line.x2()), (float)(y + line.y2()), 1.25f, CURVES[f]);
        if (graphHit(g.mouseX(), g.mouseY())) {
            int px = g.mouseX();
            g.fill(px, y, px + 1, y + h, 0x507abbbb);
            double world = viewport.worldX(px - x, w);
            String trace = "x = " + coord(world);
            double closest = Double.POSITIVE_INFINITY;
            for (int f = 0; f < functions.length; f++) {
                double value = graphValue(functions[f], world), py = y + viewport.pixelY(value, h);
                if (!Double.isFinite(py) || py < y || py > y + h) continue;
                Glass.round(g, px - 3, (int)py - 3, 6, 6, 3, CURVES[f]);
                if (Math.abs(py - g.mouseY()) < closest) {
                    closest = Math.abs(py - g.mouseY());
                    trace = "x = " + coord(world) + "   y = " + coord(value);
                }
            }
            g.text(font, trace, x + 6, y + 6, Glass.TEXT, true);
        }
        g.disableScissor();
        String hint = graphError.isEmpty() ? "Drag to pan, scroll to zoom" : graphError;
        g.text(font, font.plainSubstrByWidth(hint, w - 4), x + 2, bottom - 28,
                graphError.isEmpty() ? xp() ? XpTheme.INK : wii() ? Wii.SOFT : Glass.MUTED : xp() || wii() ? 0xffb01010 : 0xffff969f, false);
        String[] labels = {"+", "−", "Reset", angle.label, "Plot"};
        Runnable[] actions = {() -> viewport.zoom(.7, w / 2., h / 2., w, h), () -> viewport.zoom(1 / .7, w / 2., h / 2., w, h),
                viewport::reset, () -> angle = angle == CalcArithmetic.Angle.RAD ? CalcArithmetic.Angle.DEG : CalcArithmetic.Angle.RAD,
                this::evaluate};
        for (int i = 0; i < labels.length; i++) key(g, x + w * i / labels.length, bottom - 19,
                w * (i + 1) / labels.length - w * i / labels.length - 1, 17, labels[i], i == labels.length - 1, actions[i]);
    }

    private double graphValue(String function, double x) {
        return CalcGraph.value(value -> CalcArithmetic.evaluate(function, angle, answer, BigDecimal.valueOf(value), 10, 0).doubleValue(), x);
    }
    private static String coord(double value) {
        if (Math.abs(value) < 1e-12) return "0";
        var number = BigDecimal.valueOf(value).round(new java.math.MathContext(5)).stripTrailingZeros();
        return Math.abs(value) >= 1e5 || Math.abs(value) < .001 ? number.toEngineeringString() : number.toPlainString();
    }
    private boolean graphHit(double x, double y) {
        return mode == Mode.Graphing && !menu && x > graphX && x < graphX + graphW && y > graphY && y < graphY + graphH;
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!graphDragging) return false;
        viewport.pan(dx, dy);
        return true;
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        boolean was = graphDragging;
        graphDragging = false;
        return was || super.mouseReleased(event);
    }
    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (!visible || !expanded || !graphHit(x, y)) return false;
        viewport.zoom(Math.pow(.82, dy), x - graphX, y - graphY, graphW, graphH);
        return true;
    }

    private void drawField(GuiGraphicsExtractor g, EditBox box, int x, int y, int w) {
        boolean xp = xp();
        box.setTextColor(xp ? XpTheme.INK : wii() ? Wii.INK : 0xffe0e0e0);
        box.setTextShadow(!xp && !wii());
        if (xp) {
            g.fill(x, y, x + w, y + FIELD_HEIGHT, -1);
            XpTheme.bevel(g, x, y, w, FIELD_HEIGHT, true);
            if (box.isFocused()) g.outline(x, y, w, FIELD_HEIGHT, XpTheme.BLUE);
        } else if (wii()) Wii.field(g, x, y, w, FIELD_HEIGHT, box.isFocused());
        else Glass.field(g, MenuBackdrops.screenTheme(), x, y, w, FIELD_HEIGHT, box.isFocused());
        fields.add(new Field(box, x, y, w));
        int padding = 6, usable = w - padding * 2;
        String text = box.getValue().isEmpty() ? box.getMessage().getString() : box.getValue();
        int inset = Math.max(0, (usable - font.width(text) - 1) / 2);
        box.setX(x + padding + inset);
        box.setY(y + Glass.capTop(FIELD_HEIGHT));
        box.setWidth(usable - inset);
        // Expanding a graph must not keep the text scroll from the narrow calculator.
        if (font.width(box.getValue()) + 1 <= box.getWidth())
            ((dev.vibe.fabric.mixin.EditBoxAccess)(Object)box).vibe$displayStart(0);
        if (xp && box.getValue().isEmpty() && !box.isFocused())
            XpTheme.TEXT.centered(g, box.getMessage().getString(), x, y, w, FIELD_HEIGHT, 0xff7a7a72);
        else box.extractRenderState(g);
    }

    private static boolean wii() { return Wii.on(dev.vibe.fabric.VibeFabric.HUD.containers.element); }
    private static boolean xp() { return dev.vibe.fabric.VibeFabric.HUD.containers.element.xp(); }

    private void line(GuiGraphicsExtractor g, String text, int x, int centerY, int w) {
        var face = xp() ? XpTheme.TEXT : LegacyMenuFont.MENU;
        face.aligned(g, face.fit(text, w), x, centerY, xp() ? XpTheme.INK : wii() ? Wii.INK : Glass.TEXT);
    }

    private void multiline(GuiGraphicsExtractor g, int x, int y, int w, List<String> lines) {
        for (String line : lines) {
            line(g, line, x, y + 4, w);
            y += 10;
        }
    }

    private void key(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, boolean primary, Runnable press) {
        boolean hover = g.mouseX() >= x && g.mouseX() < x + w && g.mouseY() >= y && g.mouseY() < y + h;
        if (xp()) {
            XpTheme.button(g, x, y, w, h, label, hover, primary);
            keys.add(new Key(x, y, w, h, press));
            return;
        }
        if (wii()) {
            Wii.button(g, x, y, w, h, primary, hover ? 1 : 0, true);
            Wii.SMALL.centered(g, Wii.SMALL.fit(label, w - 4), x, y, w, h, Wii.INK);
            keys.add(new Key(x, y, w, h, press));
            return;
        }
        Glass.surface(g, x, y, w, h, MenuBackdrops.lavaAccent(), primary, hover ? 1 : 0);
        if (w < 40) {
            float scale = Math.min(1, (w - 2f) / Math.max(1, LegacyMenuFont.MENU.width(label)));
            g.pose().pushMatrix().translate(x + w * .5f, y + h * .5f).scale(scale);
            LegacyMenuFont.MENU.centered(g, label, -50, -50, 100, 100, Glass.TEXT);
            g.pose().popMatrix();
        } else {
            String text = font.plainSubstrByWidth(label, w - 6);
            LegacyMenuFont.MENU.centered(g, text, x, y, w, h, Glass.TEXT);
        }
        keys.add(new Key(x, y, w, h, press));
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!visible || !isMouseOver(event.x(), event.y())) return false;
        if (event.isLeftMouse() && graphHit(event.x(), event.y())) {
            select(null);
            graphDragging = true;
            return true;
        }
        if (event.isLeftMouse()) {
            for (Field field : fields) {
                if (!field.contains(event.x(), event.y())) continue;
                EditBox box = field.box();
                select(box);
                double x = Math.clamp(event.x(), box.getX(), box.getRight() - 1);
                box.mouseClicked(new MouseButtonEvent(x, box.getY() + 1, event.buttonInfo()), doubleClick);
                return true;
            }
        }
        if (event.isLeftMouse() || event.isRightMouse()) for (Key key : keys) {
            if (!key.contains(event.x(), event.y())) continue;
            try {
                pointerDirection = event.isRightMouse() ? -1 : 1;
                key.action.run();
            } catch (IllegalArgumentException | ArithmeticException bad) { result = "Invalid calculation"; }
            return true;
        }
        return true;
    }

    private void select(EditBox field) {
        if (selected != null) selected.setFocused(false);
        selected = field;
        if (field != null) field.setFocused(true);
    }

    @Override public void setFocused(boolean value) {
        super.setFocused(value);
        if (!value) select(null);
    }

    @Override public boolean charTyped(CharacterEvent event) {
        if (!visible || !isFocused() || selected == null) return false;
        if (selected == input && evaluated) {
            input.setValue("+-*/^%".contains(event.codepointAsString()) ? replacementAnswer() : "");
            evaluated = false;
        }
        return selected.charTyped(event);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (!visible || !isFocused() || !open) return false;
        if (event.key() == InputConstants.KEY_ESCAPE) {
            if (menu) menu = false;
            else setFocused(false);
            return true;
        }
        if (event.isConfirmation()) { evaluate(); return true; }
        if (event.isCopy() && selected != null && selected.getHighlighted().isEmpty() && !result.isEmpty()) {
            client.keyboardHandler.setClipboard(result);
            return true;
        }
        if (selected == null) return false;
        return selected.keyPressed(event) || selected.canConsumeInput() && !event.isCycleFocus();
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
}
