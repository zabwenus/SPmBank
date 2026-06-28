package org.spwallet.spapi;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import org.spwallet.config.WalletConfig;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.concurrent.CompletableFuture;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

public final class OnlineWallet {
    private static final Gson GSON = new Gson();
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private static final URI CARD_URI = URI.create("https://spworlds.ru/api/public/card");
    private static final URI TRANSACTIONS_URI = URI.create("https://spworlds.ru/api/public/transactions");

    private OnlineWallet() {
    }

    public static void initCommand() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(literal("spwallet")
                .then(literal("balance")
                        .then(literal("get")
                                .executes(context -> {
                                    runBalanceFromConfig();
                                    return 1;
                                })
                                .then(argument("card id", StringArgumentType.string())
                                        .then(argument("card token", StringArgumentType.greedyString())
                                                .executes(context -> {
                                                    String cardId = StringArgumentType.getString(context, "card id");
                                                    String cardToken = StringArgumentType.getString(context, "card token");
                                                    runBalance(cardId, cardToken, false);
                                                    return 1;
                                                })))))
                .then(literal("config")
                        .then(literal("set")
                                .then(argument("card id", StringArgumentType.string())
                                        .then(argument("card token", StringArgumentType.greedyString())
                                                .executes(context -> {
                                                    WalletConfig config = WalletConfig.load();
                                                    config.cardId = StringArgumentType.getString(context, "card id");
                                                    config.cardToken = StringArgumentType.getString(context, "card token");
                                                    config.save();
                                                    sendMessage("SPwallet config saved.");
                                                    return 1;
                                                }))))
                        .then(literal("show")
                                .executes(context -> {
                                    WalletConfig config = WalletConfig.load();
                                    if (config.hasCredentials()) {
                                        sendMessage("SPwallet config: card id " + config.cardId + ", token is set.");
                                    } else {
                                        sendMessage("SPwallet config has no card id/token. Use /spwallet config set <card id> <card token>.");
                                    }
                                    return 1;
                                })))
                .then(literal("trans")
                        .then(argument("receiver card number", StringArgumentType.string())
                                .then(argument("amount", IntegerArgumentType.integer(1))
                                        .executes(context -> {
                                            String receiver = StringArgumentType.getString(context, "receiver card number");
                                            int amount = IntegerArgumentType.getInteger(context, "amount");
                                            runTransfer(receiver, amount, null);
                                            return 1;
                                        })
                                        .then(argument("comment", StringArgumentType.greedyString())
                                                .executes(context -> {
                                                    String receiver = StringArgumentType.getString(context, "receiver card number");
                                                    int amount = IntegerArgumentType.getInteger(context, "amount");
                                                    String comment = StringArgumentType.getString(context, "comment");
                                                    runTransfer(receiver, amount, comment);
                                                    return 1;
                                                })))))));
    }

    private static void runBalanceFromConfig() {
        WalletConfig config = WalletConfig.load();
        if (!config.hasCredentials()) {
            sendMessage("No card id/token configured. Use /spwallet config set <card id> <card token>.");
            return;
        }

        runBalance(config.cardId, config.cardToken, true);
    }

    private static void runBalance(String cardId, String cardToken, boolean saveCache) {
        CompletableFuture.runAsync(() -> {
            ApiResult result = getBalance(cardId, cardToken);
            if (result.success()) {
                if (saveCache) {
                    WalletConfig config = WalletConfig.load();
                    config.cachedBalance = result.balance();
                    config.save();
                }
                sendMessage("Баланс карты: " + formatBalance(result.balance()));
            } else {
                sendMessage("SPwallet API error: " + result.message());
            }
        });
    }

    private static void runTransfer(String receiverCardNumber, int amount, String comment) {
        WalletConfig config = WalletConfig.load();
        if (!config.hasCredentials()) {
            sendMessage("No card id/token configured. Use /spwallet config set <card id> <card token>.");
            return;
        }

        String senderName = getPlayerName();
        CompletableFuture.runAsync(() -> {
            ApiResult result = transfer(config.cardId, config.cardToken, receiverCardNumber, amount, comment, senderName);
            if (result.success()) {
                config.cachedBalance = result.balance();
                config.save();
                sendMessage("Transfer complete. New card balance: " + result.balance());
            } else {
                sendMessage("SPwallet transfer failed: " + result.message());
            }
        });
    }

    private static ApiResult getBalance(String cardId, String cardToken) {
        HttpRequest request = requestBuilder(CARD_URI, cardId, cardToken)
                .GET()
                .build();
        return sendCardRequest(request);
    }

    private static ApiResult transfer(String cardId, String cardToken, String receiver, int amount, String comment, String senderName) {
        JsonObject body = new JsonObject();
        body.addProperty("receiver", receiver);
        body.addProperty("amount", amount);
        body.addProperty("comment", buildTransferComment(senderName, comment));

        HttpRequest request = requestBuilder(TRANSACTIONS_URI, cardId, cardToken)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body), StandardCharsets.UTF_8))
                .build();
        return sendCardRequest(request);
    }

    private static HttpRequest.Builder requestBuilder(URI uri, String cardId, String cardToken) {
        String rawCredentials = cardId + ":" + cardToken;
        String token = Base64.getEncoder().encodeToString(rawCredentials.getBytes(StandardCharsets.UTF_8));
        return HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Bearer " + token)
                .header("Accept", "application/json");
    }

    private static ApiResult sendCardRequest(HttpRequest request) {
        try {
            HttpResponse<String> response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                return ApiResult.fail(readError(response.body(), "HTTP " + response.statusCode()));
            }

            JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
            if (!root.has("balance")) {
                return ApiResult.fail("response does not contain balance");
            }

            return ApiResult.success(root.get("balance").getAsInt());
        } catch (IOException e) {
            return ApiResult.fail("network error: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return ApiResult.fail("request interrupted");
        } catch (RuntimeException e) {
            return ApiResult.fail("bad API response: " + e.getMessage());
        }
    }

    private static String readError(String body, String fallback) {
        try {
            JsonObject root = JsonParser.parseString(body).getAsJsonObject();
            if (root.has("message")) return root.get("message").getAsString();
            if (root.has("error")) return root.get("error").getAsString();
        } catch (RuntimeException ignored) {
        }

        if (body == null || body.isBlank()) return fallback;
        return body.length() > 160 ? body.substring(0, 160) : body;
    }

    private static void sendMessage(String message) {
        MinecraftClient client = MinecraftClient.getInstance();
        client.execute(() -> {
            if (client.player != null) {
                client.player.sendMessage(Text.literal(message), false);
            }
        });
    }

    private static String formatBalance(int balance) {
        int stacks = balance / 64;
        int remainder = balance % 64;
        return balance + " (" + stacks + " stacks, " + remainder + " items)";
    }

    private static String buildTransferComment(String senderName, String comment) {
        String namePart = senderName == null || senderName.isBlank() ? "Minecraft player" : senderName;
        if (comment == null || comment.isBlank()) {
            return namePart;
        }
        return namePart + ": " + comment;
    }

    private static String getPlayerName() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) {
            return "";
        }
        return client.getSession().getUsername();
    }

    private record ApiResult(boolean success, int balance, String message) {
        static ApiResult success(int balance) {
            return new ApiResult(true, balance, "");
        }

        static ApiResult fail(String message) {
            return new ApiResult(false, 0, message);
        }
    }
}
