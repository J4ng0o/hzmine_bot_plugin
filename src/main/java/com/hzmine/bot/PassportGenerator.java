package com.hzmine.bot;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.TimeZone;

public class PassportGenerator {

    // ==== Большой квадрат (внутренняя область рамки) ====
    private static final int SKIN_X = 44,  SKIN_Y = 42,  SKIN_W = 326, SKIN_H = 376;
    private static final int SKIN_PADDING = 12;
    // Сдвиг персонажа: + вниз, - вверх
    private static final int SKIN_OFFSET_Y = 14;

    // ==== Маленькие квадраты (внутренние области рамок) ====
    private static final int TG_X = 64,   TG_Y = 580,   TG_W = 114,   TG_H = 114;
    private static final int PLUS_X = 242, PLUS_Y = 580, PLUS_W = 114, PLUS_H = 114;

    // Сдвиги аватарки TG и галочки (отрицательные = влево/вверх)
    private static final int TG_SHIFT_Y = -6;
    private static final int PLUS_SHIFT_X = -6;
    private static final int PLUS_SHIFT_Y = -6;

    // ==== Текстовые строки ====
    private static final int TEXT_LEFT_X   = 400;
    private static final int TEXT_RIGHT_X  = 975;

    private static final int LINE1_BASELINE_Y = 88;
    private static final int LINE2_BASELINE_Y = 202;
    private static final int LINE3_BASELINE_Y = 316;

    private static final float NICK_FONT_SIZE = 54f;
    private static final float INFO_FONT_SIZE = 44f;

    private static final int PIN_ICON_SIZE = 64;
    private static final int PIN_ICON_GAP = 14;

    private static final int LABEL_VALUE_GAP = 12;

    private static final Color TEXT_COLOR = new Color(43, 36, 28);
    private static final Color PIN_BG_COLOR = new Color(138, 107, 72, 180);

    private final File imagesFolder;
    private Font chaosFont;
    private boolean fontInitialized = false;

    public PassportGenerator(File imagesFolder) {
        this.imagesFolder = imagesFolder;
    }

    public File generate(String nick, String uuid, PinsReader.PinData pins,
                         long linkedAt, BufferedImage telegramAvatar) throws Exception {
        File bgFile = new File(imagesFolder, "passport.png");
        if (!bgFile.exists()) throw new IllegalStateException("passport.png не найден в " + imagesFolder);

        BufferedImage bg = ImageIO.read(bgFile);
        Graphics2D g = bg.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        // 1. PFP — внутри рамки, опущен ниже
        try {
            BufferedImage pfp = downloadPfp(uuid, nick);
            if (pfp != null) {
                Shape oldClip = g.getClip();
                g.setClip(SKIN_X, SKIN_Y, SKIN_W, SKIN_H);

                drawImageContain(g,
                        pfp,
                        SKIN_X + SKIN_PADDING,
                        SKIN_Y + SKIN_PADDING + SKIN_OFFSET_Y,
                        SKIN_W - SKIN_PADDING * 2,
                        SKIN_H - SKIN_PADDING * 2 - SKIN_OFFSET_Y,
                        false, 1.0);

                g.setClip(oldClip);
            } else {
                System.out.println("!!! PFP для " + nick + " не найден ни в одном источнике.");
            }
        } catch (Exception e) {
            System.out.println("!!! Не удалось загрузить PFP для " + nick + ": " + e);
        }

        // 2. Аватар Telegram — приподнят, клип строго по квадрату
        if (telegramAvatar != null) {
            drawImageCoverShifted(g, telegramAvatar, TG_X, TG_Y, TG_W, TG_H, 0, TG_SHIFT_Y);
        }

        // 3. Галочка HZMINE+ — левее и вверх, клип строго по квадрату
        boolean hasPlus = pins != null && pins.unlocked != null && pins.unlocked.contains("hzmine_plus");
        if (hasPlus) {
            drawPinTrimmedShifted(g, "check", PLUS_X, PLUS_Y, PLUS_W, PLUS_H,
                    PLUS_SHIFT_X, PLUS_SHIFT_Y);
        }

        // 4. Строка 1: НИК + ПИН
        String currentPin = (pins == null || pins.current == null || pins.current.isBlank()
                || pins.current.equals("—")) ? null : pins.current;

        g.setColor(TEXT_COLOR);
        g.setFont(getChaosFont(Font.BOLD, NICK_FONT_SIZE));
        FontMetrics fmNick = g.getFontMetrics();
        int nickWidth = fmNick.stringWidth(nick);
        int pinBlockWidth = (currentPin != null) ? (PIN_ICON_GAP + PIN_ICON_SIZE) : 0;
        int totalLineWidth = nickWidth + pinBlockWidth;

        int areaWidth = TEXT_RIGHT_X - TEXT_LEFT_X;
        int startX = TEXT_LEFT_X + (areaWidth - totalLineWidth) / 2;

        g.drawString(nick, startX, LINE1_BASELINE_Y + 2);

        if (currentPin != null) {
            int pinX = startX + nickWidth + PIN_ICON_GAP;
            int pinY = LINE1_BASELINE_Y - PIN_ICON_SIZE + 10;
            drawPinTrimmed(g, currentPin, pinX, pinY, PIN_ICON_SIZE, PIN_ICON_SIZE);
        }

        // 5. Строка 2: UUID
        String shortUuid = (uuid != null && uuid.length() >= 8) ? uuid.substring(0, 8) : String.valueOf(uuid);
        g.setFont(getChaosFont(Font.BOLD, INFO_FONT_SIZE));
        FontMetrics fmUuid = g.getFontMetrics();
        int uuidLabelW = fmUuid.stringWidth("UUID:");
        int uuidValueW = fmUuid.stringWidth(shortUuid);
        int uuidTotalW = uuidLabelW + LABEL_VALUE_GAP + uuidValueW;
        int uuidStartX = TEXT_LEFT_X + (areaWidth - uuidTotalW) / 2;

        g.drawString("UUID:", uuidStartX, LINE2_BASELINE_Y);
        g.drawString(shortUuid, uuidStartX + uuidLabelW + LABEL_VALUE_GAP, LINE2_BASELINE_Y);

        // 6. Строка 3: дата привязки
        String dateStr = formatDate(linkedAt);
        g.setFont(getChaosFont(Font.BOLD, INFO_FONT_SIZE));
        FontMetrics fmDate = g.getFontMetrics();
        int dateLabelW = fmDate.stringWidth("Привязан:");
        int dateValueW = fmDate.stringWidth(dateStr);
        int dateTotalW = dateLabelW + LABEL_VALUE_GAP + dateValueW;
        int dateStartX = TEXT_LEFT_X + (areaWidth - dateTotalW) / 2;

        g.drawString("Привязан:", dateStartX, LINE3_BASELINE_Y);
        g.drawString(dateStr, dateStartX + dateLabelW + LABEL_VALUE_GAP, LINE3_BASELINE_Y);

        g.dispose();

        File out = File.createTempFile("passport-", ".png");
        ImageIO.write(bg, "png", out);
        return out;
    }

    // ===== Шрифт =====

    private void initFont() {
        if (fontInitialized) return;
        fontInitialized = true;

        File dir = new File(imagesFolder.getParentFile(), "fonts");
        File[] candidates = {
                new File(dir, "chaos16.otf"),
                new File(dir, "chaos16.ttf"),
                new File(dir, "Chaos16.otf"),
                new File(dir, "Chaos16.ttf")
        };

        for (File f : candidates) {
            if (f.exists()) {
                try {
                    chaosFont = Font.createFont(Font.TRUETYPE_FONT, f);
                    System.out.println("DEBUG: Загружен шрифт " + f.getName());
                    return;
                } catch (Exception e) {
                    System.out.println("!!! Не удалось загрузить " + f.getName() + ": " + e);
                }
            }
        }

        System.out.println("!!! chaos16 не найден в " + dir.getAbsolutePath() + ", использую SansSerif.");
        chaosFont = new Font("SansSerif", Font.PLAIN, 12);
    }

    private Font getChaosFont(int style, float size) {
        initFont();
        return chaosFont.deriveFont(style, size);
    }

    // ===== Загрузка PFP =====

    private BufferedImage downloadPfp(String uuid, String nick) {
        BufferedImage skin = readImage("https://mc-heads.net/skin/" + nick);
        if (skin == null && uuid != null && !uuid.isBlank()) {
            skin = readImage("https://crafatar.com/skins/" + uuid);
        }
        if (skin != null) {
            return buildFrontBust(skin);
        }

        BufferedImage avatar = readImage("https://mc-heads.net/avatar/" + nick + "/256");
        if (avatar != null) return avatar;

        if (uuid != null && !uuid.isBlank()) {
            BufferedImage craf = readImage("https://crafatar.com/avatars/" + uuid + "?size=256&overlay");
            if (craf != null) return craf;
        }
        return null;
    }

    private BufferedImage buildFrontBust(BufferedImage skin) {
        int sh = skin.getHeight();
        int scale = 4;

        BufferedImage bust = new BufferedImage(16 * scale, 19 * scale, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = bust.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        g.drawImage(skin, 4 * scale, 0, 12 * scale, 8 * scale, 8, 8, 16, 16, null);

        g.drawImage(skin, 4 * scale, 8 * scale, 12 * scale, 16 * scale, 20, 20, 28, 28, null);
        for (int i = 0; i < 3; i++) {
            g.drawImage(skin, 4 * scale, (16 + i) * scale, 12 * scale, (17 + i) * scale,
                    20, 27, 28, 28, null);
        }

        if (sh >= 64) {
            g.drawImage(skin, 0, 8 * scale, 4 * scale, 19 * scale, 44, 20, 48, 31, null);
        } else {
            g.drawImage(skin, 0, 8 * scale, 4 * scale, 16 * scale, 44, 20, 48, 28, null);
            for (int i = 0; i < 3; i++) {
                g.drawImage(skin, 0, (16 + i) * scale, 4 * scale, (17 + i) * scale,
                        44, 27, 48, 28, null);
            }
        }

        if (sh >= 64) {
            g.drawImage(skin, 12 * scale, 8 * scale, 16 * scale, 19 * scale, 36, 52, 40, 63, null);
        } else {
            BufferedImage rightArm = skin.getSubimage(44, 20, 4, 8);
            g.drawImage(rightArm, 12 * scale, 8 * scale, 16 * scale, 16 * scale, 4, 0, 0, 8, null);
            for (int i = 0; i < 3; i++) {
                g.drawImage(rightArm, 12 * scale, (16 + i) * scale, 16 * scale, (17 + i) * scale,
                        4, 7, 0, 8, null);
            }
        }

        if (sh >= 64) {
            g.drawImage(skin, 4 * scale, 0, 12 * scale, 8 * scale, 40, 8, 48, 16, null);

            g.drawImage(skin, 4 * scale, 8 * scale, 12 * scale, 16 * scale, 20, 36, 28, 44, null);
            for (int i = 0; i < 3; i++) {
                g.drawImage(skin, 4 * scale, (16 + i) * scale, 12 * scale, (17 + i) * scale,
                        20, 43, 28, 44, null);
            }

            g.drawImage(skin, 0, 8 * scale, 4 * scale, 19 * scale, 44, 36, 48, 47, null);
            g.drawImage(skin, 12 * scale, 8 * scale, 16 * scale, 19 * scale, 52, 52, 56, 63, null);
        }

        g.dispose();
        return bust;
    }

    private BufferedImage readImage(String urlStr) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("User-Agent", "HZMineBot/1.0 (+https://t.me/hzminechannel)");
            conn.setInstanceFollowRedirects(true);

            int code = conn.getResponseCode();
            if (code != 200) return null;

            try (InputStream in = conn.getInputStream()) {
                return ImageIO.read(in);
            }
        } catch (Exception e) {
            System.out.println("!!! Ошибка загрузки изображения " + urlStr + ": " + e);
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    // ===== Рисование =====

    private void drawImageContain(Graphics2D g, BufferedImage img, int x, int y, int w, int h,
                                  boolean alignBottom, double zoom) {
        if (img == null) return;

        double imgRatio = (double) img.getWidth() / img.getHeight();
        double boxRatio = (double) w / h;

        int drawW, drawH;
        if (imgRatio > boxRatio) {
            drawW = w;
            drawH = (int) (w / imgRatio);
        } else {
            drawH = h;
            drawW = (int) (h * imgRatio);
        }

        drawW = (int) (drawW * zoom);
        drawH = (int) (drawH * zoom);

        int drawX = x + (w - drawW) / 2;
        int drawY = alignBottom ? (y + h - drawH) : (y + (h - drawH) / 2);

        Shape oldClip = g.getClip();
        g.setClip(x, y, w, h);
        g.drawImage(img, drawX, drawY, drawW, drawH, null);
        g.setClip(oldClip);
    }

    /**
     * Рисует изображение с заполнением квадрата (cover) и сдвигом внутри клипа.
     * dx, dy — сдвиг (отрицательные = влево/вверх), клип остаётся строго по (x,y,w,h).
     */
    private void drawImageCoverShifted(Graphics2D g, BufferedImage img,
                                       int x, int y, int w, int h, int dx, int dy) {
        if (img == null) return;

        Shape oldClip = g.getClip();
        g.setClip(x, y, w, h);

        // Расширяем область отрисовки так, чтобы после сдвига не было пустот,
        // но центр картинки смещался на dx/dy.
        int drawX = x + 2 * dx;
        int drawY = y + 2 * dy;
        int drawW = w - 2 * dx;
        int drawH = h - 2 * dy;

        drawImageCover(g, img, drawX, drawY, drawW, drawH);

        g.setClip(oldClip);
    }

    private void drawPinTrimmed(Graphics2D g, String pinName, int x, int y, int w, int h) {
        if (pinName == null || pinName.isBlank()) return;

        File f = new File(imagesFolder, pinName + ".png");
        if (!f.exists() && pinName.equals("check")) {
            f = new File(imagesFolder, "hzmine_plus.png");
        }

        if (f.exists()) {
            try {
                BufferedImage img = ImageIO.read(f);
                img = trimTransparent(img);
                drawImageContain(g, img, x, y, w, h, false, 1.0);
                return;
            } catch (Exception e) {
                System.out.println("!!! Не удалось прочитать пин " + f.getName() + ": " + e);
            }
        }

        drawTextBadge(g, pinName, x, y, w, h);
    }

    private void drawPinTrimmedShifted(Graphics2D g, String pinName,
                                       int x, int y, int w, int h, int dx, int dy) {
        if (pinName == null || pinName.isBlank()) return;

        File f = new File(imagesFolder, pinName + ".png");
        if (!f.exists() && pinName.equals("check")) {
            f = new File(imagesFolder, "hzmine_plus.png");
        }

        if (f.exists()) {
            try {
                BufferedImage img = ImageIO.read(f);
                img = trimTransparent(img);
                drawImageCoverShifted(g, img, x, y, w, h, dx, dy);
                return;
            } catch (Exception e) {
                System.out.println("!!! Не удалось прочитать пин " + f.getName() + ": " + e);
            }
        }

        drawTextBadge(g, pinName, x, y, w, h);
    }

    private BufferedImage trimTransparent(BufferedImage img) {
        int w = img.getWidth();
        int h = img.getHeight();
        int minX = w, minY = h, maxX = -1, maxY = -1;

        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int alpha = (img.getRGB(x, y) >> 24) & 0xFF;
                if (alpha > 10) {
                    if (x < minX) minX = x;
                    if (y < minY) minY = y;
                    if (x > maxX) maxX = x;
                    if (y > maxY) maxY = y;
                }
            }
        }

        if (maxX < minX || maxY < minY) return img;

        int newW = maxX - minX + 1;
        int newH = maxY - minY + 1;
        BufferedImage out = new BufferedImage(newW, newH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(img, 0, 0, newW, newH, minX, minY, maxX + 1, maxY + 1, null);
        g.dispose();
        return out;
    }

    private void drawTextBadge(Graphics2D g, String text, int x, int y, int w, int h) {
        g.setColor(PIN_BG_COLOR);
        g.fill(new RoundRectangle2D.Float(x, y, w, h, 14, 14));

        g.setColor(Color.WHITE);
        int fontSize = Math.max(12, Math.min(24, h / 3));
        g.setFont(getChaosFont(Font.BOLD, fontSize));
        FontMetrics fm = g.getFontMetrics();

        String label = text.length() > 10 ? text.substring(0, 10) : text;
        int tx = x + (w - fm.stringWidth(label)) / 2;
        int ty = y + (h - fm.getHeight()) / 2 + fm.getAscent();
        g.drawString(label, tx, ty);
    }

    private void drawImageCover(Graphics2D g, BufferedImage img, int x, int y, int w, int h) {
        if (img == null) return;
        Shape oldClip = g.getClip();
        g.setClip(x, y, w, h);

        double imgRatio = (double) img.getWidth() / img.getHeight();
        double boxRatio = (double) w / h;

        int drawW, drawH, drawX, drawY;
        if (imgRatio > boxRatio) {
            drawH = h;
            drawW = (int) (h * imgRatio);
            drawX = x - (drawW - w) / 2;
            drawY = y;
        } else {
            drawW = w;
            drawH = (int) (w / imgRatio);
            drawX = x;
            drawY = y - (drawH - h) / 2;
        }
        g.drawImage(img, drawX, drawY, drawW, drawH, null);
        g.setClip(oldClip);
    }

    private String formatDate(long millis) {
        if (millis <= 0) return "—";
        SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy");
        sdf.setTimeZone(TimeZone.getTimeZone("Europe/Moscow"));
        return sdf.format(new Date(millis));
    }
}
