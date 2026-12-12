package com.hzmine.bot;

import com.google.gson.Gson;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class WebServer {
    private static HttpServer server;
    private static final Gson gson = new Gson();

    public static void start(int port, ProfileManager pm, String botToken, JavaPlugin plugin) throws Exception {
        server = HttpServer.create(new InetSocketAddress(port), 0);

        // --- Статика: index.html и другие файлы из resources/webapp ---
        server.createContext("/", ex -> {
            String path = ex.getRequestURI().getPath();
            if (path.equals("/") || path.equals("/index.html")) {
                serveResource(ex, "/webapp/index.html", "text/html");
            } else {
                String resourcePath = "/webapp" + path;
                String mime = guessMime(path);
                if (!serveResource(ex, resourcePath, mime)) {
                    send(ex, 404, "Not found");
                }
            }
        });

        // --- API профиля (GET, tg_id в query) ---
        server.createContext("/api/profile", ex -> {
            try {
                String query = ex.getRequestURI().getQuery();
                String tgId = getParam(query, "tg_id");
                if (tgId == null || tgId.isBlank()) {
                    send(ex, 400, "{\"error\":\"missing tg_id\"}");
                    return;
                }

                ProfileManager.Profile p = pm.getProfile(tgId);
                if (p == null) {
                    send(ex, 404, "{\"error\":\"not linked\"}");
                    return;
                }

                List<String> pins = pm.getUnlockedPins(p.uuid);
                Map<String, Object> response = new HashMap<>();
                response.put("nick", p.nick);
                response.put("uuid", p.uuid);
                response.put("pins", pins);
                send(ex, 200, gson.toJson(response));
            } catch (Exception e) {
                send(ex, 500, "{\"error\":\"internal\"}");
            }
        });

        // --- API выбора пина (POST, tg_id в теле JSON) ---
        server.createContext("/api/setpin", ex -> {
            try {
                String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                PinRequest req = gson.fromJson(body, PinRequest.class);
                if (req == null || req.tg_id == null || req.pinId == null) {
                    send(ex, 400, "{\"error\":\"bad request\"}");
                    return;
                }

                ProfileManager.Profile p = pm.getProfile(req.tg_id);
                if (p == null) {
                    send(ex, 404, "{\"error\":\"not linked\"}");
                    return;
                }

                Bukkit.getScheduler().runTask(plugin, () ->
                        Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                                "pins set " + req.pinId + " " + p.nick));

                send(ex, 200, "{\"ok\":true}");
            } catch (Exception e) {
                send(ex, 500, "{\"error\":\"internal\"}");
            }
        });

        server.start();
    }

    public static void stop() { if (server != null) server.stop(0); }

    private static boolean serveResource(HttpExchange ex, String resourcePath, String contentType) {
        try (InputStream is = WebServer.class.getResourceAsStream(resourcePath)) {
            if (is == null) return false;
            byte[] bytes = is.readAllBytes();
            ex.getResponseHeaders().add("Content-Type", contentType + "; charset=UTF-8");
            ex.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
            ex.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static String guessMime(String path) {
        if (path.endsWith(".html")) return "text/html";
        if (path.endsWith(".css"))  return "text/css";
        if (path.endsWith(".js"))   return "application/javascript";
        if (path.endsWith(".png"))  return "image/png";
        if (path.endsWith(".jpg"))  return "image/jpeg";
        if (path.endsWith(".ttf"))  return "font/ttf";
        return "application/octet-stream";
    }

    private static void send(HttpExchange ex, int code, String body) throws java.io.IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
        ex.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type");
        ex.getResponseHeaders().add("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        ex.sendResponseHeaders(code, b.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(b); }
    }

    // Извлечение параметра из query-строки
    private static String getParam(String query, String key) {
        if (query == null) return null;
        for (String pair : query.split("&")) {
            String[] kv = pair.split("=", 2);
            if (kv.length == 2 && kv[0].equals(key)) {
                return java.net.URLDecoder.decode(kv[1], StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    private static class PinRequest {
        String tg_id;
        String pinId;
    }
}
