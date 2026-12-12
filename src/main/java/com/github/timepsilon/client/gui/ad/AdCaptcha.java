package com.github.timepsilon.client.gui.ad;

import dev.ithundxr.createnumismatics.content.backend.Coin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The silly captcha standing between a bankrupt player and the close button of an ad.
 * Drawn over the ad card, which spans x, y, w, h.
 */
abstract class AdCaptcha {

    protected static final String KEY = "ad.stonkstimecore.captcha.";
    protected final RandomSource random = RandomSource.create();
    protected Component feedback = null;
    protected int feedbackColor = BAD;

    // Dark theme, like the ads
    protected static final int TEXT = 0xFFE8EAF6;
    protected static final int MUTED = 0xFF9FA8DA;
    protected static final int SURFACE = 0xFF262B45;
    protected static final int SURFACE_HI = 0xFF343A66;
    protected static final int BORDER = 0xFF4A5291;
    protected static final int ACCENT = 0xFF7C4DFF;
    protected static final int GOOD = 0xFF00E676;
    protected static final int BAD = 0xFFFF5370;
    protected static final int FIELD = 0xFF14172A;
    protected int age = 0;
    private boolean solved = false;

    static AdCaptcha random() {
        return switch (RandomSource.create().nextInt(7)) {
            case 0 -> new Grid();
            case 1 -> new Checkbox();
            case 2 -> new Maths();
            case 3 -> new Typing();
            case 4 -> new CloseButtons();
            case 5 -> new Wheel();
            default -> new Patience();
        };
    }

    boolean isSolved() {
        return solved;
    }

    protected void solve() {
        solved = true;
        sound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.2f);
    }

    protected void fail(Component message) {
        feedback = message;
        feedbackColor = BAD;
        sound(SoundEvents.VILLAGER_NO, 1);
    }

    protected static void sound(SoundEvent sound, float pitch) {
        if (Minecraft.getInstance().player != null) Minecraft.getInstance().player.playSound(sound, 1, pitch);
    }

    void tick() {
        age++;
    }

    /** Draws the panel, its prompt and the feedback, then the captcha itself */
    void render(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
        g.fillGradient(x, y, x + w, y + h, 0xFF1F2340, 0xFF0B0D1A);
        // Faint scan lines
        for (int line = y + 18; line < y + h; line += 4) g.fill(x + 1, line, x + w - 1, line + 1, 0x08FFFFFF);
        g.renderOutline(x, y, w, h, ACCENT);
        g.renderOutline(x + 1, y + 1, w - 2, h - 2, 0x407C4DFF);

        // Header, with a blinking "robot detector" light
        g.fillGradient(x + 1, y + 1, x + w - 1, y + 16, 0xFF8C63FF, 0xFF4A2A9E);
        g.drawString(font, Component.literal("✔ ").append(Component.translatable(KEY + "header")), x + 6, y + 4, 0xFFFFFFFF, true);
        boolean blink = (age / 8) % 2 == 0;
        g.fill(x + w - 13, y + 5, x + w - 6, y + 12, blink ? GOOD : 0xFF1B5E20);
        g.renderOutline(x + w - 14, y + 4, 9, 9, 0xFF000000);

        int lineY = y + 21;
        for (FormattedCharSequence line : font.split(prompt(), w - 14)) {
            g.drawString(font, line, x + 7, lineY, TEXT, true);
            lineY += font.lineHeight + 1;
        }
        renderBody(g, font, x, y, w, h, mouseX, mouseY);
        if (feedback != null) {
            // In a pill at the bottom
            int fw = font.width(feedback) + 12;
            g.fill(x + (w - fw) / 2, y + h - 15, x + (w + fw) / 2, y + h - 3, 0xC0000000);
            g.renderOutline(x + (w - fw) / 2, y + h - 15, fw, 12, (feedbackColor & 0x00FFFFFF) | 0x80000000);
            g.drawCenteredString(font, feedback, x + w / 2, y + h - 13, feedbackColor);
        }
    }

    protected abstract Component prompt();

    protected abstract void renderBody(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY);

    abstract void click(double mouseX, double mouseY, int x, int y, int w, int h);

    void release() {}

    /** @return whether the captcha used the typed character */
    boolean typed(char character) {
        return false;
    }

    /** @return whether the captcha used the key */
    boolean key(int keyCode) {
        return false;
    }

    protected static boolean inside(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    protected static void button(GuiGraphics g, Font font, Component text, int x, int y, int w, int h, boolean hover, int color) {
        g.fill(x + 1, y + 2, x + w + 1, y + h + 2, 0x80000000);
        g.fillGradient(x, y, x + w, y + h, hover ? mix(color, 0xFFFFFFFF, 0.3f) : mix(color, 0xFFFFFFFF, 0.1f), mix(color, 0xFF000000, 0.35f));
        g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x50FFFFFF);
        g.renderOutline(x, y, w, h, hover ? 0xFFFFFFFF : mix(color, 0xFF000000, 0.6f));
        g.drawCenteredString(font, text, x + w / 2, y + (h - font.lineHeight) / 2 + 1, 0xFFFFFFFF);
    }

    protected static int mix(int from, int to, float t) {
        int r = (int) Mth.lerp(t, (from >> 16) & 0xFF, (to >> 16) & 0xFF);
        int gr = (int) Mth.lerp(t, (from >> 8) & 0xFF, (to >> 8) & 0xFF);
        int b = (int) Mth.lerp(t, from & 0xFF, to & 0xFF);
        return 0xFF000000 | r << 16 | gr << 8 | b;
    }

    /** Text drawn over the items rendered before it */
    protected static void onTop(GuiGraphics g, Runnable draw) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 250);
        draw.run();
        g.pose().popPose();
    }

    /** Select every square with money in it. The money the player no longer has, of course */
    private static final class Grid extends AdCaptcha {
        private static final int CELL = 26;
        private static final List<ItemStack> JUNK = List.of(new ItemStack(Items.DIRT), new ItemStack(Items.ROTTEN_FLESH),
                new ItemStack(Items.STICK), new ItemStack(Items.POISONOUS_POTATO), new ItemStack(Items.DEAD_BUSH),
                new ItemStack(Items.PAPER), new ItemStack(Items.BONE), new ItemStack(Items.STRING));
        private final List<ItemStack> cells = new ArrayList<>();
        private final Set<Integer> money = new HashSet<>();
        private final Set<Integer> selected = new HashSet<>();

        Grid() {
            shuffle();
        }

        private void shuffle() {
            cells.clear();
            money.clear();
            selected.clear();
            List<Integer> order = new ArrayList<>(List.of(0, 1, 2, 3, 4, 5, 6, 7, 8));
            Collections.shuffle(order, new java.util.Random(random.nextLong()));
            int coins = 3 + random.nextInt(3);
            for (int i = 0; i < coins; i++) money.add(order.get(i));
            Coin[] values = Coin.values();
            for (int i = 0; i < 9; i++) {
                cells.add(money.contains(i) ? values[random.nextInt(values.length)].asStack() : JUNK.get(random.nextInt(JUNK.size())));
            }
        }

        @Override
        protected Component prompt() {
            return Component.translatable(KEY + "grid");
        }

        private int gridX(int x, int w) { return x + (w - 3 * CELL) / 2 - 30; }
        private int gridY(int y) { return y + 44; }
        private int verifyX(int x, int w) { return gridX(x, w) + 3 * CELL + 14; }
        private int verifyY(int y) { return gridY(y) + CELL + 4; }

        @Override
        protected void renderBody(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
            int gx = gridX(x, w);
            int gy = gridY(y);
            for (int i = 0; i < 9; i++) {
                int cx = gx + (i % 3) * CELL;
                int cy = gy + (i / 3) * CELL;
                boolean on = selected.contains(i);
                boolean hover = inside(mouseX, mouseY, cx, cy, CELL - 2, CELL - 2);
                g.fillGradient(cx, cy, cx + CELL - 2, cy + CELL - 2, on ? 0xFF5E35B1 : hover ? SURFACE_HI : SURFACE, on ? 0xFF311B92 : 0xFF1A1E33);
                g.renderOutline(cx, cy, CELL - 2, CELL - 2, on ? ACCENT : BORDER);
                g.renderItem(cells.get(i), cx + (CELL - 18) / 2, cy + (CELL - 18) / 2);
                if (on) {
                    onTop(g, () -> {
                        g.fill(cx + CELL - 11, cy + 1, cx + CELL - 3, cy + 9, ACCENT);
                        g.drawString(font, "✔", cx + CELL - 10, cy + 1, 0xFFFFFFFF, false);
                    });
                }
            }
            int vx = verifyX(x, w);
            int vy = verifyY(y);
            button(g, font, Component.translatable(KEY + "verify"), vx, vy, 70, 18, inside(mouseX, mouseY, vx, vy, 70, 18), ACCENT);
        }

        @Override
        void click(double mouseX, double mouseY, int x, int y, int w, int h) {
            int gx = gridX(x, w);
            int gy = gridY(y);
            for (int i = 0; i < 9; i++) {
                if (inside(mouseX, mouseY, gx + (i % 3) * CELL, gy + (i / 3) * CELL, CELL - 2, CELL - 2)) {
                    if (!selected.remove(i)) selected.add(i);
                    sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.4f);
                    return;
                }
            }
            if (inside(mouseX, mouseY, verifyX(x, w), verifyY(y), 70, 18)) {
                if (selected.equals(money)) solve();
                else {
                    fail(Component.translatable(KEY + "grid.fail"));
                    shuffle();
                }
            }
        }
    }

    /** "I am not a robot", with a box that runs away from the mouse a few times, then checks how solvent you are */
    private static final class Checkbox extends AdCaptcha {
        private static final int DODGES = 3;
        private static final int CHECK_TICKS = 40;
        private int dodged = 0;
        private int offsetX = 0;
        private int offsetY = 0;
        private int checkingSince = -1;

        @Override
        protected Component prompt() {
            return Component.translatable(KEY + "checkbox");
        }

        private int boxX(int x) { return x + 20 + offsetX; }
        private int boxY(int y) { return y + 60 + offsetY; }

        @Override
        void tick() {
            super.tick();
            if (checkingSince >= 0 && age - checkingSince >= CHECK_TICKS && !isSolved()) solve();
        }

        @Override
        protected void renderBody(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
            int bx = boxX(x);
            int by = boxY(y);
            // The box runs away when the mouse comes near, until it gets tired
            if (checkingSince < 0 && dodged < DODGES && inside(mouseX, mouseY, bx - 4, by - 4, 22, 22)) {
                dodged++;
                offsetX = random.nextInt(Math.max(1, w - 190));
                offsetY = random.nextInt(50) - 20;
                feedback = Component.translatable(KEY + "checkbox.dodge" + dodged);
                feedbackColor = MUTED;
                sound(SoundEvents.CHICKEN_EGG, 1.5f);
                bx = boxX(x);
                by = boxY(y);
            }
            g.fill(bx - 5, by - 4, bx + 151, by + 22, 0x80000000);
            g.fillGradient(bx - 6, by - 6, bx + 150, by + 20, SURFACE_HI, SURFACE);
            g.renderOutline(bx - 6, by - 6, 156, 26, BORDER);
            g.fill(bx, by, bx + 14, by + 14, FIELD);
            g.renderOutline(bx, by, 14, 14, inside(mouseX, mouseY, bx - 6, by - 6, 156, 26) ? ACCENT : MUTED);
            if (checkingSince >= 0) {
                if (isSolved()) g.drawString(font, "✔", bx + 3, by + 3, GOOD, true);
                else {
                    // Spinner
                    float angle = (age - checkingSince) * 0.5f;
                    g.fill(bx + 6 + (int) (Mth.cos(angle) * 4), by + 6 + (int) (Mth.sin(angle) * 4),
                            bx + 9 + (int) (Mth.cos(angle) * 4), by + 9 + (int) (Mth.sin(angle) * 4), ACCENT);
                }
            }
            g.drawString(font, Component.translatable(KEY + "checkbox.label"), bx + 20, by + 3, TEXT, true);
            if (checkingSince >= 0 && !isSolved()) {
                g.drawCenteredString(font, Component.translatable(KEY + "checkbox.checking"), x + w / 2, y + h - 30, MUTED);
            }
        }

        @Override
        void click(double mouseX, double mouseY, int x, int y, int w, int h) {
            if (checkingSince >= 0 || dodged < DODGES) return;
            if (inside(mouseX, mouseY, boxX(x) - 6, boxY(y) - 6, 156, 26)) {
                checkingSince = age;
                feedback = null;
                sound(SoundEvents.UI_BUTTON_CLICK.value(), 1);
            }
        }
    }

    /** 2 + 2, where the right answer includes the fees */
    private static final class Maths extends AdCaptcha {
        private static final String[] ANSWERS = {"four", "five", "twenty_two", "fees"};
        private final List<String> order = new ArrayList<>(List.of(ANSWERS));

        Maths() {
            Collections.shuffle(order, new java.util.Random(random.nextLong()));
        }

        @Override
        protected Component prompt() {
            return Component.translatable(KEY + "maths");
        }

        private int answerX(int i, int x, int w) { return x + 10 + (i % 2) * ((w - 30) / 2 + 10); }
        private int answerY(int i, int y) { return y + 48 + (i / 2) * 26; }
        private int answerW(int w) { return (w - 30) / 2; }

        @Override
        protected void renderBody(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
            for (int i = 0; i < order.size(); i++) {
                int ax = answerX(i, x, w);
                int ay = answerY(i, y);
                button(g, font, Component.translatable(KEY + "maths." + order.get(i)), ax, ay, answerW(w), 20,
                        inside(mouseX, mouseY, ax, ay, answerW(w), 20), 0xFF00897B);
            }
        }

        @Override
        void click(double mouseX, double mouseY, int x, int y, int w, int h) {
            for (int i = 0; i < order.size(); i++) {
                if (!inside(mouseX, mouseY, answerX(i, x, w), answerY(i, y), answerW(w), 20)) continue;
                String answer = order.get(i);
                if (answer.equals("fees")) solve();
                else {
                    fail(Component.translatable(KEY + "maths." + (answer.equals("four") ? "almost" : "wrong")));
                    Collections.shuffle(order, new java.util.Random(random.nextLong()));
                }
                return;
            }
        }
    }

    /** Type the wobbly text. The text is a confession */
    private static final class Typing extends AdCaptcha {
        private static final int[] PASTELS = {0xFFFF8A80, 0xFFFFD180, 0xFFFFFF8D, 0xFFCCFF90, 0xFF84FFFF, 0xFF82B1FF, 0xFFB388FF, 0xFFFF80AB};
        private static final String[] WORDS = {"jesuisfauche", "vivelesfrais", "donnezatim", "jaimelesdettes", "mercibanquier",
                "fautpayerlurssaf", "trouvesunvraimetier", "getfisced", "cemessageestvraimentlongdisdonc","controlefiscal"};
        private String word = WORDS[random.nextInt(WORDS.length)];
        private String input = "";

        @Override
        protected Component prompt() {
            return Component.translatable(KEY + "typing");
        }

        @Override
        protected void renderBody(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
            // The wobbly letters, each its own size, angle and colour
            int letterX = x + (w - word.length() * 12) / 2;
            int baseY = y + 58;
            g.fillGradient(x + 20, baseY - 14, x + w - 20, baseY + 22, SURFACE_HI, SURFACE);
            g.renderOutline(x + 20, baseY - 14, w - 40, 36, BORDER);
            for (int i = 0; i < word.length(); i++) {
                float wobble = Mth.sin((age + i * 7) * 0.12f);
                g.pose().pushPose();
                g.pose().translate(letterX + i * 12, baseY + wobble * 4, 0);
                g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(wobble * 25 + (i % 3 - 1) * 10));
                g.pose().scale(1.6f + (i % 2) * 0.4f, 1.6f + (i % 2) * 0.4f, 1);
                int color = PASTELS[(i * 3) % PASTELS.length];
                g.drawString(font, String.valueOf(word.charAt(i)), 0, 0, color, true);
                g.pose().popPose();
            }
            // A line through it all, like the real ones
            for (int i = 0; i < w - 50; i += 2) {
                g.fill(x + 25 + i, baseY + 4 + (int) (Mth.sin(i * 0.08f + age * 0.05f) * 6), x + 27 + i, baseY + 5 + (int) (Mth.sin(i * 0.08f + age * 0.05f) * 6), 0x90FFFFFF);
            }
            // The answer box, with a blinking cursor
            int boxY = y + 92;
            g.fill(x + 50, boxY, x + w - 50, boxY + 16, FIELD);
            g.renderOutline(x + 50, boxY, w - 100, 16, ACCENT);
            g.drawString(font, input + ((age / 10) % 2 == 0 ? "_" : ""), x + 54, boxY + 4, TEXT, true);
            g.drawCenteredString(font, Component.translatable(KEY + "typing.hint"), x + w / 2, boxY + 21, MUTED);
        }

        @Override
        void click(double mouseX, double mouseY, int x, int y, int w, int h) {}

        @Override
        boolean typed(char character) {
            if (input.length() < 40 && Character.isLetterOrDigit(character)) input += Character.toLowerCase(character);
            return true;
        }

        @Override
        boolean key(int keyCode) {
            if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE) {
                if (!input.isEmpty()) input = input.substring(0, input.length() - 1);
                return true;
            }
            if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) {
                if (input.equals(word)) solve();
                else {
                    fail(Component.translatable(KEY + "typing.fail"));
                    word = WORDS[random.nextInt(WORDS.length)];
                    input = "";
                }
                return true;
            }
            return false;
        }
    }

    /** Six close buttons, only one of them closes. The others were more ads */
    private static final class CloseButtons extends AdCaptcha {
        private static final String[] LABELS = {"a", "b", "c", "d", "e", "f"};
        private final List<String> left = new ArrayList<>(List.of(LABELS));
        private final String real = LABELS[random.nextInt(LABELS.length)];
        private int fails = 0;

        CloseButtons() {
            Collections.shuffle(left, new java.util.Random(random.nextLong()));
        }

        @Override
        protected Component prompt() {
            return Component.translatable(KEY + "close");
        }

        private int bx(int i, int x, int w) { return x + 12 + (i % 3) * ((w - 24) / 3); }
        private int by(int i, int y) { return y + 50 + (i / 3) * 30; }
        private int bw(int w) { return (w - 24) / 3 - 6; }

        @Override
        protected void renderBody(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
            for (int i = 0; i < left.size(); i++) {
                int jitter = (int) (Mth.sin((age + i * 11) * 0.3f) * 1.5f);
                button(g, font, Component.translatable(KEY + "close." + left.get(i)), bx(i, x, w) + jitter, by(i, y), bw(w), 20,
                        inside(mouseX, mouseY, bx(i, x, w), by(i, y), bw(w), 20), 0xFFE53935);
            }
        }

        @Override
        void click(double mouseX, double mouseY, int x, int y, int w, int h) {
            for (int i = 0; i < left.size(); i++) {
                if (!inside(mouseX, mouseY, bx(i, x, w), by(i, y), bw(w), 20)) continue;
                if (left.get(i).equals(real)) solve();
                else {
                    left.remove(i);
                    fail(Component.translatable(KEY + "close.fail" + Math.min(fails++, 3)));
                }
                return;
            }
        }
    }

    /** A slot machine reel that lands on "Close", eventually: never before the third spin */
    private static final class Wheel extends AdCaptcha {
        private static final String[] SEGMENTS = {"close", "again", "another_ad", "fees", "again", "double_debt"};
        private static final int[] COLORS = {0xFF2E7D32, 0xFF1565C0, 0xFF6A1B9A, 0xFFEF6C00, 0xFF1565C0, 0xFFC62828};
        private static final int SPIN_TICKS = 50;
        private static final int ROW = 20;
        private float position = 2; // the segment in the middle of the window, starts on "fees"
        private float from = 0;
        private float to = 0;
        private int spinStart = -1;
        private int spins = 0;
        private int lastRow = 0;

        @Override
        protected Component prompt() {
            return Component.translatable(KEY + "wheel");
        }

        private float positionAt(float time) {
            if (spinStart < 0) return position;
            float t = Mth.clamp((time - spinStart) / SPIN_TICKS, 0, 1);
            return from + (to - from) * (1 - (1 - t) * (1 - t) * (1 - t));
        }

        @Override
        void tick() {
            super.tick();
            if (spinStart < 0) return;
            int row = Mth.floor(positionAt(age) + 0.5f);
            if (row != lastRow) {
                lastRow = row;
                sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1.8f);
            }
            if (age - spinStart >= SPIN_TICKS) {
                position = to;
                spinStart = -1;
                spins++;
                String landed = SEGMENTS[Math.floorMod((int) to, SEGMENTS.length)];
                if (landed.equals("close")) solve();
                else fail(Component.translatable(KEY + "wheel.result." + landed));
            }
        }

        @Override
        protected void renderBody(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
            float time = age + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
            float p = positionAt(time);
            int winW = 160;
            int winX = x + (w - winW) / 2;
            int winY = y + 40;
            int winH = ROW * 3;

            // Cabinet around the reel
            g.fill(winX - 7, winY - 5, winX + winW + 9, winY + winH + 7, 0x80000000);
            g.fillGradient(winX - 8, winY - 6, winX + winW + 8, winY + winH + 6, 0xFFFFD54F, 0xFFB8860B);
            g.fill(winX - 2, winY - 2, winX + winW + 2, winY + winH + 2, 0xFF000000);

            // The reel, scrolling
            g.enableScissor(winX, winY, winX + winW, winY + winH);
            int first = Mth.floor(p) - 2;
            for (int k = first; k <= first + 4; k++) {
                int index = Math.floorMod(k, SEGMENTS.length);
                int rowY = winY + ROW + Math.round((k - p) * ROW);
                int color = COLORS[index];
                g.fillGradient(winX, rowY, winX + winW, rowY + ROW, mix(color, 0xFFFFFFFF, 0.2f), mix(color, 0xFF000000, 0.3f));
                g.fill(winX, rowY + ROW - 1, winX + winW, rowY + ROW, 0x60000000);
                g.drawCenteredString(font, Component.translatable(KEY + "wheel." + SEGMENTS[index]), winX + winW / 2, rowY + 6, 0xFFFFFFFF);
            }
            g.disableScissor();
            // The rows above and below are in the shade, the middle one is framed
            g.fillGradient(winX, winY, winX + winW, winY + ROW, 0xC0000000, 0x60000000);
            g.fillGradient(winX, winY + 2 * ROW, winX + winW, winY + winH, 0x60000000, 0xC0000000);
            g.renderOutline(winX - 1, winY + ROW - 1, winW + 2, ROW + 2, 0xFFFFD54F);
            g.drawString(font, "▶", winX - 7, winY + ROW + 6, 0xFFFFFFFF, true);
            g.drawString(font, "◀", winX + winW + 2, winY + ROW + 6, 0xFFFFFFFF, true);

            int bx = x + w / 2 - 45;
            int by = winY + winH + 12;
            boolean spinning = spinStart >= 0;
            button(g, font, Component.translatable(KEY + "wheel.spin"), bx, by, 90, 20,
                    !spinning && inside(mouseX, mouseY, bx, by, 90, 20), spinning ? 0xFF5C6370 : 0xFFE53935);
        }

        @Override
        void click(double mouseX, double mouseY, int x, int y, int w, int h) {
            if (spinStart >= 0) return;
            if (!inside(mouseX, mouseY, x + w / 2 - 45, y + 40 + ROW * 3 + 12, 90, 20)) return;
            // Where it lands is decided now, so the reel slows down right on it
            int target = spins >= 2 ? 0 : 1 + random.nextInt(SEGMENTS.length - 1);
            int current = Math.floorMod(Math.round(position), SEGMENTS.length);
            from = position;
            to = Math.round(position) + Math.floorMod(target - current, SEGMENTS.length) + SEGMENTS.length * 3;
            spinStart = age;
            lastRow = Math.round(position);
            feedback = null;
            sound(SoundEvents.UI_BUTTON_CLICK.value(), 1);
        }
    }

    /** Hold the button to prove your patience. The connection drops once, right before the end */
    private static final class Patience extends AdCaptcha {
        private static final int HOLD_TICKS = 3 * 20;
        private int held = 0;
        private boolean holding = false;
        private boolean dropped = false;

        @Override
        protected Component prompt() {
            return Component.translatable(KEY + "patience");
        }

        @Override
        void tick() {
            super.tick();
            if (!holding || isSolved()) return;
            held++;
            if (!dropped && held >= HOLD_TICKS * 9 / 10) {
                dropped = true;
                holding = false;
                held = 0;
                fail(Component.translatable(KEY + "patience.dropped"));
            } else if (held >= HOLD_TICKS) solve();
        }

        private int bx(int x, int w) { return x + w / 2 - 60; }
        private int by(int y) { return y + 52; }

        @Override
        protected void renderBody(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
            int bx = bx(x, w);
            int by = by(y);
            button(g, font, Component.translatable(holding ? KEY + "patience.holding" : KEY + "patience.hold"), bx, by, 120, 24,
                    holding || inside(mouseX, mouseY, bx, by, 120, 24), holding ? 0xFF00C853 : ACCENT);
            // Progress bar, glowing at its tip
            int barY = by + 36;
            int filled = (w - 60) * Math.min(held, HOLD_TICKS) / HOLD_TICKS;
            g.fill(x + 30, barY, x + w - 30, barY + 10, FIELD);
            if (filled > 0) {
                g.fillGradient(x + 30, barY, x + 30 + filled, barY + 10, 0xFF69F0AE, 0xFF00A152);
                g.fill(x + 28 + filled, barY - 1, x + 31 + filled, barY + 11, 0xC0FFFFFF);
            }
            g.renderOutline(x + 30, barY, w - 60, 10, BORDER);
            g.drawCenteredString(font, (100 * Math.min(held, HOLD_TICKS) / HOLD_TICKS) + " %", x + w / 2, barY + 14, MUTED);
        }

        @Override
        void click(double mouseX, double mouseY, int x, int y, int w, int h) {
            if (inside(mouseX, mouseY, bx(x, w), by(y), 120, 24)) {
                holding = true;
                feedback = null;
            }
        }

        @Override
        void release() {
            // Letting go starts it all over again
            if (holding && !isSolved()) {
                holding = false;
                held = 0;
                feedback = Component.translatable(KEY + "patience.released");
                feedbackColor = MUTED;
            }
        }
    }
}
