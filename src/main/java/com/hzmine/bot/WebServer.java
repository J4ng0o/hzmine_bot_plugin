package com.hzmine.bot;

import com.google.gson.Gson;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class WebServer {
    private static HttpServer server;
    private static final Gson gson = new Gson();
    private static File dataFolder;

    public static void start(int port, ProfileManager pm, String botToken, JavaPlugin plugin) throws Exception {
        dataFolder = plugin.getDataFolder();
        server = HttpServer.create(new InetSocketAddress(port), 0);

        // --- Статика: index.html и другие файлы из папки webapp на диске ---
        server.createContext("/", ex -> {
            String path = ex.getRequestURI().getPath();
            if (path.equals("/") || path.equals("/index.html")) {
                if (!serveFile(ex, new File(dataFolder, "webapp/index.html"), "text/html")) {
                    send(ex, 404, "index.html not found on disk");
                }
            } else {
                File file = new File(dataFolder, "webapp" + path);
                String mime = guessMime(path);
                if (!serveFile(ex, file, mime)) {
                    send(ex, 404, "Not found: " + path);
                }
            }
        });

        // --- API профиля ---
        server.createContext("/api/profile", ex -> {
            try {
                String token = getQueryParam(ex.getRequestURI().getQuery(), "token");
                ProfileManager.Profile p = pm.getProfileByToken(token);
                if (p == null) { send(ex, 403, "{\"error\":\"forbidden\"}"); return; }

                List<String> pins = pm.getUnlockedPins(p.uuid);
                Map<String, Object> response = new HashMap<>();
                response.put("nick", p.nick);
                response.put("uuid", p.uuid);
                response.put("pins", pins);
                send(ex, 200, gson.toJson(response));
            } catch (Exception e) { send(ex, 500, "{\"error\":\"internal\"}"); }
        });

        // --- API выбора пина ---
        server.createContext("/api/setpin", ex -> {
            try {
                String token = getQueryParam(ex.getRequestURI().getQuery(), "token");
                ProfileManager.Profile p = pm.getProfileByToken(token);
                if (p == null) { send(ex, 403, "{\"error\":\"forbidden\"}"); return; }

                String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                PinRequest req = gson.fromJson(body, PinRequest.class);
                if (req == null || req.pinId == null) { send(ex, 400, "{\"error\":\"bad request\"}"); return; }

                Bukkit.getScheduler().runTask(plugin, () ->
                        Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                                "pins set " + req.pinId + " " + p.nick));

                send(ex, 200, "{\"ok\":true}");
            } catch (Exception e) { send(ex, 500, "{\"error\":\"internal\"}"); }
        });

        server.start();
        plugin.getLogger().info("WebServer started on port " + port);
    }

    public static void stop() { if (server != null) server.stop(0); }

    private static String getQueryParam(String query, String key) {
        if (query == null) return null;
        for (String param : query.split("&")) {
            String[] pair = param.split("=");
            if (pair.length == 2 && pair[0].equals(key)) {
                return java.net.URLDecoder.decode(pair[1], StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    private static boolean serveFile(HttpExchange ex, File file, String contentType) {
        if (!file.exists() || !file.isFile()) {
            return false;
        }
        try {
            byte[] bytes = Files.readAllBytes(file.toPath());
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

    private static class PinRequest { String pinId; }
}
