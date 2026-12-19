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

    // ==== Большой квадрат (скин) ====
    private static final int SKIN_X = 28,  SKIN_Y = 28,  SKIN_W = 319, SKIN_H = 389;

    // ==== Маленькие квадраты (фон) ====
    private static final int TG_X = 38,   TG_Y = 585,   TG_W = 129,   TG_H = 129;
    private static final int PLUS_X = 213, PLUS_Y = 585, PLUS_W = 129, PLUS_H = 129;

    // ==== Аватар Telegram ====
    private static final int TG_SIZE = 109;
    private static final int TG_OFFSET_X = 4;     // + вправо
    private static final int TG_OFFSET_Y = -4;    // - вверх

    // ==== HZMINE+ (в 2 раза больше, ровно по центру) ====
    private static final int PLUS_SIZE = 112;
    private static final int PLUS_OFFSET_X = 0;
    private static final int PLUS_OFFSET_Y = 0;

    // ==== Текстовые строки ====
    private static final int TEXT_LEFT_X   = 405;
    private static final int TEXT_RIGHT_X  = 985;

    private static final int LINE1_BASELINE_Y = 96;
    private static final int LINE2_BASELINE_Y = 210;
    private static final int LINE3_BASELINE_Y = 324;

    private static final float NICK_FONT_SIZE = 46f;
    private static final float INFO_FONT_SIZE = 38f;

    private static final int PIN_ICON_SIZE = 56;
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
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

        // 1. Скин (фронтальный 2D-бюст)
        try {
            BufferedImage skin = downloadSkinBust(uuid, nick);
            if (skin != null) {
                drawImageContain(g, skin, SKIN_X + 4, SKIN_Y + 4, SKIN_W - 8, SKIN_H - 8, true, 1.0);
            } else {
                System.out.println("!!! Скин для " + nick + " не найден ни в одном источнике.");
            }
        } catch (Exception e) {
            System.out.println("!!! Не удалось загрузить скин для " + nick + ": " + e);
        }

        // 2. Аватар Telegram
        if (telegramAvatar != null) {
            int tgX = TG_X + (TG_W - TG_SIZE) / 2 + TG_OFFSET_X;
            int tgY = TG_Y + (TG_H - TG_SIZE) / 2 + TG_OFFSET_Y;
            drawImageCover(g, telegramAvatar, tgX, tgY, TG_SIZE, TG_SIZE);
        }

        // 3. HZMINE+ — в 2 раза больше, ровно по центру
        boolean hasPlus = pins != null && pins.unlocked != null && pins.unlocked.contains("hzmine_plus");
        if (hasPlus) {
            int plusX = PLUS_X + (PLUS_W - PLUS_SIZE) / 2 + PLUS_OFFSET_X;
            int plusY = PLUS_Y + (PLUS_H - PLUS_SIZE) / 2 + PLUS_OFFSET_Y;
            drawPin(g, "hzmine_plus", plusX, plusY, PLUS_SIZE, PLUS_SIZE);
        }

        // 4. Строка 1: НИК + ПИН (по центру)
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
            drawPin(g, currentPin, pinX, pinY, PIN_ICON_SIZE, PIN_ICON_SIZE);
        }

        // 5. Строка 2: UUID (по центру)
        String shortUuid = (uuid != null && uuid.length() >= 8) ? uuid.substring(0, 8) : String.valueOf(uuid);
        g.setFont(getChaosFont(Font.PLAIN, INFO_FONT_SIZE));
        FontMetrics fmUuid = g.getFontMetrics();
        int uuidLabelW = fmUuid.stringWidth("UUID:");
        int uuidValueW = fmUuid.stringWidth(shortUuid);
        int uuidTotalW = uuidLabelW + LABEL_VALUE_GAP + uuidValueW;
        int uuidStartX = TEXT_LEFT_X + (areaWidth - uuidTotalW) / 2;

        g.drawString("UUID:", uuidStartX, LINE2_BASELINE_Y);
        g.drawString(shortUuid, uuidStartX + uuidLabelW + LABEL_VALUE_GAP, LINE2_BASELINE_Y);

        // 6. Строка 3: дата привязки (по центру)
        String dateStr = formatDate(linkedAt);
        g.setFont(getChaosFont(Font.PLAIN, INFO_FONT_SIZE));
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

    // ===== Загрузка скина =====

    private BufferedImage downloadSkinBust(String uuid, String nick) {
        BufferedImage img = readImage("https://mc-heads.net/body/" + nick + "/front");
        if (img != null) return img;

        img = readImage("https://mc-heads.net/body/" + nick + "/left");
        if (img != null) return img;

        if (uuid != null && !uuid.isBlank()) {
            img = readImage("https://crafatar.com/renders/body/" + uuid + "?overlay");
            if (img != null) return img;
        }
        return null;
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

    private void drawPin(Graphics2D g, String pinName, int x, int y, int w, int h) {
        if (pinName == null || pinName.isBlank()) return;

        File f = new File(imagesFolder, pinName + ".png");
        if (f.exists()) {
            try {
                BufferedImage img = ImageIO.read(f);
                drawImageCover(g, img, x, y, w, h);
                return;
            } catch (Exception e) {
                System.out.println("!!! Не удалось прочитать пин " + f.getName() + ": " + e);
            }
        }

        drawTextBadge(g, pinName, x, y, w, h);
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
