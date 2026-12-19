package com.hzmine.bot;

import java.security.SecureRandom;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class LinkCodeManager {

    public static class LinkCode {
        public final String uuid;
        public final String nick;
        public final long expiresAt;

        public LinkCode(String uuid, String nick, long expiresAt) {
            this.uuid = uuid;
            this.nick = nick;
            this.expiresAt = expiresAt;
        }

        public boolean isExpired() {
            return System.currentTimeMillis() > expiresAt;
        }
    }

    private static final long TTL_MS = 5 * 60 * 1000L; // 5 минут
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final SecureRandom random = new SecureRandom();
    private final Map<String, LinkCode> codes = new ConcurrentHashMap<>();

    public String generate(String uuid, String nick) {
        cleanup();
        String code;
        do {
            code = "HZ-" + randomPart(6);
        } while (codes.containsKey(code));
        codes.put(code, new LinkCode(uuid, nick, System.currentTimeMillis() + TTL_MS));
        return code;
    }

    public LinkCode consume(String code) {
        cleanup();
        LinkCode lc = codes.remove(code.toUpperCase());
        if (lc == null || lc.isExpired()) return null;
        return lc;
    }

    private void cleanup() {
        codes.entrySet().removeIf(e -> e.getValue().isExpired());
    }

    private String randomPart(int len) {
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) {
            sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
