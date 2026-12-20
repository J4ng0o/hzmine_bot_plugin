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

    // ==== Маленькие квадраты ====
    private static final int TG_X = 64,   TG_Y = 580,   TG_W = 114,   TG_H = 114;
    private static final int PLUS_X = 242, PLUS_Y = 580, PLUS_W = 114, PLUS_H = 114;

    // Внутренний отступ для маленьких квадратов (чтобы картинки не упирались в рамку)
    private static final int SMALL_PADDING = 8;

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

        // 1. PFP — фронтальный 2D-бюст, собранный из текстуры скина (чёткий)
        try {
            BufferedImage pfp = downloadPfp(uuid, nick);
            if (pfp != null) {
                // Вписываем PFP в квадрат, центрируем
                int size = Math.min(SKIN_W, SKIN_H);
                int x = SKIN_X + (SKIN_W - size) / 2;
                int y = SKIN_Y + (SKIN_H - size) / 2;
                drawImageContain(g, pfp, x, y, size, size, false, 1.0);
            } else {
                System.out.println("!!! PFP для " + nick + " не найден ни в одном источнике.");
            }
        } catch (Exception e) {
            System.out.println("!!! Не удалось загрузить PFP для " + nick + ": " + e);
        }

        // 2. Аватар Telegram — вписываем ЦЕЛИКОМ (contain), центрируем
        if (telegramAvatar != null) {
            drawImageContain(g, telegramAvatar,
                    TG_X + SMALL_PADDING, TG_Y + SMALL_PADDING,
                    TG_W - SMALL_PADDING * 2, TG_H - SMALL_PADDING * 2,
                    false, 1.0);
        }

        // 3. Галочка HZMINE+ — вписываем ЦЕЛИКОМ (contain), центрируем
        boolean hasPlus = pins != null && pins.unlocked != null && pins.unlocked.contains("hzmine_plus");
        if (hasPlus) {
            drawPinContain(g, "check",
                    PLUS_X + SMALL_PADDING, PLUS_Y + SMALL_PADDING,
                    PLUS_W - SMALL_PADDING * 2, PLUS_H - SMALL_PADDING * 2);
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
            drawPinContain(g, currentPin, pinX, pinY, PIN_ICON_SIZE, PIN_ICON_SIZE);
        }

        // 5. Строка 2: UUID
        String shortUuid = (uuid != null && uuid.length() >= 8) ? uuid.substring(0, 8) : String.valueOf(uuid);
        g.setFont(getChaosFont(Font.PLAIN, INFO_FONT_SIZE));
        FontMetrics fmUuid = g.getFontMetrics();
        int uuidLabelW = fmUuid.stringWidth("UUID:");
        int uuidValueW = fmUuid.stringWidth(shortUuid);
        int uuidTotalW = uuidLabelW + LABEL_VALUE_GAP + uuidValueW;
        int uuidStartX = TEXT_LEFT_X + (areaWidth - uuidTotalW) / 2;

        g.drawString("UUID:", uuidStartX, LINE2_BASELINE_Y);
        g.drawString(shortUuid, uuidStartX + uuidLabelW + LABEL_VALUE_GAP, LINE2_BASELINE_Y);

        // 6. Строка 3: дата привязки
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

    // ===== Загрузка PFP (сборка фронтального бюста из текстуры) =====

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

    /**
     * Собирает фронтальный 2D-бюст из текстуры скина в увеличенном разрешении,
     * чтобы при растяжении пиксели оставались чёткими.
     */
    private BufferedImage buildFrontBust(BufferedImage skin) {
        int sh = skin.getHeight();

        // Исходный бюст 16x16, но рисуем сразу в 64x64 (x4) для чёткости
        int scale = 4;
        BufferedImage bust = new BufferedImage(16 * scale, 16 * scale, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = bust.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        // Голова: (8,8) 8x8 → в (4,0), масштаб x4
        g.drawImage(skin, 4 * scale, 0, 12 * scale, 8 * scale,
                8, 8, 16, 16, null);

        // Торс: (20,20) 8x8 → в (4,8), масштаб x4
        g.drawImage(skin, 4 * scale, 8 * scale, 12 * scale, 16 * scale,
                20, 20, 28, 28, null);

        // Правая рука: (44,20) 4x8 → в (0,8), масштаб x4
        g.drawImage(skin, 0, 8 * scale, 4 * scale, 16 * scale,
                44, 20, 48, 28, null);

        // Левая рука
        if (sh >= 64) {
            g.drawImage(skin, 12 * scale, 8 * scale, 16 * scale, 16 * scale,
                    36, 52, 40, 60, null);
        } else {
            // Зеркалим правую руку
            BufferedImage rightArm = skin.getSubimage(44, 20, 4, 8);
            g.drawImage(rightArm, 12 * scale, 8 * scale, 16 * scale, 16 * scale,
                    4, 0, 0, 8, null);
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

    /**
     * Вписывает изображение в прямоугольник с сохранением пропорций (contain),
     * центрирует. Если alignBottom = true — прижимает к низу.
     */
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
     * Рисует пин с вписыванием целиком (contain), без обрезки.
     */
    private void drawPinContain(Graphics2D g, String pinName, int x, int y, int w, int h) {
        if (pinName == null || pinName.isBlank()) return;

        File f = new File(imagesFolder, pinName + ".png");
        if (!f.exists() && pinName.equals("check")) {
            f = new File(imagesFolder, "hzmine_plus.png");
        }

        if (f.exists()) {
            try {
                BufferedImage img = ImageIO.read(f);
                drawImageContain(g, img, x, y, w, h, false, 1.0);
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

    private String formatDate(long millis) {
        if (millis <= 0) return "—";
        SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy");
        sdf.setTimeZone(TimeZone.getTimeZone("Europe/Moscow"));
        return sdf.format(new Date(millis));
    }
}
