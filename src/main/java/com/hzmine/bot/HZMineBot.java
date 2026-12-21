package com.hzmine.bot;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.telegram.telegrambots.bots.DefaultBotOptions;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery;
import org.telegram.telegrambots.meta.api.methods.GetFile;
import org.telegram.telegrambots.meta.api.methods.GetUserProfilePhotos;
import org.telegram.telegrambots.meta.api.methods.send.SendDocument;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.send.SendPhoto;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.InputFile;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.PhotoSize;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.api.objects.UserProfilePhotos;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class HZMineBot extends TelegramLongPollingBot {

    private final String botToken;
    private final long adminId;
    private final String botUsername = "HZMineBot";
    private final File dataFolder;
    private final ProfileManager profileManager;
    private final LinkCodeManager linkCodeManager;
    private final PinsReader pinsReader;
    private final PassportGenerator passportGenerator;

    private final Map<Long, String> waitingForApplication = new ConcurrentHashMap<>();
    private final Map<Long, Integer> lastChannelMsg = new ConcurrentHashMap<>();
    private final Map<String, ApplicationType> applicationTypes = new LinkedHashMap<>();

    private static final String WELCOME_TEXT =
            "Привет! Я, бот сервера HILLZ. Здесь ты можешь посетить наш магазин," +
            "ознакомиться с самой важной информацией для игры на сервере," +
            "Создать обращение, а так же узнать с чего начать!";

    private static final String CHANNEL_TEXT =
            "Так же у нас есть [новостной канал](https://t.me/hillzhz), советую подписаться.";

    private static final String RULES_TEXT = """
            ◦ <b>Как попасть на сервер?</b>

            Первым делом стоит подать заявку на вступление. Сделать это можно прямо здесь, в этом же боте.
            После отправки заявки дождитесь её рассмотрения. С вами свяжутся, либо сразу добавят в конфу сервера.
            Как только вы окажетесь в беседе, обязательно ознакомьтесь с правилами. При желании можно установить моды. \
            Всю необходимую информацию - версию и IP сервера - вы найдете в канале «Важная инфа».

            ◦ <b>Что делать дальше?</b>

            Начинать на любом SMP-сервере стоит не с гонки за ресурсами, а с адаптации к сообществу. \
            Мир уже обжит другими игроками, поэтому ваша главная задача в первые часы - не потеряться, \
            не нарушить чужие границы и понять, как здесь всё устроено.
            Чтобы освоиться, вы можете:
            • Пообщаться с игроками в чате или войсчате;
            • Прогуляться по спавну и осмотреться.

            Механики на сервере в основном интуитивные. Но если возникнут вопросы - не стесняйтесь \
            заглядывать в вики в этом же боте или просто обращаться за помощью к другим игрокам.
            """.stripIndent().stripTrailing();

    private static final String APPLY_MENU_TEXT = """
            Выбери тип заявки, которую хочешь отправить:

            • <b>Жалоба</b> - если ты столкнулся с нарушением правил, читерством или багом.

            • <b>Заявка на вступление</b> - классическая анкета для новых игроков, желающих попасть на сервер.

            • <b>Идея</b> - если у тебя есть предложение по улучшению сервера, новый ивент или механика.

            • <b>Вики</b> - если ты хочешь предложить новый раздел для нашей вики. Опиши, что и как должно работать.
            """.stripIndent().stripTrailing();

    private static final String DONATE_TEXT = """
            Помимо нашей поддержки вы получаете:

            ◦ <b>Команды:</b> /sit, /lay, /spin, /crawl, /hat, /piss, /eas give - найди своё место в этом мире

            ◦ <b>Пин HZMINE+</b> - метка, которая выделит тебя среди других

            ◦ <b>Больше пинов за ивенты</b> - твой вклад в события заметят

            Функционал будет пополняться со временем, но сохранять свою нейтральность и не давать преимущество.

            Приобрести HZMINE+ можно <a href="https://hzmine.millida.trade">тут</a>
            """.stripIndent().stripTrailing();

    public HZMineBot(DefaultBotOptions options, String token, long adminId, File dataFolder,
                     ProfileManager profileManager, LinkCodeManager linkCodeManager,
                     PinsReader pinsReader, PassportGenerator passportGenerator) {
        super(options, token);
        this.botToken = token;
        this.adminId = adminId;
        this.dataFolder = dataFolder;
        this.profileManager = profileManager;
        this.linkCodeManager = linkCodeManager;
        this.pinsReader = pinsReader;
        this.passportGenerator = passportGenerator;

        System.out.println("DEBUG: BOT_TOKEN set=" + (botToken != null && !botToken.isBlank())
                + ", ADMIN_ID=" + adminId + ", username=" + botUsername);

        initApplicationTypes();
    }

    @Override
    public String getBotUsername() {
        return botUsername;
    }

    @Override
    public String getBotToken() {
        return botToken;
    }

    private void initApplicationTypes() {
        applicationTypes.put("apply_complaint", new ApplicationType("Жалоба", """
                📝 <b>Пример жалобы:</b>

                1. Никнейм нарушителя (если есть):
                2. Причина (читы, баг):
                3. Время и место происшествия:
                4. Свидетели (если есть):
                5. Что и как вообще произошло:

                <b>Отправь следующим сообщением свой текст жалобы.</b>
                Или нажми «Отмена», чтобы вернуться в меню.
                """.stripIndent().stripTrailing()));

        applicationTypes.put("apply_join", new ApplicationType("Заявка на вступление", """
                📝 <b>Пример заявки:</b>

                1. Ваш никнейм:
                2. Некоторые пожелания или цели игры на сервере:
                3. Опыт игры на подобных SMP серверах (если есть):
                4. Почему хочешь играть именно у нас?

                <b>Отправь следующим сообщением свой заполненный текст.</b>
                Или нажми «Отмена», чтобы вернуться в меню.
                """.stripIndent().stripTrailing()));

        applicationTypes.put("apply_idea", new ApplicationType("Идея", """
                📝 <b>Пример идеи:</b>

                1. Суть твоего предложения:
                2. Какую проблему это решит или что улучшит:
                3. Примерная реализация (по желанию):

                <b>Отправь следующим сообщением свой текст идеи.</b>
                Или нажми «Отмена», чтобы вернуться в меню.
                """.stripIndent().stripTrailing()));

        applicationTypes.put("apply_wiki", new ApplicationType("Заявка на добавление в вики", """
                📝 <b>Пример заявки на добавление в вики:</b>

                1. Название предмета/механики/раздела:
                2. В какой существующий раздел вики это добавить (или новый раздел):
                3. Краткое описание (что это и зачем):
                4. Рецепт крафта или способ получения (если применимо):

                <b>Отправь следующим сообщением свой заполненный текст.</b>
                Или нажми «Отмена», чтобы вернуться в меню.
                """.stripIndent().stripTrailing()));
    }

    @Override
    public void onUpdateReceived(Update update) {
        try {
            if (update.hasCallbackQuery()) {
                handleCallback(update.getCallbackQuery());
                return;
            }
            if (update.hasMessage()) {
                handleMessage(update.getMessage());
            }
        } catch (Exception e) {
            System.out.println("!!! Unhandled exception: " + e);
            e.printStackTrace();
        }
    }

    private void handleMessage(Message message) {
        long chatId = message.getChatId();
        String text = message.getText();

        if (text != null && text.toUpperCase().startsWith("HZ-")) {
            handleLinkCode(chatId, message.getFrom(), text.trim().toUpperCase());
            return;
        }

        if (text != null && text.startsWith("/start")) {
            waitingForApplication.remove(chatId);
            safeDelete(chatId, lastChannelMsg.get(chatId));
            sendMainMenu(chatId, null);
            return;
        }

        if (waitingForApplication.containsKey(chatId)) {
            if (message.hasText()) {
                processApplication(message);
            } else if (message.hasPhoto() || message.hasVideo() || message.hasSticker()
                    || message.hasVoice() || message.hasDocument() || message.hasAudio()) {
                sendText(chatId,
                        "Пожалуйста, отправь заявку текстом. Или нажми «Отмена», чтобы вернуться в меню.",
                        null, null);
            }
        }
    }

    private void handleLinkCode(long chatId, User user, String code) {
        LinkCodeManager.LinkCode lc = linkCodeManager.consume(code);
        if (lc == null) {
            sendText(chatId, "❌ Код недействителен или истёк. Введи /link в игре заново.", null, null);
            return;
        }
        ProfileManager.Profile profile = profileManager.link(user.getId(), lc.uuid, lc.nick);
        sendText(chatId, "✅ Аккаунт привязан!\n\nНик: " + profile.nick + "\nUUID: " + profile.uuid
                + "\n\nЕсли захочешь перепривязать — снова введи /link в игре и отправь новый код.", null, null);
    }

    private void processApplication(Message message) {
        User user = message.getFrom();
        String username = user.getUserName() != null ? "@" + user.getUserName() : "нет username";
        String appType = waitingForApplication.get(message.getChatId());

        String adminText = "📩 НОВАЯ ЗАЯВКА [" + appType.toUpperCase() + "]!\n\n"
                + "От: " + user.getFirstName() + " (" + username + ")\n"
                + "ID: " + user.getId() + "\n\n"
                + "Текст заявки:\n" + message.getText();

        if (adminId == 0) {
            System.out.println("!!! ADMIN_ID = 0 — заявка не отправлена.");
            sendText(message.getChatId(),
                    "⚠️ Администратор не настроен. Сообщи об этом в чате сервера.",
                    null, null);
            return;
        }

        try {
            SendMessage msg = new SendMessage(String.valueOf(adminId), adminText);
            execute(msg);
            sendText(message.getChatId(), "✅ Заявка отправлена администрации.", null, null);
            waitingForApplication.remove(message.getChatId());
        } catch (TelegramApiException e) {
            System.out.println("!!! ОШИБКА ОТПРАВКИ ТЕКСТОМ: " + e);
            try {
                Path file = Path.of("application.txt");
                Files.writeString(file, adminText, StandardCharsets.UTF_8);

                SendDocument doc = new SendDocument();
                doc.setChatId(String.valueOf(adminId));
                doc.setDocument(new InputFile(file.toFile(), "application.txt"));
                doc.setCaption("📩 Новая заявка (отправлено файлом из-за спецсимволов)");
                execute(doc);

                sendText(message.getChatId(), "✅ Заявка отправлена администрации.", null, null);
                waitingForApplication.remove(message.getChatId());
                Files.deleteIfExists(file);
            } catch (Exception e2) {
                System.out.println("!!! КРИТИЧЕСКАЯ ОШИБКА ОТПРАВКИ ФАЙЛОМ: " + e2);
                sendText(message.getChatId(),
                        "⚠️ Ошибка отправки. Пожалуйста, попробуй отправить заявку еще раз.",
                        null, null);
            }
        }
    }

    private void handleCallback(CallbackQuery call) {
        if (!(call.getMessage() instanceof Message)) {
            answerCallback(call.getId(), null);
            return;
        }
        Message callMessage = (Message) call.getMessage();
        long chatId = callMessage.getChatId();
        safeDelete(chatId, lastChannelMsg.get(chatId));

        String data = call.getData();
        if (data == null) {
            answerCallback(call.getId(), null);
            return;
        }

        if (data.equals("donate")) {
            sendPhoto(chatId, "donate.png", DONATE_TEXT, "HTML", backMarkup("back"));
            safeDelete(chatId, callMessage.getMessageId());
            answerCallback(call.getId(), null);

        } else if (data.equals("start_guide")) {
            sendPhoto(chatId, "rules.png", RULES_TEXT, "HTML", backMarkup("back"));
            safeDelete(chatId, callMessage.getMessageId());
            answerCallback(call.getId(), null);

        } else if (data.equals("apply")) {
            InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
            List<List<InlineKeyboardButton>> rows = new ArrayList<>();
            rows.add(Collections.singletonList(button("Подать жалобу", "app_type_complaint")));
            rows.add(Collections.singletonList(button("Подать заявку на вступление", "app_type_join")));
            rows.add(Collections.singletonList(button("Предложить идею", "app_type_idea")));
            rows.add(Collections.singletonList(button("Предложить добавление в вики", "app_type_wiki")));
            rows.add(Collections.singletonList(button("Отмена", "back")));
            markup.setKeyboard(rows);

            sendPhoto(chatId, "apply.png", APPLY_MENU_TEXT, "HTML", markup);
            safeDelete(chatId, callMessage.getMessageId());
            answerCallback(call.getId(), null);

        } else if (data.startsWith("app_type_")) {
            String key = data.replace("app_type_", "");
            ApplicationType type;
            switch (key) {
                case "complaint": type = applicationTypes.get("apply_complaint"); break;
                case "join":      type = applicationTypes.get("apply_join"); break;
                case "idea":      type = applicationTypes.get("apply_idea"); break;
                case "wiki":      type = applicationTypes.get("apply_wiki"); break;
                default:
                    answerCallback(call.getId(), "Неизвестный тип заявки.");
                    return;
            }
            waitingForApplication.put(chatId, type.title);
            sendText(chatId, type.example, "HTML", backMarkup("back"));
            safeDelete(chatId, callMessage.getMessageId());
            answerCallback(call.getId(), null);

        } else if (data.equals("profile")) {
            ProfileManager.Profile p = profileManager.getByTelegram(chatId);
            if (p == null) {
                sendText(chatId, "Сначала привяжи аккаунт: введи /link в игре и отправь код сюда.",
                        null, backMarkup("back"));
            } else {
                try {
                    PinsReader.PinData pins = pinsReader.read(p.uuid);
                    BufferedImage tgAvatar = fetchTelegramAvatar(chatId);
                    File img = passportGenerator.generate(p.nick, p.uuid, pins, p.linkedAt, tgAvatar);

                    SendPhoto photo = new SendPhoto();
                    photo.setChatId(String.valueOf(chatId));
                    photo.setPhoto(new InputFile(img));
                    photo.setCaption("🪪 Паспорт HZMINE\n\nНик: " + p.nick);

                    InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
                    List<List<InlineKeyboardButton>> rows = new ArrayList<>();
                    rows.add(Collections.singletonList(button("Сменить пин", "pin_menu")));
                    rows.add(Collections.singletonList(button("Назад", "back")));
                    markup.setKeyboard(rows);
                    photo.setReplyMarkup(markup);

                    execute(photo);
                    img.delete();
                } catch (Exception e) {
                    System.out.println("!!! Ошибка генерации паспорта: " + e);
                    e.printStackTrace();
                    sendText(chatId, "⚠️ Не удалось сгенерировать паспорт. Попробуй позже.",
                            null, backMarkup("back"));
                }
                safeDelete(chatId, callMessage.getMessageId());
            }
            answerCallback(call.getId(), null);

        } else if (data.equals("pin_menu")) {
            ProfileManager.Profile p = profileManager.getByTelegram(chatId);
            if (p == null) {
                sendText(chatId, "Сначала привяжи аккаунт: введи /link в игре и отправь код сюда.",
                        null, backMarkup("back"));
                answerCallback(call.getId(), null);
                return;
            }

            PinsReader.PinData pins = pinsReader.read(p.uuid);
            if (pins.unlocked == null || pins.unlocked.isEmpty()) {
                sendText(chatId, "У тебя нет доступных пинов.", null, backMarkup("profile"));
                answerCallback(call.getId(), null);
                return;
            }

            InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
            List<List<InlineKeyboardButton>> rows = new ArrayList<>();
            for (String pin : pins.unlocked) {
                String label = pin.equals(pins.current) ? "✅ " + pin : pin;
                rows.add(Collections.singletonList(button(label, "pin_set_" + pin)));
            }
            rows.add(Collections.singletonList(button("Назад", "profile")));
            markup.setKeyboard(rows);

            sendText(chatId, "Выбери пин:", null, markup);
            safeDelete(chatId, callMessage.getMessageId());
            answerCallback(call.getId(), null);

        } else if (data.startsWith("pin_set_")) {
            String pin = data.substring("pin_set_".length());

            ProfileManager.Profile p = profileManager.getByTelegram(chatId);
            if (p == null) {
                sendText(chatId, "Сначала привяжи аккаунт.", null, backMarkup("back"));
                answerCallback(call.getId(), null);
                return;
            }

            PinsReader.PinData pins = pinsReader.read(p.uuid);
            if (pins.unlocked == null || !pins.unlocked.contains(pin)) {
                sendText(chatId, "Этот пин тебе недоступен.", null, backMarkup("profile"));
                answerCallback(call.getId(), null);
                return;
            }

            final String nick = p.nick;
            final String pinName = pin;
            Bukkit.getScheduler().runTask(
                    Bukkit.getPluginManager().getPlugin("HZMineBot"),
                    () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "pins set " + pinName + " " + nick)
            );

            sendText(chatId, "✅ Пин изменён на: " + pin, null, backMarkup("profile"));
            safeDelete(chatId, callMessage.getMessageId());
            answerCallback(call.getId(), null);

        } else if (data.equals("wiki")) {
            JsonObject wiki = getWiki();
            if (wiki.size() == 0) {
                answerCallback(call.getId(), "Вики пуста или файл поврежден.");
                return;
            }
            InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
            List<List<InlineKeyboardButton>> rows = new ArrayList<>();
            List<String> packs = new ArrayList<>(wiki.keySet());
            for (int i = 0; i < packs.size(); i++) {
                rows.add(Collections.singletonList(button(packs.get(i), "wp_" + i)));
            }
            rows.add(Collections.singletonList(button("Назад", "back")));
            markup.setKeyboard(rows);

            sendPhoto(chatId, "wiki.png", "Выбери датапак/плагин:", null, markup);
            safeDelete(chatId, callMessage.getMessageId());
            answerCallback(call.getId(), null);

        } else if (data.startsWith("wp_")) {
            handleWikiPack(call, data, chatId);

        } else if (data.startsWith("ws_")) {
            handleWikiSub(call, data, chatId);

        } else if (data.startsWith("wi_")) {
            handleWikiItem(call, data, chatId);

        } else if (data.equals("back")) {
            waitingForApplication.remove(chatId);
            sendMainMenu(chatId, callMessage.getMessageId());
            answerCallback(call.getId(), null);

        } else {
            answerCallback(call.getId(), null);
        }
    }

    private BufferedImage fetchTelegramAvatar(long telegramId) {
        try {
            GetUserProfilePhotos req = new GetUserProfilePhotos(telegramId, 0, 1);

            UserProfilePhotos resp = execute(req);
            if (resp == null) return null;

            Integer total = resp.getTotalCount();
            if (total == null || total == 0) return null;

            List<List<PhotoSize>> photos = resp.getPhotos();
            if (photos == null || photos.isEmpty()) return null;

            List<PhotoSize> sizes = photos.get(0);
            if (sizes == null || sizes.isEmpty()) return null;

            PhotoSize best = sizes.get(sizes.size() - 1);
            String fileId = best.getFileId();

            GetFile getFile = new GetFile(fileId);
            org.telegram.telegrambots.meta.api.objects.File tgFile = execute(getFile);
            String filePath = tgFile.getFilePath();

            URL url = new URL("https://api.telegram.org/file/bot" + botToken + "/" + filePath);
            return ImageIO.read(url);
        } catch (Exception e) {
            System.out.println("!!! Не удалось получить аватар Telegram: " + e);
            return null;
        }
    }

    private void handleWikiPack(CallbackQuery call, String data, long chatId) {
        JsonObject wiki = getWiki();
        try {
            int packIdx = Integer.parseInt(data.replace("wp_", ""));
            List<String> packs = new ArrayList<>(wiki.keySet());
            String packName = packs.get(packIdx);
            JsonObject pack = wiki.getAsJsonObject(packName);

            List<String> keys = new ArrayList<>(pack.keySet());
            boolean isSub = !keys.isEmpty() && !isItem(pack.getAsJsonObject(keys.get(0)));

            InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
            List<List<InlineKeyboardButton>> rows = new ArrayList<>();
            String text;

            if (isSub) {
                for (int i = 0; i < keys.size(); i++) {
                    rows.add(Collections.singletonList(button(keys.get(i), "ws_" + packIdx + "_" + i)));
                }
                rows.add(Collections.singletonList(button("Назад", "wiki")));
                text = packName + "\nВыбери раздел:";
            } else {
                for (int i = 0; i < keys.size(); i++) {
                    rows.add(Collections.singletonList(button(keys.get(i), "wi_" + packIdx + "_" + i)));
                }
                rows.add(Collections.singletonList(button("Назад", "wiki")));
                text = packName + "\nВыбери предмет:";
            }
            markup.setKeyboard(rows);

            sendText(chatId, text, null, markup);
            safeDelete(chatId, call.getMessage().getMessageId());
        } catch (Exception e) {
            System.out.println("!!! ОШИБКА WP CALLBACK " + data + ": " + e);
            answerCallback(call.getId(), "Ошибка вики.");
            return;
        }
        answerCallback(call.getId(), null);
    }

    private void handleWikiSub(CallbackQuery call, String data, long chatId) {
        JsonObject wiki = getWiki();
        try {
            String[] parts = data.split("_");
            int packIdx = Integer.parseInt(parts[1]);
            int subIdx  = Integer.parseInt(parts[2]);

            List<String> packs = new ArrayList<>(wiki.keySet());
            String packName = packs.get(packIdx);
            JsonObject pack = wiki.getAsJsonObject(packName);

            List<String> subs = new ArrayList<>(pack.keySet());
            String subName = subs.get(subIdx);
            JsonObject sub = pack.getAsJsonObject(subName);

            for (String k : sub.keySet()) {
                if (!isItem(sub.getAsJsonObject(k))) {
                    answerCallback(call.getId(), "Ошибка структуры вики.");
                    return;
                }
            }

            InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
            List<List<InlineKeyboardButton>> rows = new ArrayList<>();
            List<String> items = new ArrayList<>(sub.keySet());
            for (int i = 0; i < items.size(); i++) {
                rows.add(Collections.singletonList(
                        button(items.get(i), "wi_" + packIdx + "_" + subIdx + "_" + i)));
            }
            rows.add(Collections.singletonList(button("Назад", "wp_" + packIdx)));
            markup.setKeyboard(rows);

            sendText(chatId, packName + " | " + subName + "\nВыбери предмет:", null, markup);
            safeDelete(chatId, call.getMessage().getMessageId());
        } catch (Exception e) {
            System.out.println("!!! ОШИБКА WS CALLBACK " + data + ": " + e);
            answerCallback(call.getId(), "Ошибка вики.");
            return;
        }
        answerCallback(call.getId(), null);
    }

    private void handleWikiItem(CallbackQuery call, String data, long chatId) {
        JsonObject wiki = getWiki();
        try {
            String[] parts = data.split("_");
            int packIdx, subIdx = -1, itemIdx;
            String packName, subName = null, itemName;
            JsonObject item;
            String back;
            String title;

            if (parts.length == 3) {
                packIdx = Integer.parseInt(parts[1]);
                itemIdx = Integer.parseInt(parts[2]);

                List<String> packs = new ArrayList<>(wiki.keySet());
                packName = packs.get(packIdx);
                JsonObject pack = wiki.getAsJsonObject(packName);

                List<String> items = new ArrayList<>(pack.keySet());
                itemName = items.get(itemIdx);
                item = pack.getAsJsonObject(itemName);
                back = "wp_" + packIdx;
                title = packName + " | " + itemName;

            } else if (parts.length == 4) {
                packIdx = Integer.parseInt(parts[1]);
                subIdx  = Integer.parseInt(parts[2]);
                itemIdx = Integer.parseInt(parts[3]);

                List<String> packs = new ArrayList<>(wiki.keySet());
                packName = packs.get(packIdx);
                JsonObject pack = wiki.getAsJsonObject(packName);

                List<String> subs = new ArrayList<>(pack.keySet());
                subName = subs.get(subIdx);
                JsonObject sub = pack.getAsJsonObject(subName);

                List<String> items = new ArrayList<>(sub.keySet());
                itemName = items.get(itemIdx);
                item = sub.getAsJsonObject(itemName);
                back = "ws_" + packIdx + "_" + subIdx;
                title = packName + " | " + subName + " | " + itemName;

            } else {
                answerCallback(call.getId(), "Ошибка вики.");
                return;
            }

            if (!isItem(item)) {
                answerCallback(call.getId(), "Это не предмет.");
                return;
            }

            String desc  = item.has("desc")  ? item.get("desc").getAsString()  : "-";
            String craft = item.has("craft") ? item.get("craft").getAsString() : "-";
            String text = title + "\n\nОписание:\n" + desc + "\n\nКрафт:\n" + craft;

            InlineKeyboardMarkup markup = backMarkup(back);

            String imageName = item.has("image") ? item.get("image").getAsString() : "";
            if (!imageName.isEmpty()) {
                sendPhoto(chatId, imageName, text, null, markup);
            } else {
                sendText(chatId, text, null, markup);
            }

            safeDelete(chatId, call.getMessage().getMessageId());
        } catch (Exception e) {
            System.out.println("!!! ОШИБКА WI CALLBACK " + data + ": " + e);
            answerCallback(call.getId(), "Ошибка вики. Попробуй ещё раз.");
            return;
        }
        answerCallback(call.getId(), null);
    }

    private JsonObject getWiki() {
        File wikiFile = new File(dataFolder, "wiki.json");
        try (FileReader reader = new FileReader(wikiFile, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (Exception e) {
            System.out.println("!!! ОШИБКА ЧТЕНИЯ WIKI.JSON: " + e);
            return new JsonObject();
        }
    }

    private boolean isItem(JsonObject obj) {
        return obj != null && (obj.has("desc") || obj.has("craft"));
    }

    private void sendMainMenu(long chatId, Integer deleteMsgId) {
        String photoName = "hello.png";
        File photoFile = new File(new File(dataFolder, "images"), photoName);
        if (photoFile.exists()) {
            SendPhoto photo = new SendPhoto();
            photo.setChatId(String.valueOf(chatId));
            photo.setPhoto(new InputFile(photoFile));
            photo.setCaption(WELCOME_TEXT);
            photo.setReplyMarkup(mainMenuMarkup());
            try {
                execute(photo);
            } catch (TelegramApiException e) {
                System.out.println("!!! sendMainMenu photo error: " + e);
                sendText(chatId, WELCOME_TEXT, null, mainMenuMarkup());
            }
        } else {
            sendText(chatId, WELCOME_TEXT, null, mainMenuMarkup());
        }

        SendMessage channelMsg = new SendMessage();
        channelMsg.setChatId(String.valueOf(chatId));
        channelMsg.setText(CHANNEL_TEXT);
        channelMsg.setParseMode("Markdown");
        try {
            Message sent = execute(channelMsg);
            lastChannelMsg.put(chatId, sent.getMessageId());
        } catch (TelegramApiException e) {
            System.out.println("!!! sendMainMenu channel error: " + e);
        }

        if (deleteMsgId != null) {
            safeDelete(chatId, deleteMsgId);
        }
    }

    private InlineKeyboardMarkup mainMenuMarkup() {
        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(Collections.singletonList(button("Профиль", "profile")));
        rows.add(Collections.singletonList(button("Создать обращение", "apply")));
        rows.add(Collections.singletonList(button("С чего начать?", "start_guide")));
        rows.add(Collections.singletonList(button("Вики", "wiki")));
        rows.add(Collections.singletonList(button("HZMINE+", "donate")));
        markup.setKeyboard(rows);
        return markup;
    }

    private InlineKeyboardMarkup backMarkup(String backData) {
        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        markup.setKeyboard(Collections.singletonList(
                Collections.singletonList(button("Назад", backData))));
        return markup;
    }

    private InlineKeyboardButton button(String text, String data) {
        InlineKeyboardButton b = new InlineKeyboardButton();
        b.setText(text);
        b.setCallbackData(data);
        return b;
    }

    private void sendText(long chatId, String text, String parseMode, InlineKeyboardMarkup markup) {
        SendMessage msg = new SendMessage();
        msg.setChatId(String.valueOf(chatId));
        msg.setText(text);
        if (parseMode != null) msg.setParseMode(parseMode);
        if (markup != null) msg.setReplyMarkup(markup);
        try {
            execute(msg);
        } catch (TelegramApiException e) {
            System.out.println("!!! sendText error: " + e);
        }
    }

    private void sendPhoto(long chatId, String imageName, String caption,
                           String parseMode, InlineKeyboardMarkup markup) {
        File file = new File(new File(dataFolder, "images"), imageName);
        if (!file.exists()) {
            sendText(chatId, caption, parseMode, markup);
            return;
        }
        SendPhoto photo = new SendPhoto();
        photo.setChatId(String.valueOf(chatId));
        photo.setPhoto(new InputFile(file));
        if (caption != null) photo.setCaption(caption);
        if (parseMode != null) photo.setParseMode(parseMode);
        if (markup != null) photo.setReplyMarkup(markup);
        try {
            execute(photo);
        } catch (TelegramApiException e) {
            System.out.println("!!! sendPhoto error: " + e);
            sendText(chatId, caption, parseMode, markup);
        }
    }

    private void safeDelete(long chatId, Integer messageId) {
        if (messageId == null) return;
        try {
            execute(new DeleteMessage(String.valueOf(chatId), messageId));
        } catch (TelegramApiException e) {
            // ignore
        }
    }

    private void answerCallback(String id, String text) {
        try {
            AnswerCallbackQuery q = new AnswerCallbackQuery(id);
            if (text != null) q.setText(text);
            execute(q);
        } catch (TelegramApiException e) {
            // ignore
        }
    }

    private static class ApplicationType {
        final String title;
        final String example;

        ApplicationType(String title, String example) {
            this.title = title;
            this.example = example;
        }
    }
}
