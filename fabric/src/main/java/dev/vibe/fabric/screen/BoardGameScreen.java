package dev.vibe.fabric.screen;

import dev.vibe.game.meme.BoardGameMatch;
import dev.vibe.game.meme.ChessGameState;
import dev.vibe.game.meme.ConnectFourState;
import dev.vibe.game.meme.GameType;
import dev.vibe.game.meme.MemeGamePreferences;
import dev.vibe.game.meme.TicTacToeState;
import dev.vibe.language.LanguageManager;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;

/** Legacy board-game lobby and boards rendered with the Fabric GUI extractor. */
public final class BoardGameScreen extends Screen {
    private static final int CHESS_LIGHT = 0xFFF0D9B5;
    private static final int CHESS_DARK = 0xFF789656;

    private final Screen parent;
    private List<Participant> lobbyPlayers = List.of();
    private final BoardGameMatch module;
    private int left, top, panelWidth, panelHeight;
    private int listLeft, listRight, listTop, listBottom, sideLeft, contentRight;
    private String selectedPlayer;
    private boolean robotStarts = true;
    private int selectedRow = -1, selectedColumn = -1;
    private int playerScroll;
    private int matchScroll;
    private float uiScale = 1;
    private boolean draggingPlayers, draggingMatch;
    private char promotion = 'Q';

    public BoardGameScreen(Screen parent, BoardGameMatch match) {
        super(Component.literal(match.getType().getDisplayName()));
        this.parent = parent;
        this.module = match;
    }

    @Override protected void init() {
        layout();
        if (module.getPendingOpponent() != null) selectedPlayer = module.getPendingOpponent();
    }

    private void layout() {
        uiScale = Math.max(.1F, Math.min(1, Math.min((width - 16) / 680.0F, (height - 16) / 430.0F)));
        int logicalWidth = Math.round(width / uiScale), logicalHeight = Math.round(height / uiScale);
        panelWidth = Math.min(Math.max(680, logicalWidth - 28), 1050);
        panelHeight = Math.min(Math.max(430, logicalHeight - 34), 650);
        left = (logicalWidth - panelWidth) / 2;
        top = (logicalHeight - panelHeight) / 2;
        listLeft = left + 16;
        listRight = left + Math.max(406, panelWidth * 58 / 100);
        sideLeft = listRight + 14;
        contentRight = left + panelWidth - 16;
        listTop = top + 64;
        listBottom = top + panelHeight - 18;
        matchScroll = Math.max(0, Math.min(matchMaximumScroll(), matchScroll));
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        graphics.fill(0, 0, width, height, 0xc409090b);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        layout();
        int mouseX = (int)(graphics.mouseX() / uiScale), mouseY = (int)(graphics.mouseY() / uiScale);
        var pose = graphics.pose();
        pose.pushMatrix().scale(uiScale);
        try {
            String detail = module.hasActiveGame() ? opponentDetail() : "Chat invitations • local robot • saved match";
            SkeetToolPaint.window(graphics, font, left, top, panelWidth, panelHeight, module.getType().getDisplayName(), detail);
            if (module.hasActiveGame()) drawGame(graphics, mouseX, mouseY);
            else {
                lobbyPlayers = participants();
                drawLobby(graphics, mouseX, mouseY);
            }
        } finally { pose.popMatrix(); }
    }

    private void drawLobby(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        panel(graphics, listLeft, top + 38, listRight, listBottom, "Players in your game");
        List<Participant> players = lobbyPlayers;
        int columns = playerColumns(), cardWidth = playerCardWidth();
        int rowHeight = 40;
        int rows = (players.size() + columns - 1) / columns;
        int contentHeight = rows * rowHeight;
        int viewportHeight = Math.max(1, listBottom - listTop - 4);
        int maxScroll = Math.max(0, contentHeight - viewportHeight);
        playerScroll = Math.max(0, Math.min(maxScroll, playerScroll));

        if (players.isEmpty()) {
            drawText(graphics, LanguageManager.translate("No other players are visible in this game."), listLeft + 11, listTop + 7, SkeetToolPaint.MUTED);
            drawText(graphics, LanguageManager.translate("A local robot match is always available."), listLeft + 11, listTop + 21, SkeetToolPaint.MUTED);
        } else {
            graphics.enableScissor(listLeft + 2, listTop, listRight - 8, listBottom - 4);
            try {
                for (int index = 0; index < players.size(); index++) {
                    int column = index % columns, row = index / columns;
                    int x = listLeft + 10 + column * (cardWidth + 6);
                    int y = listTop + row * rowHeight - playerScroll;
                    if (y + 34 < listTop || y > listBottom) continue;
                    Participant info = players.get(index);
                    String name = info.name();
                    boolean selected = name.equalsIgnoreCase(selectedPlayer);
                    row(graphics, x, y, x + cardWidth, y + 34, selected, hit(x, y, x + cardWidth, y + 34, mouseX, mouseY));
                    PlayerFaceExtractor.extractRenderState(graphics, info.skin(), x + 6, y + 6, 22);
                    drawText(graphics, trim(name, cardWidth - 41), x + 35, y + 8, selected ? SkeetToolPaint.accent(.15F) : SkeetToolPaint.TEXT);
                    drawText(graphics, LanguageManager.translate(isSelf(name) ? "You" : selected ? "Selected" : "Click to select"), x + 35, y + 21, SkeetToolPaint.MUTED);
                }
            } finally { graphics.disableScissor(); }
            if (maxScroll > 0) drawScrollBar(graphics, listRight - 6, listTop, listBottom - 4, playerScroll, maxScroll, viewportHeight);
        }

        int matchBottom = matchBottom();
        panel(graphics, sideLeft, top + 38, contentRight, matchBottom, "Start a match");
        int x = sideLeft + 12, right = contentRight - 12;
        graphics.enableScissor(sideLeft + 2, top + 60, contentRight - 8, listBottom - 36);
        try {
            int multiplayerTop = multiplayerTop(), multiplayerBottom = multiplayerBottom();
            panel(graphics, x, multiplayerTop, right, multiplayerBottom, "Multiplayer");
            drawSharedChatControls(graphics, x + 9, multiplayerTop + 23, right - 9, mouseX, mouseY);
            int playerTop = multiplayerTop + 104;
            drawText(graphics, LanguageManager.translate("Player match"), x + 9, playerTop, SkeetToolPaint.MUTED);
            drawPlayerPreview(graphics, x + 9, playerTop + 11, right - 9);
            button(graphics, x + 9, playerTop + 55, right - 9, "Request player", selectedPlayer != null);
            if (module.getPendingOpponent() != null) {
                drawText(graphics, trim(module.getPendingOpponent() + " invited you", right - x - 18), x + 9, playerTop + 82, SkeetToolPaint.accent(.35F));
                button(graphics, x + 9, playerTop + 96, right - 9, "Accept and play second", true);
            }

            int singleTop = singleplayerTop(), singleBottom = singleTop + 105;
            panel(graphics, x, singleTop, right, singleBottom, "Singleplayer");
            drawRobotControls(graphics, x + 9, singleTop + 23, right - 9, mouseX, mouseY);
            int noticeY = singleBottom + 8;
            drawText(graphics, trim(module.getNotice(), right - x), x, noticeY, SkeetToolPaint.accent(.08F));
        } finally { graphics.disableScissor(); }
        if (matchMaximumScroll() > 0) drawScrollBar(graphics, contentRight - 6, top + 60, listBottom - 36, matchScroll, matchMaximumScroll(), listBottom - 36 - (top + 60));
        button(graphics, right - 84, matchBottom - 24, right, "Close", false);
    }

    private void drawPlayerPreview(GuiGraphicsExtractor graphics, int x, int y, int right) {
        String name = selectedPlayer == null ? "Select a player from the list" : selectedPlayer;
        row(graphics, x, y, right, y + 36, selectedPlayer != null, false);
        Participant found = findPlayer(selectedPlayer);
        if (found != null) PlayerFaceExtractor.extractRenderState(graphics, found.skin(), x + 7, y + 7, 22);
        else {
            graphics.fill(x + 8, y + 8, x + 29, y + 29, 0xFF32333A);
            drawText(graphics, LanguageManager.translate("?"), x + 15, y + 14, SkeetToolPaint.MUTED);
        }
        drawText(graphics, trim(name, right - x - 45), x + 38, y + 10, selectedPlayer == null ? SkeetToolPaint.MUTED : SkeetToolPaint.TEXT);
        if (selectedPlayer != null) drawText(graphics, LanguageManager.translate("You start as first player"), x + 38, y + 21, SkeetToolPaint.MUTED);
    }

    private int playerColumns() { return listRight - listLeft >= 334 ? 2 : 1; }
    private int playerCardWidth() { return (listRight - listLeft - 28 - (playerColumns() - 1) * 6) / playerColumns(); }
    private boolean isSelf(String name) { return minecraft.player != null && minecraft.player.getGameProfile().name().equalsIgnoreCase(name); }
    private int multiplayerTop() { return top + 60 - matchScroll; }
    private int multiplayerBottom() { return multiplayerTop() + (module.getPendingOpponent() == null ? 187 : 228); }
    private int singleplayerTop() { return multiplayerBottom() + 9; }
    /** The fixed footer stays accessible while the controls scroll within the card. */
    private int matchBottom() { return listBottom; }
    private int matchMaximumScroll() {
        int content = (module.getPendingOpponent() == null ? 187 : 228) + 9 + 105 + 24;
        return Math.max(0, content - (listBottom - 36 - (top + 60)));
    }

    private void drawRobotControls(GuiGraphicsExtractor graphics, int x, int y, int right, int mouseX, int mouseY) {
        MemeGamePreferences preferences = module.getPreferences();
        row(graphics, x, y, right, y + 24, false, false);
        drawText(graphics, LanguageManager.translate("Strength"), x + 8, y + 7, SkeetToolPaint.TEXT);
        drawSlider(graphics, x + 70, y + 5, right - 8, preferences.getRobotStrength(), 1, 10, preferences.getRobotStrength() + "/10");
        drawCheckbox(graphics, x, y + 29, "You start", robotStarts, hit(x, y + 25, right, y + 48, mouseX, mouseY));
        button(graphics, x, y + 53, right, "Play robot", true);
    }

    private void drawSharedChatControls(GuiGraphicsExtractor graphics, int x, int y, int right, int mouseX, int mouseY) {
        MemeGamePreferences preferences = module.getPreferences();
        drawCheckbox(graphics, x, y, "Check sent message", preferences.isCheckMessage(), hit(x, y - 4, right, y + 18, mouseX, mouseY));
        drawCheckbox(graphics, x, y + 21, "Add garbage", preferences.isAddGarbage(), hit(x, y + 17, right, y + 39, mouseX, mouseY));
        row(graphics, x, y + 45, right, y + 75, false, false);
        drawText(graphics, LanguageManager.translate("Chat delay"), x + 8, y + 55, SkeetToolPaint.TEXT);
        drawSlider(graphics, x + 67, y + 52, right - 8, preferences.getChatDelay(), 0, 5000, preferences.getChatDelay() + " ms");
    }

    private void drawGame(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int boardSize = boardSize();
        int boardLeft = left + 20, boardTop = top + 45;
        if (module.getType() == GameType.CHESS) drawChess(graphics, boardLeft, boardTop, boardSize);
        else if (module.getType() == GameType.TIC_TAC_TOE) drawTicTacToe(graphics, boardLeft, boardTop, boardSize, mouseX, mouseY);
        else drawConnectFour(graphics, boardLeft, boardTop, boardSize, mouseX, mouseY);

        int side = boardLeft + boardSize + 20, right = contentRight;
        panel(graphics, side, top + 43, right, top + panelHeight - 18, "Match");
        int x = side + 12, y = top + 65;
        drawText(graphics, module.isRobotGame() ? "Local robot" : "Chat match", x, y, SkeetToolPaint.MUTED);
        drawText(graphics, trim(module.getOpponent(), right - x - 12), x, y + 18, SkeetToolPaint.TEXT);
        drawText(graphics, trim(module.getGame().getStatus(), right - x - 12), x, y + 38,
                module.isMyTurn() ? SkeetToolPaint.accent(.25F) : SkeetToolPaint.MUTED);
        drawText(graphics, trim(module.getNotice(), right - x - 12), x, y + 55, SkeetToolPaint.MUTED);
        panel(graphics, x - 3, y + 80, right - 10, y + 132, "Chat moves");
        drawText(graphics, module.getType().getWireName() + ": " + exampleMove(), x + 5, y + 101, SkeetToolPaint.accent(.1F));
        drawText(graphics, trim(module.isRobotGame() ? "No chat is used against Robot." : "Each legal move is sent to your opponent.", right - x - 22), x + 5, y + 117, SkeetToolPaint.MUTED);
        if (module.getType() == GameType.CHESS && hasPromotionSelection()) drawPromotionPicker(graphics, x, y + 151);
        button(graphics, x, top + panelHeight - 76, right - 12, "Request Move", module.canRequestMove());
        button(graphics, x, top + panelHeight - 47, right - 12, module.getGame().isFinished() ? "Back to lobby" : "Cancel match", false);
    }

    private int boardSize() {
        int cap = module.getType() == GameType.CHESS ? 470 : 360;
        return Math.max(module.getType() == GameType.CHESS ? 192 : 168,
                Math.min(cap, Math.min(panelHeight - 82, panelWidth - 330)));
    }

    /** Chess.com-inspired timber board, rotated whenever the local player is Black. */
    private void drawChess(GuiGraphicsExtractor graphics, int x, int y, int size) {
        ChessGameState chess = (ChessGameState) module.getGame();
        int square = Math.max(24, size / 8), actual = square * 8;
        panel(graphics, x - 5, y - 5, x + actual + 5, y + actual + 5, null);
        ChessGameState.Move last = chess.getLastMove();
        boolean flipped = module.getLocalSide() == 1;
        for (int visualRow = 0; visualRow < 8; visualRow++) for (int visualColumn = 0; visualColumn < 8; visualColumn++) {
            int row = flipped ? 7 - visualRow : visualRow;
            int column = flipped ? 7 - visualColumn : visualColumn;
            int sx = x + visualColumn * square, sy = y + visualRow * square;
            boolean light = (row + column) % 2 == 0;
            int color = light ? CHESS_LIGHT : CHESS_DARK;
            if (last != null && ((last.fromRow == row && last.fromColumn == column) || (last.toRow == row && last.toColumn == column))) color = light ? 0xFFF6EE86 : 0xFFB9CA43;
            if (selectedRow == row && selectedColumn == column) color = light ? 0xFFF7C976 : 0xFFD9963B;
            graphics.fill(sx, sy, sx + square, sy + square, color);
            if (selectedRow >= 0 && module.isMyTurn() && isChessDestination(chess, row, column)) {
                int dot = Math.max(4, square / 7);
                graphics.fill(sx + square / 2 - dot, sy + square / 2 - dot, sx + square / 2 + dot, sy + square / 2 + dot, 0x885E6A4C);
            }
            char piece = chess.get(row, column);
            if (piece != ' ') drawChessPiece(graphics, piece, sx, sy, square);
            if (visualColumn == 0) drawText(graphics, String.valueOf(8 - row), sx + 3, sy + 3, light ? CHESS_DARK : CHESS_LIGHT);
            if (visualRow == 7) drawText(graphics, String.valueOf((char) ('a' + column)), sx + square - 7, sy + square - 10, light ? CHESS_DARK : CHESS_LIGHT);
        }
    }

    /** The same bundled cburnett piece artwork used by Legacy. */
    private void drawChessPiece(GuiGraphicsExtractor graphics, char piece, int x, int y, int square) {
        String key = (Character.isUpperCase(piece) ? "w" : "b") + Character.toLowerCase(piece);
        var icon = Identifier.fromNamespaceAndPath("vibe", "chess/" + key + ".png");
        graphics.blit(GuiPipeline.TEXTURED, icon, x + 2, y + 2, 0, 0, square - 4, square - 4, 128, 128, 128, 128);
    }

    private void drawTicTacToe(GuiGraphicsExtractor graphics, int x, int y, int size, int mouseX, int mouseY) {
        TicTacToeState game = (TicTacToeState) module.getGame(); int cell = Math.max(56, size / 3), actual = cell * 3;
        panel(graphics, x - 5, y - 5, x + actual + 5, y + actual + 5, null);
        for (int row = 0; row < 3; row++) for (int col = 0; col < 3; col++) {
            int sx = x + col * cell, sy = y + row * cell;
            row(graphics, sx, sy, sx + cell, sy + cell, false, hit(sx, sy, sx + cell, sy + cell, mouseX, mouseY) && module.isMyTurn());
            char mark = game.get(row, col);
            if (mark != ' ') drawTicMark(graphics, sx, sy, cell, mark, hit(sx, sy, sx + cell, sy + cell, mouseX, mouseY) && module.isMyTurn());
        }
    }

    private void drawTicMark(GuiGraphicsExtractor graphics, int x, int y, int cell, char mark, boolean hover) {
        int radius = Math.round(cell * .26F), stroke = Math.max(5, Math.round(cell * .12F));
        int cx = x + cell / 2, cy = y + cell / 2;
        if (mark == 'X') {
            int square = Math.round(radius * 1.414F), color = SkeetToolPaint.accent(.2F);
            var pose = graphics.pose();
            pose.pushMatrix().translate(cx, cy).rotate((float)Math.PI / 4);
            graphics.fill(-square + 2, -stroke / 2 + 2, square + 2, stroke / 2 + 2, 0x66000000);
            graphics.fill(-stroke / 2 + 2, -square + 2, stroke / 2 + 2, square + 2, 0x66000000);
            graphics.fill(-square, -stroke / 2, square, stroke / 2, color);
            graphics.fill(-stroke / 2, -square, stroke / 2, square, color);
            pose.popMatrix();
        } else {
            Glass.round(graphics, cx - radius + 2, cy - radius + 2, radius * 2, radius * 2, radius, 0x66000000);
            Glass.round(graphics, cx - radius, cy - radius, radius * 2, radius * 2, radius, 0xffffb86c);
            int inner = radius - stroke;
            Glass.round(graphics, cx - inner, cy - inner, inner * 2, inner * 2, inner, hover ? 0xff1a1a1d : 0xff0c0c0d);
        }
    }

    private void drawConnectFour(GuiGraphicsExtractor graphics, int x, int y, int size, int mouseX, int mouseY) {
        ConnectFourState game = (ConnectFourState) module.getGame();
        int cell = Math.max(28, Math.min(size / 7, (panelHeight - 100) / 6)), actualWidth = cell * 7, actualHeight = cell * 6;
        panel(graphics, x - 5, y - 25, x + actualWidth + 5, y + actualHeight + 5, null);
        for (int col = 0; col < 7; col++) {
            boolean hover = hit(x + col * cell, y - 21, x + (col + 1) * cell, y + actualHeight, mouseX, mouseY);
            graphics.fill(x + col * cell, y - 21, x + (col + 1) * cell, y, hover && module.isMyTurn() ? SkeetToolPaint.accent(.3F) : 0xFF1D2446);
            drawText(graphics, String.valueOf(col + 1), x + col * cell + cell / 2 - 3, y - 15, SkeetToolPaint.TEXT);
        }
        for (int row = 0; row < 6; row++) for (int col = 0; col < 7; col++) {
            int sx = x + col * cell, sy = y + row * cell;
            graphics.fill(sx, sy, sx + cell, sy + cell, 0xFF263A92);
            char disc = game.get(row, col); int color = disc == 'R' ? 0xFFE94B4B : disc == 'Y' ? 0xFFFFD34E : 0xFF11162E;
            int pad = Math.max(3, cell / 7);
            int diameter = cell - pad * 2;
            if (game.getLastColumn() == col && game.getLastRow() == row)
                Glass.round(graphics, sx + pad - 1, sy + pad - 1, diameter + 2, diameter + 2, diameter / 2 + 1, 0xffffffff);
            Glass.round(graphics, sx + pad, sy + pad, diameter, diameter, diameter / 2, color);
        }
    }

    private void drawPromotionPicker(GuiGraphicsExtractor graphics, int x, int y) {
        drawText(graphics, LanguageManager.translate("Promotion"), x, y, SkeetToolPaint.MUTED);
        int itemX = x;
        for (char item : new char[] {'Q', 'R', 'B', 'N'}) {
            row(graphics, itemX, y + 12, itemX + 28, y + 37, promotion == item, false);
            drawText(graphics, String.valueOf(item), itemX + 10, y + 20, SkeetToolPaint.TEXT);
            itemX += 32;
        }
    }

    private void drawSlider(GuiGraphicsExtractor graphics, int x, int y, int right, int value, int min, int max, String label) {
        int trackRight = sliderTrackRight(x, right, label);
        graphics.fill(x, y + 5, trackRight, y + 7, 0xFF383A43);
        int knob = x + Math.round((trackRight - x) * (value - min) / (float) (max - min));
        graphics.fill(x, y + 5, knob, y + 7, SkeetToolPaint.accent(.2F));
        Glass.round(graphics, knob - 3, y + 2, 6, 8, 3, SkeetToolPaint.accent(.4F));
        drawText(graphics, label, trackRight + 6, y + 2, SkeetToolPaint.TEXT);
    }

    private int sliderTrackRight(int x, int right, String label) { return Math.max(x + 20, right - font.width(label) - 8); }

    private void drawCheckbox(GuiGraphicsExtractor graphics, int x, int y, String label, boolean checked, boolean hovered) {
        row(graphics, x, y, x + 13, y + 13, checked, hovered);
        if (checked) drawText(graphics, LanguageManager.translate("✓"), x + 3, y + 3, 0xFF151518);
        drawText(graphics, label, x + 19, y + 3, SkeetToolPaint.TEXT);
    }

    private void drawScrollBar(GuiGraphicsExtractor graphics, int x, int y, int bottom, int offset, int maximum, int viewport) {
        graphics.fill(x, y, x + 2, bottom, 0xFF282A31);
        int track = bottom - y, thumb = Math.max(14, viewport * viewport / (viewport + maximum));
        int thumbY = y + Math.round((track - thumb) * offset / (float) maximum);
        graphics.fill(x, thumbY, x + 2, thumbY + thumb, SkeetToolPaint.accent(.3F));
    }

    private void button(GuiGraphicsExtractor graphics, int x, int y, int right, String text, boolean active) { buttonShape(graphics, x, y, right, y + 22, text, active); }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!event.buttonInfo().isLeftMouse()) return super.mouseClicked(event, doubleClick);
        layout();
        int mouseX = (int)(event.x() / uiScale), mouseY = (int)(event.y() / uiScale);
        if (module.hasActiveGame()) clickGame(mouseX, mouseY); else clickLobby(mouseX, mouseY);
        return true;
    }

    private void clickLobby(int mouseX, int mouseY) {
        List<Participant> players = lobbyPlayers;
        int columns = playerColumns(), cardWidth = playerCardWidth();
        if (hit(listRight - 9, listTop, listRight, listBottom - 4, mouseX, mouseY)) { draggingPlayers = true; dragScroll(mouseY); return; }
        if (hit(contentRight - 9, top + 60, contentRight, listBottom - 36, mouseX, mouseY)) { draggingMatch = true; dragScroll(mouseY); return; }
        for (int index = 0; index < players.size(); index++) {
            int x = listLeft + 10 + (index % columns) * (cardWidth + 6), y = listTop + (index / columns) * 40 - playerScroll;
            if (!isSelf(players.get(index).name()) && hit(x, y, x + cardWidth, y + 34, mouseX, mouseY) && hit(listLeft, listTop, listRight - 8, listBottom - 4, mouseX, mouseY)) {
                selectedPlayer = players.get(index).name(); return;
            }
        }
        int x = sideLeft + 12, right = contentRight - 12;
        if (hit(right - 84, matchBottom() - 24, right, matchBottom() - 2, mouseX, mouseY)) { onClose(); return; }
        if (!hit(sideLeft + 2, top + 60, contentRight - 8, listBottom - 36, mouseX, mouseY)) return;
        int multiplayerTop = multiplayerTop();
        int controlsX = x + 9, controlsRight = right - 9, controlsY = multiplayerTop + 23;
        MemeGamePreferences preferences = module.getPreferences();
        if (hit(controlsX, controlsY - 4, controlsRight, controlsY + 18, mouseX, mouseY)) { preferences.setCheckMessage(!preferences.isCheckMessage()); return; }
        if (hit(controlsX, controlsY + 17, controlsRight, controlsY + 39, mouseX, mouseY)) { preferences.setAddGarbage(!preferences.isAddGarbage()); return; }
        if (hit(controlsX + 67, controlsY + 45, controlsRight, controlsY + 75, mouseX, mouseY)) {
            String label = preferences.getChatDelay() + " ms";
            preferences.setChatDelay(Math.round(sliderValue(controlsX + 67, sliderTrackRight(controlsX + 67, controlsRight, label), mouseX, 0, 5000))); return;
        }
        int playerTop = multiplayerTop + 104;
        if (selectedPlayer != null && hit(controlsX, playerTop + 55, controlsRight, playerTop + 77, mouseX, mouseY)) { module.request(selectedPlayer); return; }
        if (module.getPendingOpponent() != null) {
            if (hit(controlsX, playerTop + 96, controlsRight, playerTop + 118, mouseX, mouseY)) { module.accept(); return; }
        }
        int robotTop = singleplayerTop() + 23;
        String strength = preferences.getRobotStrength() + "/10";
        if (hit(controlsX + 70, robotTop, controlsRight, robotTop + 24, mouseX, mouseY)) {
            preferences.setRobotStrength(Math.round(sliderValue(controlsX + 70, sliderTrackRight(controlsX + 70, controlsRight, strength), mouseX, 1, 10))); return;
        }
        if (hit(controlsX, robotTop + 25, controlsRight, robotTop + 48, mouseX, mouseY)) { robotStarts = !robotStarts; return; }
        if (hit(controlsX, robotTop + 53, controlsRight, robotTop + 75, mouseX, mouseY)) { module.startRobot(robotStarts); return; }
    }

    private void clickGame(int mouseX, int mouseY) {
        int boardSize = boardSize(), x = left + 20, y = top + 45, side = x + boardSize + 20;
        if (hit(side + 12, top + panelHeight - 76, contentRight - 12, top + panelHeight - 54, mouseX, mouseY)) { module.requestMove(); return; }
        if (hit(side + 12, top + panelHeight - 47, contentRight - 12, top + panelHeight - 25, mouseX, mouseY)) { module.cancel(); return; }
        if (module.getType() == GameType.CHESS) {
            int square = Math.max(24, boardSize / 8), visualColumn = (mouseX - x) / square, visualRow = (mouseY - y) / square;
            if (mouseX >= x && mouseY >= y && visualRow >= 0 && visualRow < 8 && visualColumn >= 0 && visualColumn < 8) {
                boolean flipped = module.getLocalSide() == 1;
                clickChess(flipped ? 7 - visualRow : visualRow, flipped ? 7 - visualColumn : visualColumn);
            }
            if (hasPromotionSelection()) {
                int itemX = side + 12, py = top + 65 + 151 + 12;
                for (char item : new char[] {'Q', 'R', 'B', 'N'}) { if (hit(itemX, py, itemX + 28, py + 25, mouseX, mouseY)) { promotion = item; return; } itemX += 32; }
            }
        } else if (module.getType() == GameType.TIC_TAC_TOE) {
            int cell = Math.max(56, boardSize / 3), col = (mouseX - x) / cell, row = (mouseY - y) / cell;
            if (mouseX >= x && mouseY >= y && row >= 0 && row < 3 && col >= 0 && col < 3) module.play("" + (char) ('a' + col) + (char) ('1' + (2 - row)));
        } else {
            int cell = Math.max(28, Math.min(boardSize / 7, (panelHeight - 100) / 6)), col = (mouseX - x) / cell;
            if (mouseX >= x && mouseY >= y - 21 && mouseY < y + cell * 6 && col >= 0 && col < 7) module.play(String.valueOf(col + 1));
        }
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (module.hasActiveGame() || vertical == 0) return false;
        layout();
        int mouseX = (int)(x / uiScale), mouseY = (int)(y / uiScale), delta = (int)Math.signum(vertical) * 28;
        if (hit(sideLeft, top + 60, contentRight, listBottom - 36, mouseX, mouseY)) {
            matchScroll = Math.clamp(matchScroll - delta, 0, matchMaximumScroll());
            return true;
        }
        if (!hit(listLeft, listTop, listRight, listBottom, mouseX, mouseY)) return false;
        int rows = (lobbyPlayers.size() + playerColumns() - 1) / playerColumns();
        playerScroll = Math.clamp(playerScroll - delta, 0, Math.max(0, rows * 40 - (listBottom - listTop - 4)));
        return true;
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (!event.buttonInfo().isLeftMouse() || !(draggingPlayers || draggingMatch)) return false;
        dragScroll((int)(event.y() / uiScale));
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        boolean dragged = draggingPlayers || draggingMatch;
        draggingPlayers = draggingMatch = false;
        return dragged;
    }

    private void dragScroll(int y) {
        int start = draggingPlayers ? listTop : top + 60, end = draggingPlayers ? listBottom - 4 : listBottom - 36;
        int viewport = end - start;
        int maximum = draggingPlayers ? Math.max(0, ((lobbyPlayers.size() + playerColumns() - 1) / playerColumns()) * 40 - viewport) : matchMaximumScroll();
        int thumb = Math.max(14, viewport * viewport / (viewport + maximum));
        int offset = Math.round(maximum * Math.max(0, Math.min(1, (y - start - thumb / 2F) / Math.max(1, viewport - thumb))));
        if (draggingPlayers) playerScroll = offset; else matchScroll = offset;
    }

    private void clickChess(int row, int col) {
        ChessGameState chess = (ChessGameState) module.getGame();
        if (!module.isMyTurn()) { selectedRow = selectedColumn = -1; return; }
        char piece = chess.get(row, col);
        if (selectedRow < 0) {
            if (piece != ' ' && Character.isUpperCase(piece) == (module.getLocalSide() == 0)) { selectedRow = row; selectedColumn = col; }
            return;
        }
        String notation = chess.notationFor(selectedRow, selectedColumn, row, col, promotion);
        if (notation != null) { module.play(notation); selectedRow = selectedColumn = -1; }
        else if (piece != ' ' && Character.isUpperCase(piece) == (module.getLocalSide() == 0)) { selectedRow = row; selectedColumn = col; }
        else selectedRow = selectedColumn = -1;
    }

    private boolean isChessDestination(ChessGameState chess, int row, int col) { return chess.notationFor(selectedRow, selectedColumn, row, col, promotion) != null; }
    private boolean hasPromotionSelection() { return module.getType() == GameType.CHESS && selectedRow >= 0; }
    private String exampleMove() { return module.getType() == GameType.CHESS ? "e4" : module.getType() == GameType.TIC_TAC_TOE ? "b2" : "4"; }
    private String opponentDetail() { return (module.isRobotGame() ? "Robot • strength " + module.getPreferences().getRobotStrength() : "vs " + module.getOpponent()) + " • " + (module.isMyTurn() ? "your move" : "their move"); }

    private void drawText(GuiGraphicsExtractor graphics, String text, int x, int y, int color) {
        graphics.text(font, text, x, y, color, true);
    }

    private void panel(GuiGraphicsExtractor graphics, int x, int y, int right, int bottom, String caption) {
        SkeetToolPaint.panel(graphics, font, x, y, right - x, bottom - y, caption);
    }

    private void row(GuiGraphicsExtractor graphics, int x, int y, int right, int bottom, boolean selected, boolean hover) {
        SkeetToolPaint.row(graphics, x, y, right - x, bottom - y, selected, hover);
    }

    private void buttonShape(GuiGraphicsExtractor graphics, int x, int y, int right, int bottom, String label, boolean active) {
        graphics.fill(x, y, right, bottom, active ? 0xff253330 : 0xff202025);
        SkeetToolPaint.border(graphics, x, y, right - x, bottom - y, active ? 0xff4f7067 : 0xff35363c);
        if (active && right - x >= 18 && bottom - y >= 10)
            graphics.fill(x + 3, y + 4, x + 5, bottom - 4, 0xff83cbb4);
        graphics.centeredText(font, LanguageManager.translate(label), (x + right) / 2,
                y + Math.max(2, (bottom - y - font.lineHeight) / 2), active ? 0xfff2f7f5 : SkeetToolPaint.TEXT);
    }

    private record Participant(String name, PlayerSkin skin) { }

    private List<Participant> participants() {
        var connection = minecraft.getConnection();
        if (connection == null || minecraft.player == null) return List.of();
        Map<UUID, Participant> unique = new LinkedHashMap<>();
        for (var info : connection.getOnlinePlayers()) {
            var profile = info.getProfile();
            unique.put(profile.id(), new Participant(profile.name(), info.getSkin()));
        }
        if (minecraft.level != null) for (var player : minecraft.level.players()) {
            var profile = player.getGameProfile();
            if (!unique.containsKey(profile.id())) unique.put(profile.id(), new Participant(profile.name(), player.getSkin()));
        }
        List<Participant> players = new ArrayList<>(unique.values());
        players.sort(Comparator.comparing(Participant::name, String.CASE_INSENSITIVE_ORDER));
        return players;
    }

    private Participant findPlayer(String name) {
        if (name != null) for (Participant info : lobbyPlayers) if (name.equalsIgnoreCase(info.name())) return info;
        return null;
    }

    private float sliderValue(int x, int right, int mouse, int min, int max) { return min + (max - min) * Math.max(0, Math.min(1, (mouse - x) / (float) (right - x))); }
    private boolean hit(int x, int y, int right, int bottom, int mouseX, int mouseY) { return mouseX >= x && mouseX < right && mouseY >= y && mouseY < bottom; }
    private String trim(String text, int available) { return font.plainSubstrByWidth(text == null ? "" : text, Math.max(0, available)); }
    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
