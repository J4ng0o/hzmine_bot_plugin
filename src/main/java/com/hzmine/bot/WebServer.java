package com.hzmine.bot;

import com.google.gson.Gson;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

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

        server.createContext("/api/profile", ex -> {
            try {
                String initData = ex.getRequestHeaders().getFirst("Authorization");
                String tgId = verify(initData);
                if (tgId == null) { send(ex, 403, "{\"error\":\"forbidden\"}"); return; }
                ProfileManager.Profile p = pm.getProfile(tgId);
                if (p == null) { send(ex, 404, "{\"error\":\"not linked\"}"); return; }

                List<String> pins = pm.getUnlockedPins(p.uuid);
                Map<String, Object> response = new HashMap<>();
                response.put("nick", p.nick);
                response.put("uuid", p.uuid);
                response.put("pins", pins);
                send(ex, 200, gson.toJson(response));
            } catch (Exception e) { send(ex, 500, "{\"error\":\"internal\"}"); }
        });

        server.createContext("/api/setpin", ex -> {
            try {
                String initData = ex.getRequestHeaders().getFirst("Authorization");
                String tgId = verify(initData);
                if (tgId == null) { send(ex, 403, "{\"error\":\"forbidden\"}"); return; }
                ProfileManager.Profile p = pm.getProfile(tgId);
                if (p == null) { send(ex, 404, "{\"error\":\"not linked\"}"); return; }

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
    }

    public static void stop() { if (server != null) server.stop(0); }

    private static void send(HttpExchange ex, int code, String body) throws java.io.IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
        ex.getResponseHeaders().add("Access-Control-Allow-Headers", "Authorization, Content-Type");
        ex.getResponseHeaders().add("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        ex.sendResponseHeaders(code, b.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(b); }
    }

    private static String verify(String initData) {
        // Упрощённая проверка: в продакшене нужна HMAC-проверка
        if (initData == null || initData.isBlank()) return null;
        try {
            String decoded = java.net.URLDecoder.decode(initData, StandardCharsets.UTF_8);
            int i = decoded.indexOf("\"id\":");
            if (i < 0) return null;
            int start = i + 5;
            int end = start;
            while (end < decoded.length() && Character.isDigit(decoded.charAt(end))) end++;
            return decoded.substring(start, end);
        } catch (Exception e) { return null; }
    }

    private static class PinRequest { String pinId; }
}
