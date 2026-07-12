package org.spmbank.spapi;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import org.spmbank.config.WalletConfig;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

public final class OnlineWallet {
    private static final Gson GSON = new Gson();
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private static final URI CARD_URI = URI.create("https://spworlds.ru/api/public/card");
    private static final URI TRANSACTIONS_URI = URI.create("https://spworlds.ru/api/public/transactions");
    public static final int MAX_TRANSFER_COMMENT_LENGTH = 32;

    private OnlineWallet() {
    }

    public static void initCommand() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(literal("spmbank")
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
                                                    config.setCredentials(
                                                            StringArgumentType.getString(context, "card id"),
                                                            StringArgumentType.getString(context, "card token"));
                                                    config.save();
                                                    sendMessage("SPmBank config saved.");
                                                    return 1;
                                                }))))
                        .then(literal("show")
                                .executes(context -> {
                                    WalletConfig config = WalletConfig.load();
                                    if (config.hasCredentials()) {
                                        sendMessage("SPmBank config: card id " + config.cardId + ", token is set.");
                                    } else {
                                        sendMessage("SPmBank config has no card id/token. Use /spmbank config set <card id> <card token>.");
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
            sendMessage("No card id/token configured. Use /spmbank config set <card id> <card token>.");
            return;
        }

        runBalance(config.cardId, config.getCardToken(), true);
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
                sendMessage("SPmBank API error: " + result.message());
            }
        });
    }

    public static void runTransfer(String receiverCardNumber, int amount, String comment) {
        WalletConfig config = WalletConfig.load();
        if (!config.hasCredentials()) {
            sendMessage("No card id/token configured. Use /spmbank config set <card id> <card token>.");
            return;
        }

        String transferComment = buildTransferComment(comment);
        if (transferComment.length() > MAX_TRANSFER_COMMENT_LENGTH) {
            sendMessage("SPmBank transfer failed: comment must be 32 characters or less.");
            return;
        }

        CompletableFuture.runAsync(() -> {
            ApiResult result = transfer(config.cardId, config.getCardToken(), receiverCardNumber, amount, transferComment);
            if (result.success()) {
                config.cachedBalance = result.balance();
                config.save();
                sendMessage("Transfer complete. New card balance: " + result.balance());
            } else {
                sendMessage("SPmBank transfer failed: " + result.message());
            }
        });
    }

    public static int maxTransferCommentInputLength() {
        return Math.max(0, MAX_TRANSFER_COMMENT_LENGTH - transferCommentPrefix().length());
    }

    public static void validateConfig(String cardId, String cardToken, Consumer<ConfigCheckResult> callback) {
        if (cardId.isBlank() || cardToken.isBlank()) {
            runOnClient(() -> callback.accept(new ConfigCheckResult(false, "Конфиг не заполнен.")));
            return;
        }

        CompletableFuture.runAsync(() -> {
            ApiResult result = getBalance(cardId, cardToken);
            runOnClient(() -> {
                if (result.success()) {
                    callback.accept(new ConfigCheckResult(true, "Конфиг действителен. Баланс: " + result.balance()));
                } else {
                    callback.accept(new ConfigCheckResult(false, "Конфиг недействителен: " + result.message()));
                }
            });
        });
    }

    public static void fetchConfiguredBalance(Consumer<BalanceResult> callback) {
        WalletConfig config = WalletConfig.load();
        if (!config.hasCredentials()) {
            runOnClient(() -> callback.accept(new BalanceResult(false, 0, "Конфиг не заполнен.")));
            return;
        }

        CompletableFuture.runAsync(() -> {
            ApiResult result = getBalance(config.cardId, config.getCardToken());
            runOnClient(() -> {
                if (result.success()) {
                    WalletConfig updatedConfig = WalletConfig.load();
                    updatedConfig.cachedBalance = result.balance();
                    updatedConfig.save();
                    callback.accept(new BalanceResult(true, result.balance(), ""));
                } else {
                    callback.accept(new BalanceResult(false, 0, result.message()));
                }
            });
        });
    }

    private static ApiResult getBalance(String cardId, String cardToken) {
        HttpRequest request = requestBuilder(CARD_URI, cardId, cardToken)
                .GET()
                .build();
        return sendCardRequest(request);
    }

    private static ApiResult transfer(String cardId, String cardToken, String receiver, int amount, String comment) {
        JsonObject body = new JsonObject();
        body.addProperty("receiver", receiver);
        body.addProperty("amount", amount);
        body.addProperty("comment", comment);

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
        runOnClient(() -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player != null) {
                client.player.sendMessage(Text.literal(message), false);
            }
        });
    }

    private static void runOnClient(Runnable action) {
        MinecraftClient client = MinecraftClient.getInstance();
        client.execute(action);
    }

    private static String formatBalance(int balance) {
        int stacks = balance / 64;
        int remainder = balance % 64;
        return balance + " (" + stacks + " stacks, " + remainder + " items)";
    }

    private static String buildTransferComment(String comment) {
        return transferCommentPrefix() + (comment == null ? "" : comment.trim());
    }

    private static String transferCommentPrefix() {
        return getPlayerName() + ": ";
    }

    private static String getPlayerName() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) {
            return "Minecraft player";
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

    public record ConfigCheckResult(boolean valid, String message) {
    }

    public record BalanceResult(boolean success, int balance, String message) {
    }
}
