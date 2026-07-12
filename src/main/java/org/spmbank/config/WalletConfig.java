package org.spmbank.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class WalletConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Pattern STRING_FIELD = Pattern.compile("\"%s\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern INT_FIELD = Pattern.compile("\"%s\"\\s*:\\s*(-?\\d+)");
    private static final String ENCRYPTED_CARD_TOKEN_FIELD = "encryptedCardToken";
    private static final String LEGACY_CARD_TOKEN_FIELD = "cardToken";
    private static final String TOKEN_PREFIX = "v1:";
    private static final int AES_KEY_BYTES = 32;
    private static final int GCM_IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    public String cardId = "";
    private String cardToken = "";
    private String preservedEncryptedCardToken = "";
    private boolean cardTokenChanged;
    public int cachedBalance = -621;
    public int overlayOffsetX = 0;
    public int overlayOffsetY = 8;
    public int inventoryOverlayOffsetX = 0;
    public int inventoryOverlayOffsetY = 8;
    public int containerOverlayOffsetX = 0;
    public int containerOverlayOffsetY = 8;
    public int creativeOverlayOffsetX = 0;
    public int creativeOverlayOffsetY = 36;
    public int overlayScalePercent = 100;
    public boolean inventoryCounterEnabled = true;
    public boolean containerCounterEnabled = true;
    public boolean creativeCounterEnabled = true;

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
        String encryptedCardToken;
        try {
            encryptedCardToken = encryptedCardTokenForSave();
        } catch (RuntimeException e) {
            return;
        }

        JsonObject root = new JsonObject();
        root.addProperty("cardId", cardId);
        root.addProperty(ENCRYPTED_CARD_TOKEN_FIELD, encryptedCardToken);
        root.addProperty("cachedBalance", cachedBalance);
        root.addProperty("overlayOffsetX", overlayOffsetX);
        root.addProperty("overlayOffsetY", overlayOffsetY);
        root.addProperty("inventoryOverlayOffsetX", inventoryOverlayOffsetX);
        root.addProperty("inventoryOverlayOffsetY", inventoryOverlayOffsetY);
        root.addProperty("containerOverlayOffsetX", containerOverlayOffsetX);
        root.addProperty("containerOverlayOffsetY", containerOverlayOffsetY);
        root.addProperty("creativeOverlayOffsetX", creativeOverlayOffsetX);
        root.addProperty("creativeOverlayOffsetY", creativeOverlayOffsetY);
        root.addProperty("overlayScalePercent", overlayScalePercent);
        root.addProperty("inventoryCounterEnabled", inventoryCounterEnabled);
        root.addProperty("containerCounterEnabled", containerCounterEnabled);
        root.addProperty("creativeCounterEnabled", creativeCounterEnabled);

        try {
            Files.createDirectories(getJsonPath().getParent());
            Files.writeString(getJsonPath(), GSON.toJson(root), StandardCharsets.UTF_8);
            preservedEncryptedCardToken = encryptedCardToken;
            cardTokenChanged = false;
        } catch (IOException ignored) {
        }
    }

    public boolean hasCredentials() {
        return !cardId.isBlank() && !cardToken.isBlank();
    }

    public String getCardToken() {
        return cardToken;
    }

    public void setCardToken(String cardToken) {
        this.cardToken = cardToken == null ? "" : cardToken;
        this.preservedEncryptedCardToken = "";
        this.cardTokenChanged = true;
    }

    public void setCredentials(String cardId, String cardToken) {
        this.cardId = cardId == null ? "" : cardId;
        setCardToken(cardToken);
    }

    private static WalletConfig fromJson(JsonObject root) {
        WalletConfig config = new WalletConfig();
        if (root.has("cardId")) config.cardId = root.get("cardId").getAsString();
        if (root.has(ENCRYPTED_CARD_TOKEN_FIELD)) {
            config.preservedEncryptedCardToken = root.get(ENCRYPTED_CARD_TOKEN_FIELD).getAsString();
            config.cardToken = decryptCardToken(config.preservedEncryptedCardToken);
        } else if (root.has(LEGACY_CARD_TOKEN_FIELD)) {
            config.cardToken = root.get(LEGACY_CARD_TOKEN_FIELD).getAsString();
        }
        if (root.has("cachedBalance")) config.cachedBalance = root.get("cachedBalance").getAsInt();
        if (root.has("overlayOffsetX")) config.overlayOffsetX = root.get("overlayOffsetX").getAsInt();
        if (root.has("overlayOffsetY")) config.overlayOffsetY = root.get("overlayOffsetY").getAsInt();
        config.inventoryOverlayOffsetX = readJsonInt(root, "inventoryOverlayOffsetX", config.overlayOffsetX);
        config.inventoryOverlayOffsetY = readJsonInt(root, "inventoryOverlayOffsetY", config.overlayOffsetY);
        config.containerOverlayOffsetX = readJsonInt(root, "containerOverlayOffsetX", config.overlayOffsetX);
        config.containerOverlayOffsetY = readJsonInt(root, "containerOverlayOffsetY", config.overlayOffsetY);
        config.creativeOverlayOffsetX = readJsonInt(root, "creativeOverlayOffsetX", config.overlayOffsetX);
        config.creativeOverlayOffsetY = readJsonInt(root, "creativeOverlayOffsetY", 36);
        if (root.has("overlayScalePercent")) config.overlayScalePercent = clampScale(root.get("overlayScalePercent").getAsInt());
        if (root.has("inventoryCounterEnabled")) config.inventoryCounterEnabled = root.get("inventoryCounterEnabled").getAsBoolean();
        if (root.has("containerCounterEnabled")) config.containerCounterEnabled = root.get("containerCounterEnabled").getAsBoolean();
        if (root.has("creativeCounterEnabled")) config.creativeCounterEnabled = root.get("creativeCounterEnabled").getAsBoolean();
        return config;
    }

    private static WalletConfig fromLooseJson(String content) {
        WalletConfig config = new WalletConfig();
        config.cardId = readString(content, "cardId");
        String encryptedCardToken = readString(content, ENCRYPTED_CARD_TOKEN_FIELD);
        if (encryptedCardToken.isBlank()) {
            config.cardToken = readString(content, LEGACY_CARD_TOKEN_FIELD);
        } else {
            config.preservedEncryptedCardToken = encryptedCardToken;
            config.cardToken = decryptCardToken(encryptedCardToken);
        }
        config.cachedBalance = readInt(content, "cachedBalance", config.cachedBalance);
        config.overlayOffsetX = readInt(content, "overlayOffsetX", config.overlayOffsetX);
        config.overlayOffsetY = readInt(content, "overlayOffsetY", config.overlayOffsetY);
        config.inventoryOverlayOffsetX = readInt(content, "inventoryOverlayOffsetX", config.overlayOffsetX);
        config.inventoryOverlayOffsetY = readInt(content, "inventoryOverlayOffsetY", config.overlayOffsetY);
        config.containerOverlayOffsetX = readInt(content, "containerOverlayOffsetX", config.overlayOffsetX);
        config.containerOverlayOffsetY = readInt(content, "containerOverlayOffsetY", config.overlayOffsetY);
        config.creativeOverlayOffsetX = readInt(content, "creativeOverlayOffsetX", config.overlayOffsetX);
        config.creativeOverlayOffsetY = readInt(content, "creativeOverlayOffsetY", 36);
        config.overlayScalePercent = clampScale(readInt(content, "overlayScalePercent", config.overlayScalePercent));
        config.inventoryCounterEnabled = readBoolean(content, "inventoryCounterEnabled", config.inventoryCounterEnabled);
        config.containerCounterEnabled = readBoolean(content, "containerCounterEnabled", config.containerCounterEnabled);
        config.creativeCounterEnabled = readBoolean(content, "creativeCounterEnabled", config.creativeCounterEnabled);
        return config;
    }

    public static int clampScale(int value) {
        return Math.max(50, Math.min(200, value));
    }

    private static String readString(String content, String field) {
        Matcher matcher = Pattern.compile(STRING_FIELD.pattern().formatted(Pattern.quote(field))).matcher(content);
        return matcher.find() ? matcher.group(1) : "";
    }

    private static int readInt(String content, String field, int fallback) {
        Matcher matcher = Pattern.compile(INT_FIELD.pattern().formatted(Pattern.quote(field))).matcher(content);
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : fallback;
    }

    private static boolean readBoolean(String content, String field, boolean fallback) {
        Matcher matcher = Pattern.compile("\"%s\"\\s*:\\s*(true|false)".formatted(Pattern.quote(field))).matcher(content);
        return matcher.find() ? Boolean.parseBoolean(matcher.group(1)) : fallback;
    }

    private static int readJsonInt(JsonObject root, String field, int fallback) {
        return root.has(field) ? root.get(field).getAsInt() : fallback;
    }

    private String encryptedCardTokenForSave() {
        if (cardToken.isBlank()) {
            return cardTokenChanged ? "" : preservedEncryptedCardToken;
        }

        return encryptCardToken(cardToken);
    }

    private static String encryptCardToken(String cardToken) {
        if (cardToken == null || cardToken.isBlank()) {
            return "";
        }

        try {
            byte[] iv = new byte[GCM_IV_BYTES];
            SECURE_RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, encryptionKey(), new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(cardToken.getBytes(StandardCharsets.UTF_8));
            byte[] payload = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, payload, 0, iv.length);
            System.arraycopy(encrypted, 0, payload, iv.length, encrypted.length);
            return TOKEN_PREFIX + Base64.getEncoder().encodeToString(payload);
        } catch (GeneralSecurityException | RuntimeException e) {
            throw new IllegalStateException("SPmBank cannot encrypt card token", e);
        }
    }

    private static String decryptCardToken(String encryptedCardToken) {
        if (encryptedCardToken == null || encryptedCardToken.isBlank()) {
            return "";
        }

        try {
            String encoded = encryptedCardToken.startsWith(TOKEN_PREFIX)
                    ? encryptedCardToken.substring(TOKEN_PREFIX.length())
                    : encryptedCardToken;
            byte[] payload = Base64.getDecoder().decode(encoded);
            if (payload.length <= GCM_IV_BYTES) {
                return "";
            }

            byte[] iv = Arrays.copyOfRange(payload, 0, GCM_IV_BYTES);
            byte[] encrypted = Arrays.copyOfRange(payload, GCM_IV_BYTES, payload.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, encryptionKey(), new GCMParameterSpec(GCM_TAG_BITS, iv));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | RuntimeException e) {
            return "";
        }
    }

    private static SecretKeySpec encryptionKey() {
        return new SecretKeySpec(loadOrCreateKey(), "AES");
    }

    private static byte[] loadOrCreateKey() {
        try {
            Preferences preferences = Preferences.userRoot().node("org/spmbank/security");
            String encoded = preferences.get("tokenEncryptionKey", "");
            byte[] existingKey = decodeKey(encoded);
            if (existingKey != null) {
                return existingKey;
            }

            byte[] key = newRandomKey();
            preferences.put("tokenEncryptionKey", Base64.getEncoder().encodeToString(key));
            preferences.flush();
            return key;
        } catch (BackingStoreException | RuntimeException e) {
            return loadOrCreateFallbackKey();
        }
    }

    private static byte[] loadOrCreateFallbackKey() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("spmbank.key");
        try {
            if (Files.exists(path)) {
                byte[] existingKey = decodeKey(Files.readString(path, StandardCharsets.UTF_8).trim());
                if (existingKey != null) {
                    return existingKey;
                }
            }

            byte[] key = newRandomKey();
            Files.createDirectories(path.getParent());
            Files.writeString(path, Base64.getEncoder().encodeToString(key), StandardCharsets.UTF_8);
            return key;
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("SPmBank cannot create token encryption key", e);
        }
    }

    private static byte[] decodeKey(String encoded) {
        if (encoded == null || encoded.isBlank()) {
            return null;
        }

        try {
            byte[] key = Base64.getDecoder().decode(encoded);
            return key.length == AES_KEY_BYTES ? key : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static byte[] newRandomKey() {
        byte[] key = new byte[AES_KEY_BYTES];
        SECURE_RANDOM.nextBytes(key);
        return key;
    }

    private static Path getJsonPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("spmbank.json");
    }

    private static Path getJson5Path() {
        Path configDir = FabricLoader.getInstance().getConfigDir();
        Path newJson5 = configDir.resolve("spmbank.json5");
        if (Files.exists(newJson5)) return newJson5;
        Path oldJson = configDir.resolve("spwallet.json");
        if (Files.exists(oldJson)) return oldJson;
        return configDir.resolve("spwallet.json5");
    }
}
