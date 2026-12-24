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

    // ==== Большой квадрат (PFP) ====
    private static final int SKIN_X = 44,  SKIN_Y = 42,  SKIN_W = 326, SKIN_H = 376;

    // ==== Маленькие квадраты (ВНЕШНИЕ границы рамок) ====
    private static final int TG_OUTER_X = 64,   TG_OUTER_Y = 580,  TG_OUTER_SIZE = 114;
    private static final int PLUS_OUTER_X = 242, PLUS_OUTER_Y = 580, PLUS_OUTER_SIZE = 114;

    private static final int FRAME_THICKNESS = 4;

    private static final int TG_SHIFT_X = 0;
    private static final int TG_SHIFT_Y = 0;
    private static final int PLUS_SHIFT_X = 0;
    private static final int PLUS_SHIFT_Y = 0;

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

    private static final Color TEXT_COLOR = new Color(26, 26, 26);
    private static final Color PIN_BG_COLOR = new Color(138, 107, 72, 180);

    private final File imagesFolder;
    private final File modelsFolder;
    private final ObjRenderer objRenderer = new ObjRenderer();

    private Font chaosFont;
    private boolean fontInitialized = false;

    public PassportGenerator(File imagesFolder) {
        this.imagesFolder = imagesFolder;
        this.modelsFolder = new File(imagesFolder.getParentFile(), "models");
    }

    public void setCamera(double yaw, double pitch, double roll, double zoom, double offX, double offY) {
        objRenderer.setCamera(yaw, pitch, roll, zoom, offX, offY);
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

        // 1. PFP — рендер из модели, обрезаем прозрачные края и прижимаем к низу
        try {
            BufferedImage pfp = renderPfpFromModel(uuid, nick);
            if (pfp == null) pfp = downloadPfp(uuid, nick);

            if (pfp != null) {
                pfp = trimTransparent(pfp);
                pfp = trimBottom(pfp);

                Shape old = g.getClip();
                g.setClip(SKIN_X, SKIN_Y, SKIN_W, SKIN_H);
                drawImageContainBottom(g, pfp, SKIN_X, SKIN_Y, SKIN_W, SKIN_H, 0);
                g.setClip(old);
            } else {
                System.out.println("!!! PFP для " + nick + " не найден.");
            }
        } catch (Exception e) {
            System.out.println("!!! Не удалось получить PFP для " + nick + ": " + e);
        }

        // Внутренние области маленьких квадратов
        int tgInnerX = TG_OUTER_X + FRAME_THICKNESS;
        int tgInnerY = TG_OUTER_Y + FRAME_THICKNESS;
        int tgInnerSize = TG_OUTER_SIZE - FRAME_THICKNESS * 2;

        int plusInnerX = PLUS_OUTER_X + FRAME_THICKNESS;
        int plusInnerY = PLUS_OUTER_Y + FRAME_THICKNESS;
        int plusInnerSize = PLUS_OUTER_SIZE - FRAME_THICKNESS * 2;

        // 2. Аватар Telegram
        if (telegramAvatar != null) {
            drawImageCoverClipped(g, telegramAvatar,
                    tgInnerX, tgInnerY, tgInnerSize, tgInnerSize,
                    TG_SHIFT_X, TG_SHIFT_Y);
        }

        // 3. Галочка HZMINE+ — центрирована
        boolean hasPlus = pins != null && pins.unlocked != null && pins.unlocked.contains("hzmine_plus");
        if (hasPlus) {
            drawPinContain(g, "check",
                    plusInnerX, plusInnerY, plusInnerSize, plusInnerSize);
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

    // ===== Рендер PFP из .obj =====

    private BufferedImage renderPfpFromModel(String uuid, String nick) {
        File obj = new File(modelsFolder, "passport.obj");
        if (!obj.exists()) obj = new File(modelsFolder, "cube.obj");
        if (!obj.exists()) return null;

        try {
            BufferedImage skin = readImage("https://mc-heads.net/skin/" + nick);
            if (skin == null && uuid != null && !uuid.isBlank()) {
                skin = readImage("https://crafatar.com/skins/" + uuid);
            }
            if (skin == null) return null;

            return objRenderer.render(obj, skin, SKIN_W, SKIN_H);
        } catch (Exception e) {
            System.out.println("!!! Ошибка рендера модели: " + e);
            return null;
        }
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

    // ===== Fallback PFP =====

    private BufferedImage downloadPfp(String uuid, String nick) {
        BufferedImage skin = readImage("https://mc-heads.net/skin/" + nick);
        if (skin == null && uuid != null && !uuid.isBlank()) {
            skin = readImage("https://crafatar.com/skins/" + uuid);
        }
        if (skin != null) return buildFrontBust(skin);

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

        BufferedImage bust = new BufferedImage(16 * scale, 20 * scale, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = bust.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        g.drawImage(skin, 4 * scale, 0, 12 * scale, 8 * scale, 8, 8, 16, 16, null);
        g.drawImage(skin, 4 * scale, 8 * scale, 12 * scale, 20 * scale, 20, 20, 28, 32, null);
        g.drawImage(skin, 0, 8 * scale, 4 * scale, 20 * scale, 44, 20, 48, 32, null);

        if (sh >= 64) {
            g.drawImage(skin, 12 * scale, 8 * scale, 16 * scale, 20 * scale, 36, 52, 40, 64, null);
            g.drawImage(skin, 4 * scale, 0, 12 * scale, 8 * scale, 40, 8, 48, 16, null);
            g.drawImage(skin, 4 * scale, 8 * scale, 12 * scale, 20 * scale, 20, 36, 28, 48, null);
            g.drawImage(skin, 0, 8 * scale, 4 * scale, 20 * scale, 44, 36, 48, 48, null);
            g.drawImage(skin, 12 * scale, 8 * scale, 16 * scale, 20 * scale, 52, 52, 56, 64, null);
        } else {
            BufferedImage rightArm = skin.getSubimage(44, 20, 4, 12);
            g.drawImage(rightArm, 12 * scale, 8 * scale, 16 * scale, 20 * scale, 4, 0, 0, 12, null);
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

    private void drawImageContainBottom(Graphics2D g, BufferedImage img,
                                        int x, int y, int w, int h, int dy) {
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

        int drawX = x + (w - drawW) / 2;
        int drawY = y + h - drawH + dy;

        g.drawImage(img, drawX, drawY, drawW, drawH, null);
    }

    private void drawImageCoverClipped(Graphics2D g, BufferedImage img,
                                       int x, int y, int w, int h, int dx, int dy) {
        if (img == null) return;

        Shape old = g.getClip();
        g.setClip(x, y, w, h);

        int pad = 16;
        int boxX = x - pad + dx;
        int boxY = y - pad + dy;
        int boxW = w + pad * 2;
        int boxH = h + pad * 2;

        double imgRatio = (double) img.getWidth() / img.getHeight();
        double boxRatio = (double) boxW / boxH;

        int drawW, drawH, drawX, drawY;
        if (imgRatio > boxRatio) {
            drawH = boxH;
            drawW = (int) (boxH * imgRatio);
            drawX = boxX - (drawW - boxW) / 2;
            drawY = boxY;
        } else {
            drawW = boxW;
            drawH = (int) (boxW / imgRatio);
            drawX = boxX;
            drawY = boxY - (drawH - boxH) / 2;
        }

        g.drawImage(img, drawX, drawY, drawW, drawH, null);
        g.setClip(old);
    }

    private void drawPinContain(Graphics2D g, String pinName, int x, int y, int w, int h) {
        if (pinName == null || pinName.isBlank()) return;

        File f = new File(imagesFolder, pinName + ".png");
        if (!f.exists() && pinName.equals("check")) {
            f = new File(imagesFolder, "hzmine_plus.png");
        }

        if (f.exists()) {
            try {
                BufferedImage img = ImageIO.read(f);
                img = trimTransparent(img);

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

                int drawX = x + (w - drawW) / 2;
                int drawY = y + (h - drawH) / 2;

                g.drawImage(img, drawX, drawY, drawW, drawH, null);
                return;
            } catch (Exception e) {
                System.out.println("!!! Не удалось прочитать пин " + f.getName() + ": " + e);
            }
        }

        drawTextBadge(g, pinName, x, y, w, h);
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
                drawImageContainBottom(g, img, x, y, w, h, 0);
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

    private BufferedImage trimBottom(BufferedImage img) {
        int w = img.getWidth();
        int h = img.getHeight();
        int bottom = h - 1;

        while (bottom > 0) {
            boolean empty = true;
            for (int x = 0; x < w; x++) {
                int alpha = (img.getRGB(x, bottom) >> 24) & 0xFF;
                if (alpha > 10) { empty = false; break; }
            }
            if (!empty) break;
            bottom--;
        }

        if (bottom == h - 1) return img;

        BufferedImage out = new BufferedImage(w, bottom + 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(img, 0, 0, null);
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

    private String formatDate(long millis) {
        if (millis <= 0) return "—";
        SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy");
        sdf.setTimeZone(TimeZone.getTimeZone("Europe/Moscow"));
        return sdf.format(new Date(millis));
    }
}
