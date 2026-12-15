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

/** Lavalamp calculator hosted by the themed inventory. */
public final class CalcPanel extends AbstractWidget {
    private static final String TITLE = "Calc (Short for Calculator)";
    private static final int FIELD_HEIGHT = 16;
    private static final Glass.Theme THEME = Glass.Theme.LAVALAMP;
    private static final List<String> HISTORY = new ArrayList<>();
    private static final List<BigDecimal> MEMORY = new ArrayList<>();
    private static final int[] RADICES = {10, 16, 8, 2}, WORDS = {64, 32, 16, 8};
    private static final String[] BASES = {"DEC", "HEX", "OCT", "BIN"};
    private static final int[] CURVES = {0xff75e4c6, 0xffffb1d5, 0xffffd990, 0xff9fbeff};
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
    private double range = 10;
    private double[][] samples = {};

    public CalcPanel(Minecraft client) {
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
        box.setHint(Component.literal(hint));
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
        LegacyMenuPaint.hudGlass(g, x, y, w, h, 9, MenuBackdrops.lavaAccent(), .89f, true, 631);
        Glass.round(g, x + 1, y + 1, w - 2, h - 2, 8, 0x70101929);
        float titleScale = Math.min(1, (w - 30f) / font.width(TITLE));
        g.pose().pushMatrix().translate(x + 7, y + 10 - font.lineHeight * titleScale / 2).scale(titleScale);
        g.text(font, TITLE, 0, 0, Glass.TEXT, true);
        g.pose().popMatrix();
        key(g, x + w - 20, y + 3, 16, 14, "−", false, () -> { open = false; select(null); });
        key(g, x + 5, y + 20, w - 10, 15, mode.name() + "  ▾", menu, () -> {
            menu = !menu;
            history = memories = false;
        });
        if (menu) {
            int row = Math.min(19, (h - 42) / Mode.values().length);
            for (int i = 0; i < Mode.values().length; i++) {
                var entry = Mode.values()[i];
                key(g, x + 5, y + 39 + i * row, w - 10, row - 2, entry.name(), entry == mode, () -> mode(entry));
            }
            return;
        }
        int top = y + 38, left = x + 5;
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
        g.text(font, Glass.fit(font, result.isEmpty() ? " " : result, w - 6), x + 3, y + 1, Glass.TEXT, true);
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
                case Graphing -> { graph = input.getValue(); lastGraphKey = ""; }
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
        int h = Math.max(20, bottom - y - 27);
        Glass.field(g, THEME, x, y, w, h, false);
        String key = graph + "/" + range + "/" + w + "/" + angle;
        if (!key.equals(lastGraphKey)) {
            lastGraphKey = key;
            var functions = graph.split(";", 5);
            samples = new double[Math.min(CURVES.length, functions.length)][w + 1];
            for (int f = 0; f < samples.length; f++) for (int i = 0; i <= w; i++) {
                try {
                    samples[f][i] = CalcArithmetic.evaluate(functions[f], angle, answer,
                            BigDecimal.valueOf((i / (double)w * 2 - 1) * range), 10, 0).doubleValue();
                } catch (IllegalArgumentException | ArithmeticException bad) { samples[f][i] = Double.NaN; }
            }
        }
        g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
        for (int i = 1; i < 10; i++) {
            int color = i == 5 ? 0x997fbab9 : 0x224badaf;
            g.fill(x + i * w / 10, y, x + i * w / 10 + 1, y + h, color);
            g.fill(x, y + i * h / 10, x + w, y + i * h / 10 + 1, color);
        }
        for (int f = 0; f < samples.length; f++) for (int i = 1; i <= w; i++) {
            double a = samples[f][i - 1] / range, b = samples[f][i] / range;
            if (!Double.isFinite(a) || !Double.isFinite(b) || Math.abs(a - b) > 2 || (Math.abs(a) > 2 && Math.abs(b) > 2)) continue;
            int first = Math.clamp(y + (int)Math.round(h * (.5 - .5 * a)), y, y + h);
            int end = Math.clamp(y + (int)Math.round(h * (.5 - .5 * b)), y, y + h);
            g.fill(x + i - 1, Math.min(first, end), x + i, Math.max(first, end) + 1, CURVES[f]);
        }
        g.disableScissor();
        key(g, x, bottom - 19, w / 4, 17, "+", false, () -> range = Math.max(.001, range / 2));
        key(g, x + w / 4, bottom - 19, w / 4, 17, "−", false, () -> range = Math.min(1e6, range * 2));
        key(g, x + w / 2, bottom - 19, w - w / 2, 17, "Plot", true, this::evaluate);
    }

    private void drawField(GuiGraphicsExtractor g, EditBox box, int x, int y, int w) {
        Glass.field(g, THEME, x, y, w, FIELD_HEIGHT, box.isFocused());
        fields.add(new Field(box, x, y, w));
        int padding = 6, usable = w - padding * 2;
        String text = box.getValue().isEmpty() ? box.getMessage().getString() : box.getValue();
        int inset = Math.max(0, (usable - font.width(text) - 1) / 2);
        box.setX(x + padding + inset);
        box.setY(y + (FIELD_HEIGHT - font.lineHeight) / 2);
        box.setWidth(usable - inset);
        box.extractRenderState(g);
    }

    private void multiline(GuiGraphicsExtractor g, int x, int y, int w, List<String> lines) {
        for (String line : lines) {
            g.text(font, Glass.fit(font, line, w), x, y, Glass.TEXT, true);
            y += 10;
        }
    }

    private void key(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, boolean primary, Runnable press) {
        boolean hover = g.mouseX() >= x && g.mouseX() < x + w && g.mouseY() >= y && g.mouseY() < y + h;
        LegacyMenuPaint.glass(g, x, y, w, h, MenuBackdrops.lavaAccent(), primary, hover ? 1 : 0);
        if (w < 40) {
            float scale = Math.min(1, (w - 2f) / Math.max(1, font.width(label)));
            g.pose().pushMatrix().translate(x + w * .5f, y + h * .5f).scale(scale);
            g.text(font, label, -font.width(label) / 2, -4, Glass.TEXT, true);
            g.pose().popMatrix();
        } else {
            String text = font.plainSubstrByWidth(label, w - 6);
            g.text(font, text, x + (w - font.width(text)) / 2, y + (h - 8) / 2, Glass.TEXT, true);
        }
        keys.add(new Key(x, y, w, h, press));
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!visible || !isMouseOver(event.x(), event.y())) return false;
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
