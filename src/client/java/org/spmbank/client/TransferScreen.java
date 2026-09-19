package org.spmbank.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.spmbank.config.WalletConfig;
import org.spmbank.spapi.OnlineWallet;

public class TransferScreen extends Screen {
    private static final int STATUS_INFO_COLOR = 0xFFE6D37A;
    private static final int STATUS_ERROR_COLOR = 0xFFFF5555;
    private static final String TOKEN_WARNING = """
            Прочти внимательно! С помощью токена можно совершать любые операции с этой картой.
            Если вы поделились токеном с кем-то или выложили его в открытый доступ - срочно сгенерируйте новый, старый при этом удалится.
            Если в результате публикации токена вы потеряете АРы, то мы ничем помочь не сможем.
            Никому и никогда не передавайте этот токен. Не вставляйте его в никакие сторонние программы, моды, сайты.
            Передача вашего личного токена карточки третьим лицам может привести к бану вашего аккаунта, как соучастника нарушения. Автор мода не несёт ответственность за ваши персональные данные!
            """;
    private final Mode mode;
    private boolean tokenVisible;
    private TextFieldWidget receiverField;
    private TextFieldWidget amountField;
    private TextFieldWidget commentField;
    private TextFieldWidget offsetXField;
    private TextFieldWidget offsetYField;
    private TextFieldWidget scaleField;
    private TextFieldWidget cardIdField;
    private TextFieldWidget cardTokenField;
    private String status = "";
    private int statusColor = STATUS_INFO_COLOR;
    private String balanceStatus = "";
    private String validatedCredentials = "";

    public TransferScreen() {
        this(Mode.TRANSFER, false);
    }

    private TransferScreen(Mode mode) {
        this(mode, false);
    }

    private TransferScreen(Mode mode, boolean tokenVisible) {
        super(Text.literal("SPmBank"));
        this.mode = mode;
        this.tokenVisible = tokenVisible;
    }

    @Override
    protected void init() {
        switch (mode) {
            case TRANSFER -> initTransfer();
            case CONFIG -> initConfig();
            case SETTINGS -> initSettings();
            case TOKEN_WARNING -> initTokenWarning();
        }
    }

    private void initTransfer() {
        int panelWidth = 260;
        int left = (width - panelWidth) / 2;
        int top = Math.max(20, (height - 210) / 2);
        WalletConfig config = WalletConfig.load();

        receiverField = textField(left, top + 46, panelWidth, "\u043d\u043e\u043c\u0435\u0440 \u043a\u0430\u0440\u0442\u044b \u043f\u043e\u043b\u0443\u0447\u0430\u0442\u0435\u043b\u044f");
        amountField = textField(left, top + 80, panelWidth, "\u0441\u0443\u043c\u043c\u0430");
        amountField.setTextPredicate(value -> value.isBlank() || value.matches("\\d{0,9}"));
        commentField = textField(left, top + 114, panelWidth, "\u043a\u043e\u043c\u043c\u0435\u043d\u0442\u0430\u0440\u0438\u0439");
        commentField.setMaxLength(OnlineWallet.maxTransferCommentInputLength());

        addDrawableChild(receiverField);
        addDrawableChild(amountField);
        addDrawableChild(commentField);

        addDrawableChild(ButtonWidget.builder(Text.literal("\u041f\u0435\u0440\u0435\u0432\u0435\u0441\u0442\u0438"), button -> submitTransfer())
                .dimensions(left, top + 138, 126, 20)
                .build());
        addDrawableChild(ButtonWidget.builder(Text.literal("\u041a\u043e\u043d\u0444\u0438\u0433"), button -> client.setScreen(new TransferScreen(Mode.CONFIG)))
                .dimensions(left + 134, top + 138, 126, 20)
                .build());
        addDrawableChild(ButtonWidget.builder(Text.literal("\u041d\u0430\u0441\u0442\u0440\u043e\u0439\u043a\u0438"), button -> client.setScreen(new TransferScreen(Mode.SETTINGS)))
                .dimensions(left, top + 166, 126, 20)
                .build());
        addDrawableChild(ButtonWidget.builder(Text.literal("\u0417\u0430\u043a\u0440\u044b\u0442\u044c"), button -> close())
                .dimensions(left + 134, top + 166, 126, 20)
                .build());

        setInitialFocus(receiverField);
        updateBalanceStatus(config);
    }

    private void initConfig() {
        int panelWidth = 260;
        int left = (width - panelWidth) / 2;
        int top = Math.max(20, (height - 172) / 2);
        WalletConfig config = WalletConfig.load();

        cardIdField = textField(left, top + 40, panelWidth, "ID \u043a\u0430\u0440\u0442\u044b");
        cardIdField.setText(config.cardId);
        cardIdField.setMaxLength(80);
        cardTokenField = textField(left, top + 74, panelWidth, "\u0442\u043e\u043a\u0435\u043d \u043a\u0430\u0440\u0442\u044b");
        cardTokenField.setText(tokenVisible ? config.getCardToken() : maskToken(config.getCardToken()));
        cardTokenField.setEditable(tokenVisible);
        cardTokenField.setMaxLength(180);

        addDrawableChild(cardIdField);
        addDrawableChild(cardTokenField);
        addDrawableChild(ButtonWidget.builder(Text.literal("\u0421\u043e\u0445\u0440\u0430\u043d\u0438\u0442\u044c"), button -> saveCardConfig())
                .dimensions(left, top + 104, 82, 20)
                .build());
        addDrawableChild(ButtonWidget.builder(Text.literal(tokenVisible ? "\u0421\u043a\u0440\u044b\u0442\u044c" : "\u041f\u043e\u043a\u0430\u0437\u0430\u0442\u044c"), button -> toggleTokenVisibility())
                .dimensions(left + 89, top + 104, 82, 20)
                .build());
        addDrawableChild(ButtonWidget.builder(Text.literal("\u041d\u0430\u0437\u0430\u0434"), button -> client.setScreen(new TransferScreen(Mode.TRANSFER)))
                .dimensions(left + 178, top + 104, 82, 20)
                .build());

        setInitialFocus(cardIdField);
        updateInitialConfigStatus(config);
    }

    private void initSettings() {
        int panelWidth = 260;
        int left = (width - panelWidth) / 2;
        int top = Math.max(20, (height - 172) / 2);
        WalletConfig config = WalletConfig.load();

        offsetXField = textField(left, top + 42, 54, "X");
        offsetXField.setText(Integer.toString(config.inventoryOverlayOffsetX));
        offsetXField.setTextPredicate(this::isOffsetText);
        offsetYField = textField(left + 62, top + 42, 54, "Y");
        offsetYField.setText(Integer.toString(config.inventoryOverlayOffsetY));
        offsetYField.setTextPredicate(this::isOffsetText);
        scaleField = textField(left + 124, top + 42, 54, "\u0440\u0430\u0437\u043c\u0435\u0440");
        scaleField.setText(Integer.toString(WalletConfig.clampScale(config.overlayScalePercent)));
        scaleField.setTextPredicate(value -> value.isBlank() || value.matches("\\d{0,3}"));

        addDrawableChild(offsetXField);
        addDrawableChild(offsetYField);
        addDrawableChild(scaleField);

        addDrawableChild(ButtonWidget.builder(Text.literal("\u0421\u043e\u0445\u0440\u0430\u043d\u0438\u0442\u044c UI"), button -> saveOverlaySettings())
                .dimensions(left + 186, top + 42, 74, 20)
                .build());
        addDrawableChild(ButtonWidget.builder(Text.literal(counterLabel("\u0418\u043d\u0432", config.inventoryCounterEnabled)), button -> toggleCounter(CounterType.INVENTORY))
                .dimensions(left, top + 82, 82, 20)
                .build());
        addDrawableChild(ButtonWidget.builder(Text.literal(counterLabel("\u041a\u043e\u043d\u0442", config.containerCounterEnabled)), button -> toggleCounter(CounterType.CONTAINER))
                .dimensions(left + 89, top + 82, 82, 20)
                .build());
        addDrawableChild(ButtonWidget.builder(Text.literal(counterLabel("\u0422\u0432\u043e\u0440", config.creativeCounterEnabled)), button -> toggleCounter(CounterType.CREATIVE))
                .dimensions(left + 178, top + 82, 82, 20)
                .build());
        addDrawableChild(ButtonWidget.builder(Text.literal("\u041d\u0430\u0437\u0430\u0434"), button -> client.setScreen(new TransferScreen(Mode.TRANSFER)))
                .dimensions(left, top + 122, 260, 20)
                .build());
    }

    private void initTokenWarning() {
        int panelWidth = Math.min(360, width - 24);
        int left = (width - panelWidth) / 2;
        int top = Math.max(12, (height - 222) / 2);

        addDrawableChild(ButtonWidget.builder(Text.literal("Я прочитал, показать"), button -> client.setScreen(new TransferScreen(Mode.CONFIG, true)))
                .dimensions(left, top + 174, panelWidth, 20)
                .build());
        addDrawableChild(ButtonWidget.builder(Text.literal("\u041d\u0430\u0437\u0430\u0434"), button -> client.setScreen(new TransferScreen(Mode.CONFIG)))
                .dimensions(left, top + 198, panelWidth, 20)
                .build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderPlainBackground(context);
        switch (mode) {
            case TRANSFER -> renderTransfer(context);
            case CONFIG -> renderConfig(context);
            case SETTINGS -> renderSettings(context);
            case TOKEN_WARNING -> renderTokenWarning(context);
        }
        super.render(context, mouseX, mouseY, delta);
    }

    private void renderTransfer(DrawContext context) {
        int panelWidth = 284;
        int left = (width - panelWidth) / 2;
        int top = Math.max(10, (height - 236) / 2);
        int fieldLeft = (width - 260) / 2;
        int fieldTop = Math.max(20, (height - 210) / 2);

        drawPanel(context, left, top, panelWidth, 236);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, top + 10, 0xFFEAFBFF);
        drawLabel(context, balanceStatus, fieldLeft, fieldTop + 18);
        drawLabel(context, "\u041d\u043e\u043c\u0435\u0440 \u043a\u0430\u0440\u0442\u044b \u043f\u043e\u043b\u0443\u0447\u0430\u0442\u0435\u043b\u044f", fieldLeft, fieldTop + 34);
        drawLabel(context, "\u0421\u0443\u043c\u043c\u0430", fieldLeft, fieldTop + 68);
        drawLabel(context, "\u041a\u043e\u043c\u043c\u0435\u043d\u0442\u0430\u0440\u0438\u0439", fieldLeft, fieldTop + 102);
        drawStatus(context, fieldLeft, fieldTop + 199);
    }

    private void renderConfig(DrawContext context) {
        int panelWidth = 284;
        int left = (width - panelWidth) / 2;
        int top = Math.max(10, (height - 198) / 2);
        int fieldLeft = (width - 260) / 2;
        int fieldTop = Math.max(20, (height - 172) / 2);

        drawPanel(context, left, top, panelWidth, 198);
        context.drawCenteredTextWithShadow(textRenderer, Text.literal("\u041a\u043e\u043d\u0444\u0438\u0433 SPmBank"), width / 2, top + 10, 0xFFEAFBFF);
        drawStatus(context, fieldLeft, fieldTop + 20);
        drawLabel(context, "ID \u043a\u0430\u0440\u0442\u044b", fieldLeft, fieldTop + 28);
        drawLabel(context, "\u0422\u043e\u043a\u0435\u043d \u043a\u0430\u0440\u0442\u044b", fieldLeft, fieldTop + 62);
    }

    private void renderSettings(DrawContext context) {
        int panelWidth = 284;
        int left = (width - panelWidth) / 2;
        int top = Math.max(10, (height - 198) / 2);
        int fieldLeft = (width - 260) / 2;
        int fieldTop = Math.max(20, (height - 172) / 2);

        drawPanel(context, left, top, panelWidth, 198);
        context.drawCenteredTextWithShadow(textRenderer, Text.literal("\u041d\u0430\u0441\u0442\u0440\u043e\u0439\u043a\u0438"), width / 2, top + 10, 0xFFEAFBFF);
        drawLabel(context, "\u041f\u043e\u0437\u0438\u0446\u0438\u044f \u0438 \u0440\u0430\u0437\u043c\u0435\u0440 \u0441\u0447\u0435\u0442\u0447\u0438\u043a\u0430", fieldLeft, fieldTop + 28);
        drawLabel(context, "\u0421\u0447\u0435\u0442\u0447\u0438\u043a\u0438", fieldLeft, fieldTop + 70);
        drawStatus(context, fieldLeft, fieldTop + 152);
    }

    private void renderTokenWarning(DrawContext context) {
        int panelWidth = Math.min(384, width - 24);
        int left = (width - panelWidth) / 2;
        int top = Math.max(8, (height - 246) / 2);

        drawPanel(context, left, top, panelWidth, 246);
        context.drawCenteredTextWithShadow(textRenderer, Text.literal("\u0411\u0435\u0437\u043e\u043f\u0430\u0441\u043d\u043e\u0441\u0442\u044c \u0442\u043e\u043a\u0435\u043d\u0430"), width / 2, top + 10, 0xFFFF6666);
        context.drawWrappedTextWithShadow(textRenderer, Text.literal(TOKEN_WARNING), left + 12, top + 28, panelWidth - 24, 0xFFFF5555);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private TextFieldWidget textField(int x, int y, int fieldWidth, String placeholder) {
        TextFieldWidget field = new TextFieldWidget(textRenderer, x, y, fieldWidth, 18, Text.literal(placeholder));
        field.setPlaceholder(Text.literal(placeholder));
        return field;
    }

    private void drawPanel(DrawContext context, int x, int y, int panelWidth, int panelHeight) {
        context.fill(x, y, x + panelWidth, y + panelHeight, 0xD010151A);
        context.fill(x, y, x + panelWidth, y + 1, 0xFF5EE6F2);
    }

    private void drawLabel(DrawContext context, String label, int x, int y) {
        if (!label.isBlank()) {
            context.drawTextWithShadow(textRenderer, label, x, y, 0xFFB8C7CC);
        }
    }

    private void renderPlainBackground(DrawContext context) {
        context.fill(0, 0, width, height, 0x88000000);
    }

    private void drawStatus(DrawContext context, int x, int y) {
        if (!status.isBlank()) {
            String text = textRenderer.trimToWidth(status, 260);
            context.drawTextWithShadow(textRenderer, text, x, y, statusColor);
        }
    }

    private void submitTransfer() {
        String receiver = receiverField.getText().trim();
        String amountText = amountField.getText().trim();
        if (receiver.isBlank() || amountText.isBlank()) {
            setErrorStatus("\u0417\u0430\u043f\u043e\u043b\u043d\u0438\u0442\u0435 \u043a\u0430\u0440\u0442\u0443 \u0438 \u0441\u0443\u043c\u043c\u0443.");
            return;
        }

        int amount;
        try {
            amount = Integer.parseInt(amountText);
        } catch (NumberFormatException e) {
            setErrorStatus("\u0421\u0443\u043c\u043c\u0430 \u0434\u043e\u043b\u0436\u043d\u0430 \u0431\u044b\u0442\u044c \u0447\u0438\u0441\u043b\u043e\u043c.");
            return;
        }

        if (amount <= 0) {
            setErrorStatus("\u0421\u0443\u043c\u043c\u0430 \u0434\u043e\u043b\u0436\u043d\u0430 \u0431\u044b\u0442\u044c \u0431\u043e\u043b\u044c\u0448\u0435 0.");
            return;
        }

        OnlineWallet.runTransfer(receiver, amount, commentField.getText().trim(), result -> {
            if (result.success()) {
                setInfoStatus(result.message());
                updateBalanceStatus(WalletConfig.load());
            } else {
                setErrorStatus(result.message());
            }
        });
        setInfoStatus("\u041f\u0435\u0440\u0435\u0432\u043e\u0434 \u043e\u0442\u043f\u0440\u0430\u0432\u043b\u044f\u0435\u0442\u0441\u044f...");
    }

    private void saveOverlaySettings() {
        WalletConfig config = WalletConfig.load();
        int offsetX = parseOffset(offsetXField.getText(), config.inventoryOverlayOffsetX);
        int offsetY = parseOffset(offsetYField.getText(), config.inventoryOverlayOffsetY);
        config.overlayOffsetX = offsetX;
        config.overlayOffsetY = offsetY;
        config.inventoryOverlayOffsetX = offsetX;
        config.inventoryOverlayOffsetY = offsetY;
        config.containerOverlayOffsetX = offsetX;
        config.containerOverlayOffsetY = offsetY;
        config.creativeOverlayOffsetX = offsetX;
        config.creativeOverlayOffsetY = offsetY + 28;
        config.overlayScalePercent = WalletConfig.clampScale(parseOffset(scaleField.getText(), config.overlayScalePercent));
        scaleField.setText(Integer.toString(config.overlayScalePercent));
        config.save();
        setInfoStatus("\u041d\u0430\u0441\u0442\u0440\u043e\u0439\u043a\u0438 UI \u0441\u043e\u0445\u0440\u0430\u043d\u0435\u043d\u044b.");
    }

    private void toggleCounter(CounterType type) {
        WalletConfig config = WalletConfig.load();
        switch (type) {
            case INVENTORY -> config.inventoryCounterEnabled = !config.inventoryCounterEnabled;
            case CONTAINER -> config.containerCounterEnabled = !config.containerCounterEnabled;
            case CREATIVE -> config.creativeCounterEnabled = !config.creativeCounterEnabled;
        }
        config.save();
        setInfoStatus("\u041f\u0435\u0440\u0435\u043a\u043b\u044e\u0447\u0430\u0442\u0435\u043b\u0438 \u0441\u0447\u0435\u0442\u0447\u0438\u043a\u043e\u0432 \u0441\u043e\u0445\u0440\u0430\u043d\u0435\u043d\u044b.");
        clearAndInit();
    }

    private void updateBalanceStatus(WalletConfig config) {
        if (!config.hasCredentials()) {
            balanceStatus = "\u0411\u0430\u043b\u0430\u043d\u0441 \u043a\u0430\u0440\u0442\u044b: \u043d\u0435\u0442 \u043a\u043e\u043d\u0444\u0438\u0433\u0430";
            return;
        }

        balanceStatus = config.cachedBalance >= 0
                ? "\u0411\u0430\u043b\u0430\u043d\u0441 \u043a\u0430\u0440\u0442\u044b: " + formatBalance(config.cachedBalance)
                : "\u0411\u0430\u043b\u0430\u043d\u0441 \u043a\u0430\u0440\u0442\u044b: \u0437\u0430\u0433\u0440\u0443\u0437\u043a\u0430...";
        OnlineWallet.fetchConfiguredBalance(result -> {
            balanceStatus = result.success()
                    ? "\u0411\u0430\u043b\u0430\u043d\u0441 \u043a\u0430\u0440\u0442\u044b: " + formatBalance(result.balance())
                    : "\u0411\u0430\u043b\u0430\u043d\u0441 \u043a\u0430\u0440\u0442\u044b: " + result.message();
        });
    }

    private void updateInitialConfigStatus(WalletConfig config) {
        if (!config.hasCredentials()) {
            setErrorStatus("\u041a\u043e\u043d\u0444\u0438\u0433 \u043d\u0435 \u0437\u0430\u043f\u043e\u043b\u043d\u0435\u043d.");
            return;
        }

        String credentialsKey = config.cardId + ":" + config.getCardToken();
        if (credentialsKey.equals(validatedCredentials)) return;
        validatedCredentials = credentialsKey;
        setInfoStatus("\u041a\u043e\u043d\u0444\u0438\u0433 \u0435\u0441\u0442\u044c. \u041f\u0440\u043e\u0432\u0435\u0440\u043a\u0430...");
        OnlineWallet.validateConfig(config.cardId, config.getCardToken(), result -> setStatus(result.message(), result.valid()));
    }

    private void saveCardConfig() {
        WalletConfig config = WalletConfig.load();
        config.cardId = cardIdField.getText().trim();
        if (tokenVisible) {
            config.setCardToken(cardTokenField.getText().trim());
        }
        config.save();
        setStatus(config.hasCredentials()
                ? "\u041a\u043e\u043d\u0444\u0438\u0433 \u0441\u043e\u0445\u0440\u0430\u043d\u0435\u043d. \u041f\u0440\u043e\u0432\u0435\u0440\u043a\u0430..."
                : "\u041a\u043e\u043d\u0444\u0438\u0433 \u043d\u0435 \u0437\u0430\u043f\u043e\u043b\u043d\u0435\u043d.", config.hasCredentials());
        if (config.hasCredentials()) {
            OnlineWallet.validateConfig(config.cardId, config.getCardToken(), result -> setStatus(result.message(), result.valid()));
        }
    }

    private void setInfoStatus(String message) {
        setStatus(message, true);
    }

    private void setErrorStatus(String message) {
        setStatus(message, false);
    }

    private void setStatus(String message, boolean success) {
        status = message;
        statusColor = success ? STATUS_INFO_COLOR : STATUS_ERROR_COLOR;
    }

    private void toggleTokenVisibility() {
        if (tokenVisible) {
            tokenVisible = false;
            clearAndInit();
        } else {
            client.setScreen(new TransferScreen(Mode.TOKEN_WARNING));
        }
    }

    private String maskToken(String token) {
        if (token == null || token.isBlank()) {
            return "";
        }
        return "\u2022".repeat(Math.min(24, Math.max(8, token.length())));
    }

    private String counterLabel(String name, boolean enabled) {
        return name + ": " + (enabled ? "\u0432\u043a\u043b" : "\u0432\u044b\u043a\u043b");
    }

    private String formatBalance(int balance) {
        return balance + " \u0410\u0420";
    }

    private int parseOffset(String value, int fallback) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private boolean isOffsetText(String value) {
        return value.isBlank() || value.equals("-") || value.matches("-?\\d{0,4}");
    }

    private enum Mode {
        TRANSFER,
        CONFIG,
        SETTINGS,
        TOKEN_WARNING
    }

    private enum CounterType {
        INVENTORY,
        CONTAINER,
        CREATIVE
    }
}
