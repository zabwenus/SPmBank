package org.spmbank.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.BundleContentsComponent;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.Slot;
import org.spmbank.config.WalletConfig;

import java.util.HashSet;
import java.util.Set;

public final class InventoryOreOverlay {
    private static final int PANEL_HEIGHT = 24;
    private static final int GAP = 6;
    private static final int TEXT_COLOR = 0xFFEAFBFF;
    private static final int MAX_NESTED_STORAGE_DEPTH = 8;
    private static Bounds lastBounds = Bounds.empty();
    private static DragState dragState;

    private InventoryOreOverlay() {
    }

    public static void render(HandledScreen<?> screen, DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;

        WalletConfig config = WalletConfig.load();
        boolean creativeScreen = isCreativeInventoryScreen(screen);
        boolean inventoryScreen = isPlayerInventoryScreen(screen);
        boolean containerScreen = !inventoryScreen && !creativeScreen;

        int inventoryCount = countInventoryOres(screen);
        if (inventoryCount <= 0) {
            inventoryCount = countInventoryOres(client.player.getInventory());
        }
        int containerCount = countContainerOres(screen);
        if (!config.inventoryCounterEnabled || (creativeScreen && !config.creativeCounterEnabled)) {
            inventoryCount = 0;
        }
        if (containerScreen && !config.containerCounterEnabled) {
            containerCount = 0;
        }
        if (inventoryCount <= 0 && containerCount <= 0) {
            lastBounds = Bounds.empty();
            return;
        }

        HandledScreenAccess access = (HandledScreenAccess) screen;
        TextRenderer textRenderer = client.textRenderer;
        Placement placement = placement(screen, containerCount);

        Entry inventoryEntry = new Entry(Items.DIAMOND_PICKAXE, "\u0418\u043d\u0432\u0435\u043d\u0442\u0430\u0440\u044c: " + inventoryCount + " \u0410\u0420");
        Entry containerEntry = new Entry(Items.CHEST, "\u041a\u043e\u043d\u0442\u0435\u0439\u043d\u0435\u0440: " + containerCount + " \u0410\u0420");

        int inventoryWidth = inventoryCount > 0 ? entryWidth(textRenderer, inventoryEntry) : 0;
        int containerWidth = containerCount > 0 ? entryWidth(textRenderer, containerEntry) : 0;
        float scale = WalletConfig.clampScale(config.overlayScalePercent) / 100.0F;
        int totalWidth = inventoryWidth + containerWidth + (inventoryCount > 0 && containerCount > 0 ? GAP : 0);
        int scaledWidth = Math.round(totalWidth * scale);
        int scaledHeight = Math.round(PANEL_HEIGHT * scale);
        int x = access.spmbank$getX() + (access.spmbank$getBackgroundWidth() - scaledWidth) / 2 + offsetX(config, placement);
        int y = access.spmbank$getY() + access.spmbank$getBackgroundHeight() + offsetY(config, placement);
        x = clamp(x, 2, Math.max(2, context.getScaledWindowWidth() - scaledWidth - 2));
        y = clamp(y, 2, Math.max(2, context.getScaledWindowHeight() - scaledHeight - 2));
        lastBounds = new Bounds(placement, x, y, scaledWidth, scaledHeight);

        context.getMatrices().pushMatrix();
        context.getMatrices().translate(x, y);
        context.getMatrices().scale(scale, scale);
        int localX = 0;
        if (containerCount > 0) {
            drawEntry(context, textRenderer, localX, 0, containerWidth, containerEntry);
            localX += containerWidth + GAP;
        }
        if (inventoryCount > 0) {
            drawEntry(context, textRenderer, localX, 0, inventoryWidth, inventoryEntry);
        }
        context.getMatrices().popMatrix();
    }

    public static boolean mouseClicked(Click click) {
        if (click.button() != 0 || !lastBounds.contains(click.x(), click.y())) {
            return false;
        }

        WalletConfig config = WalletConfig.load();
        dragState = new DragState(
                lastBounds.placement(),
                click.x(),
                click.y(),
                offsetX(config, lastBounds.placement()),
                offsetY(config, lastBounds.placement())
        );
        return true;
    }

    public static boolean mouseDragged(Click click) {
        if (dragState == null) {
            return false;
        }

        dragState.currentOffsetX = dragState.startOffsetX + (int) Math.round(click.x() - dragState.startMouseX);
        dragState.currentOffsetY = dragState.startOffsetY + (int) Math.round(click.y() - dragState.startMouseY);
        return true;
    }

    public static boolean mouseReleased() {
        if (dragState == null) {
            return false;
        }

        WalletConfig config = WalletConfig.load();
        setOffset(config, dragState.placement, dragState.currentOffsetX, dragState.currentOffsetY);
        config.save();
        dragState = null;
        return true;
    }

    private static int countInventoryOres(HandledScreen<?> screen) {
        int count = 0;
        Set<String> countedSlots = new HashSet<>();
        for (Slot slot : screen.getScreenHandler().slots) {
            if (slot.inventory instanceof PlayerInventory && countedSlots.add(slotKey(slot))) {
                count += countOre(slot.getStack());
            }
        }
        return count;
    }

    private static int countInventoryOres(PlayerInventory inventory) {
        int count = 0;
        for (int i = 0; i < inventory.size(); i++) {
            count += countOre(inventory.getStack(i));
        }
        return count;
    }

    private static int countContainerOres(HandledScreen<?> screen) {
        if (isPlayerInventoryScreen(screen) || isCreativeInventoryScreen(screen)) return 0;

        int count = 0;
        Set<String> countedSlots = new HashSet<>();
        for (Slot slot : screen.getScreenHandler().slots) {
            if (!(slot.inventory instanceof PlayerInventory) && countedSlots.add(slotKey(slot))) {
                count += countOre(slot.getStack());
            }
        }
        return count;
    }

    private static boolean isPlayerInventoryScreen(Screen screen) {
        return screen instanceof InventoryScreen;
    }

    private static boolean isCreativeInventoryScreen(Screen screen) {
        return screen instanceof CreativeInventoryScreen;
    }

    private static int countOre(ItemStack stack) {
        return countOre(stack, 0);
    }

    private static int countOre(ItemStack stack, int depth) {
        if (stack.isEmpty()) {
            return 0;
        }

        int count = isDiamondOre(stack) ? stack.getCount() : 0;
        if (depth >= MAX_NESTED_STORAGE_DEPTH) {
            return count;
        }

        ContainerComponent container = stack.get(DataComponentTypes.CONTAINER);
        if (container != null) {
            for (ItemStack nestedStack : container.iterateNonEmpty()) {
                count += countOre(nestedStack, depth + 1);
            }
        }

        BundleContentsComponent bundleContents = stack.get(DataComponentTypes.BUNDLE_CONTENTS);
        if (bundleContents != null) {
            for (ItemStack nestedStack : bundleContents.iterate()) {
                count += countOre(nestedStack, depth + 1);
            }
        }

        return count;
    }

    private static boolean isDiamondOre(ItemStack stack) {
        return stack.isOf(Items.DIAMOND_ORE) || stack.isOf(Items.DEEPSLATE_DIAMOND_ORE);
    }

    private static String slotKey(Slot slot) {
        return System.identityHashCode(slot.inventory) + ":" + slot.getIndex();
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static Placement placement(Screen screen, int containerCount) {
        if (isCreativeInventoryScreen(screen)) {
            return Placement.CREATIVE;
        }
        return containerCount > 0 ? Placement.CONTAINER : Placement.INVENTORY;
    }

    private static int offsetX(WalletConfig config, Placement placement) {
        if (dragState != null && dragState.placement == placement) {
            return dragState.currentOffsetX;
        }

        return switch (placement) {
            case INVENTORY -> config.inventoryOverlayOffsetX;
            case CONTAINER -> config.containerOverlayOffsetX;
            case CREATIVE -> config.creativeOverlayOffsetX;
        };
    }

    private static int offsetY(WalletConfig config, Placement placement) {
        if (dragState != null && dragState.placement == placement) {
            return dragState.currentOffsetY;
        }

        return switch (placement) {
            case INVENTORY -> config.inventoryOverlayOffsetY;
            case CONTAINER -> config.containerOverlayOffsetY;
            case CREATIVE -> config.creativeOverlayOffsetY;
        };
    }

    private static void setOffset(WalletConfig config, Placement placement, int x, int y) {
        switch (placement) {
            case INVENTORY -> {
                config.inventoryOverlayOffsetX = x;
                config.inventoryOverlayOffsetY = y;
            }
            case CONTAINER -> {
                config.containerOverlayOffsetX = x;
                config.containerOverlayOffsetY = y;
            }
            case CREATIVE -> {
                config.creativeOverlayOffsetX = x;
                config.creativeOverlayOffsetY = y;
            }
        }
    }

    private static int entryWidth(TextRenderer textRenderer, Entry entry) {
        return 24 + textRenderer.getWidth(entry.text()) + 9;
    }

    private static void drawEntry(DrawContext context, TextRenderer textRenderer, int x, int y, int width, Entry entry) {
        context.fill(x, y, x + width, y + PANEL_HEIGHT, 0xAA10161A);
        context.fill(x, y, x + width, y + 1, 0xCC5EE6F2);
        context.fill(x, y + PANEL_HEIGHT - 1, x + width, y + PANEL_HEIGHT, 0x66304A50);
        context.drawItemWithoutEntity(new ItemStack(entry.icon()), x + 4, y + 4);
        context.drawTextWithShadow(textRenderer, entry.text(), x + 24, y + 8, TEXT_COLOR);
    }

    private record Entry(Item icon, String text) {
    }

    private enum Placement {
        INVENTORY,
        CONTAINER,
        CREATIVE
    }

    private record Bounds(Placement placement, int x, int y, int width, int height) {
        static Bounds empty() {
            return new Bounds(Placement.INVENTORY, 0, 0, 0, 0);
        }

        boolean contains(double mouseX, double mouseY) {
            return width > 0 && height > 0 && mouseX >= x && mouseY >= y && mouseX < x + width && mouseY < y + height;
        }
    }

    private static final class DragState {
        private final Placement placement;
        private final double startMouseX;
        private final double startMouseY;
        private final int startOffsetX;
        private final int startOffsetY;
        private int currentOffsetX;
        private int currentOffsetY;

        private DragState(Placement placement, double startMouseX, double startMouseY, int startOffsetX, int startOffsetY) {
            this.placement = placement;
            this.startMouseX = startMouseX;
            this.startMouseY = startMouseY;
            this.startOffsetX = startOffsetX;
            this.startOffsetY = startOffsetY;
            this.currentOffsetX = startOffsetX;
            this.currentOffsetY = startOffsetY;
        }
    }
}
