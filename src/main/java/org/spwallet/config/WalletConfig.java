package org.spwallet.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class WalletConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Pattern STRING_FIELD = Pattern.compile("\"%s\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern INT_FIELD = Pattern.compile("\"%s\"\\s*:\\s*(-?\\d+)");

    public String cardId = "";
    public String cardToken = "";
    public int cachedBalance = -621;

    private WalletConfig() {
    }

    public static WalletConfig load() {
        Path jsonPath = getJsonPath();
        Path json5Path = getJson5Path();
        Path path = Files.exists(jsonPath) ? jsonPath : json5Path;

        if (!Files.exists(path)) {
            WalletConfig config = new WalletConfig();
            config.save();
            return config;
        }

        try {
            String content = Files.readString(path, StandardCharsets.UTF_8);
            try {
                JsonObject root = JsonParser.parseString(content).getAsJsonObject();
                return fromJson(root);
            } catch (RuntimeException ignored) {
                return fromLooseJson(content);
            }
        } catch (IOException e) {
            return new WalletConfig();
        }
    }

    public void save() {
        JsonObject root = new JsonObject();
        root.addProperty("cardId", cardId);
        root.addProperty("cardToken", cardToken);
        root.addProperty("cachedBalance", cachedBalance);

        try {
            Files.createDirectories(getJsonPath().getParent());
            Files.writeString(getJsonPath(), GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    public boolean hasCredentials() {
        return !cardId.isBlank() && !cardToken.isBlank();
    }

    private static WalletConfig fromJson(JsonObject root) {
        WalletConfig config = new WalletConfig();
        if (root.has("cardId")) config.cardId = root.get("cardId").getAsString();
        if (root.has("cardToken")) config.cardToken = root.get("cardToken").getAsString();
        if (root.has("cachedBalance")) config.cachedBalance = root.get("cachedBalance").getAsInt();
        return config;
    }

    private static WalletConfig fromLooseJson(String content) {
        WalletConfig config = new WalletConfig();
        config.cardId = readString(content, "cardId");
        config.cardToken = readString(content, "cardToken");
        config.cachedBalance = readInt(content, "cachedBalance", config.cachedBalance);
        return config;
    }

    private static String readString(String content, String field) {
        Matcher matcher = Pattern.compile(STRING_FIELD.pattern().formatted(Pattern.quote(field))).matcher(content);
        return matcher.find() ? matcher.group(1) : "";
    }

    private static int readInt(String content, String field, int fallback) {
        Matcher matcher = Pattern.compile(INT_FIELD.pattern().formatted(Pattern.quote(field))).matcher(content);
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : fallback;
    }

    private static Path getJsonPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("spwallet.json");
    }

    private static Path getJson5Path() {
        return FabricLoader.getInstance().getConfigDir().resolve("spwallet.json5");
    }
}
