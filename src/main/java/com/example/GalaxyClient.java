package net.galaxyclient;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.hud.InGameHud;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class GalaxyClient implements ClientModInitializer {
    public static final String CLIENT_NAME = "Galaxy Client";
    public static final String CLIENT_VERSION = "1.0.0";
    public static GalaxyClient INSTANCE;

    public KeyBinding clickGuiKey;
    public KeyBinding zoomKey;
    public KeyBinding freelookKey;

    @Override
    public void onInitializeClient() {
        INSTANCE = this;
        
        clickGuiKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.galaxyclient.clickgui",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                "category.galaxyclient.general"
        ));
        
        zoomKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.galaxyclient.zoom",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_C,
                "category.galaxyclient.general"
        ));

        freelookKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.galaxyclient.freelook",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_LEFT_ALT,
                "category.galaxyclient.general"
        ));

        ModuleManager.init();
        HUDManager.init();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) return;

            while (clickGuiKey.wasPressed()) {
                client.setScreen(new ClickGUI());
            }

            ModuleManager.onTick();
        });
    }

    public static class RenderUtils {
        private static final List<Star> STARS = new ArrayList<>();
        private static final Random RANDOM = new Random();

        static {
            for (int i = 0; i < 200; i++) {
                STARS.add(new Star(RANDOM.nextFloat(), RANDOM.nextFloat(), RANDOM.nextFloat() * 2 + 0.5f, RANDOM.nextFloat() * 0.001f + 0.0002f));
            }
        }

        public static void drawGalaxyBackground(DrawContext context, int width, int height, float delta) {
            context.fillGradient(0, 0, width, height, 0xFF0B0B1A, 0xFF1A0B2E);

            for (Star star : STARS) {
                star.update();
                int x = (int) (star.x * width);
                int y = (int) (star.y * height);
                int alpha = (int) (MathHelper.sin(star.brightness) * 127 + 128);
                int color = (alpha << 24) | 0xFFFFFF;

                context.fill(x, y, x + (int) star.size, y + (int) star.size, color);
            }
        }

        public static void drawRoundedRect(DrawContext context, float x, float y, float width, float height, float radius, int color) {
            context.fill((int) (x + radius), (int) y, (int) (x + width - radius), (int) (y + height), color);
            context.fill((int) x, (int) (y + radius), (int) (x + width), (int) (y + height - radius), color);
        }

        public static void drawFrostedGlass(DrawContext context, float x, float y, float width, float height) {
            drawRoundedRect(context, x, y, width, height, 6, 0xAA12121E);
            drawRoundedRect(context, x - 1, y - 1, width + 2, 1, 0, 0x33FFFFFF);
        }

        private static class Star {
            float x, y, size, speed, brightness;
            Star(float x, float y, float size, float speed) {
                this.x = x; this.y = y; this.size = size; this.speed = speed;
                this.brightness = RANDOM.nextFloat() * 3.14f;
            }
            void update() {
                brightness += speed * 20;
                y -= speed * 0.1f;
                if (y < 0) y = 1.0f;
            }
        }
    }

    public enum Category {
        COMBAT("Combat"),
        MOVEMENT("Movement"),
        VISUALS("Visuals"),
        HUD("HUD"),
        MECHANICS("Mechanics");

        public final String name;
        Category(String name) { this.name = name; }
    }

    public static abstract class Module {
        private final String name;
        private final String description;
        private final Category category;
        private boolean enabled;

        public Module(String name, String description, Category category) {
            this.name = name;
            this.description = description;
            this.category = category;
            this.enabled = false;
        }

        public void toggle() { setEnabled(!this.enabled); }
        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
            if (enabled) onEnable(); else onDisable();
        }

        public boolean isEnabled() { return enabled; }
        public String getName() { return name; }
        public String getDescription() { return description; }
        public Category getCategory() { return category; }

        public void onEnable() {}
        public void onDisable() {}
        public void onTick() {}
        public void onRenderHUD(DrawContext context, float tickDelta) {}
    }

    public static class ModuleManager {
        private static final List<Module> modules = new ArrayList<>();

        public static void init() {
            register(new FreelookModule());
            register(new TimeChangerModule());
            register(new BlockOverlayModule());
            register(new ClearWaterModule());
            register(new DamageTintModule());
            register(new ToggleSprintModule());
            register(new SmoothZoomModule());
            register(new FullbrightModule());
            register(new NoHurtCamModule());
            register(new CustomCrosshairModule());
        }

        public static void register(Module module) { modules.add(module); }
        public static List<Module> getModules() { return modules; }

        public static List<Module> getModulesByCategory(Category category) {
            List<Module> list = new ArrayList<>();
            for (Module m : modules) {
                if (m.getCategory() == category) list.add(m);
            }
            return list;
        }

        public static void onTick() {
            for (Module m : modules) {
                if (m.isEnabled()) m.onTick();
            }
        }
    }

    public static class FreelookModule extends Module {
        public static boolean active = false;
        public FreelookModule() { super("Freelook", "360 degree camera perspective", Category.VISUALS); }
        @Override
        public void onTick() {
            active = isEnabled() && GalaxyClient.INSTANCE.freelookKey.isPressed();
        }
    }

    public static class TimeChangerModule extends Module {
        public TimeChangerModule() { super("Time Changer", "Client-side time customizer", Category.VISUALS); }
    }

    public static class BlockOverlayModule extends Module {
        public BlockOverlayModule() { super("Block Overlay", "Custom block highlight", Category.VISUALS); }
    }

    public static class ClearWaterModule extends Module {
        public ClearWaterModule() { super("Clear Water", "Removes underwater fog", Category.VISUALS); }
    }

    public static class DamageTintModule extends Module {
        public DamageTintModule() { super("Damage Tint", "Red vignette screen glow at low health", Category.VISUALS); }
        @Override
        public void onRenderHUD(DrawContext context, float tickDelta) {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player == null) return;
            float healthRatio = client.player.getHealth() / client.player.getMaxHealth();
            if (healthRatio <= 0.30f) {
                int width = client.getWindow().getScaledWidth();
                int height = client.getWindow().getScaledHeight();
                int redAlpha = (int) ((1.0f - (healthRatio / 0.30f)) * 120);
                context.fill(0, 0, width, height, (redAlpha << 24) | 0xFF0000);
            }
        }
    }

    public static class ToggleSprintModule extends Module {
        public ToggleSprintModule() { super("Toggle Sprint", "Automatically holds sprint", Category.MOVEMENT); }
        @Override
        public void onTick() {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player != null && client.options.sprintKey.isPressed()) {
                client.player.setSprinting(true);
            }
        }
    }

    public static class SmoothZoomModule extends Module {
        public static boolean active = false;
        public SmoothZoomModule() { super("Smooth Zoom", "C-Key FOV camera zoom", Category.MECHANICS); }
        @Override
        public void onTick() { active = isEnabled() && GalaxyClient.INSTANCE.zoomKey.isPressed(); }
    }

    public static class FullbrightModule extends Module {
        public FullbrightModule() { super("Fullbright", "Permanent night vision", Category.VISUALS); }
    }

    public static class NoHurtCamModule extends Module {
        public NoHurtCamModule() { super("No-Hurt-Cam", "Disables camera shake on damage", Category.MECHANICS); }
    }

    public static class CustomCrosshairModule extends Module {
        public CustomCrosshairModule() { super("Custom Crosshair", "Replaces vanilla crosshair", Category.VISUALS); }
        @Override
        public void onRenderHUD(DrawContext context, float tickDelta) {
            MinecraftClient client = MinecraftClient.getInstance();
            int cx = client.getWindow().getScaledWidth() / 2;
            int cy = client.getWindow().getScaledHeight() / 2;
            context.fill(cx - 4, cy, cx + 5, cy + 1, 0xFF00FFCC);
            context.fill(cx, cy - 4, cx + 1, cy + 5, 0xFF00FFCC);
        }
    }

    public static class HUDManager {
        public static void init() {}

        public static void render(DrawContext context, float tickDelta) {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.options.hudHidden || client.player == null) return;

            for (Module m : ModuleManager.getModules()) {
                if (m.isEnabled()) m.onRenderHUD(context, tickDelta);
            }

            render12HourClock(context, client);
            renderFPSAndPing(context, client);
            renderCompassTape(context, client);
            renderKeystrokes(context, client);
            renderArmorView(context, client);
            renderPotionStatus(context, client);
        }

        private static void render12HourClock(DrawContext context, MinecraftClient client) {
            String timeString = LocalTime.now().format(DateTimeFormatter.ofPattern("hh:mm:ss a"));
            drawHudCard(context, client.textRenderer, "TIME", timeString, 10, 10);
        }

        private static void renderFPSAndPing(DrawContext context, MinecraftClient client) {
            int fps = client.getCurrentFps();
            int ping = 0;
            if (client.getNetworkHandler() != null && client.player != null) {
                PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
                if (entry != null) ping = entry.getLatency();
            }
            drawHudCard(context, client.textRenderer, "PERF", fps + " FPS | " + ping + "ms", 10, 32);
        }

        private static void renderCompassTape(DrawContext context, MinecraftClient client) {
            int cx = client.getWindow().getScaledWidth() / 2;
            int y = 12;
            float yaw = MathHelper.wrapDegrees(client.player.getYaw());
            RenderUtils.drawFrostedGlass(context, cx - 60, y, 120, 16);
            String[] dirs = {"N", "E", "S", "W"};
            int dirIdx = Math.round(((yaw + 180) % 360) / 90.0f) % 4;
            context.drawCenteredTextWithShadow(client.textRenderer, Text.literal("• " + dirs[dirIdx] + " •"), cx, y + 4, 0x00FFCC);
        }

        private static void renderKeystrokes(DrawContext context, MinecraftClient client) {
            int startX = client.getWindow().getScaledWidth() - 72;
            int startY = client.getWindow().getScaledHeight() - 80;
            boolean w = client.options.forwardKey.isPressed();
            boolean a = client.options.leftKey.isPressed();
            boolean s = client.options.backKey.isPressed();
            boolean d = client.options.rightKey.isPressed();
            boolean lmb = client.options.attackKey.isPressed();
            boolean rmb = client.options.useKey.isPressed();

            drawKey(context, client.textRenderer, "W", startX + 22, startY, 20, 20, w);
            drawKey(context, client.textRenderer, "A", startX, startY + 22, 20, 20, a);
            drawKey(context, client.textRenderer, "S", startX + 22, startY + 22, 20, 20, s);
            drawKey(context, client.textRenderer, "D", startX + 44, startY + 22, 20, 20, d);
            drawKey(context, client.textRenderer, "LMB", startX, startY + 44, 31, 18, lmb);
            drawKey(context, client.textRenderer, "RMB", startX + 33, startY + 44, 31, 18, rmb);
        }

        private static void renderArmorView(DrawContext context, MinecraftClient client) {
            int x = client.getWindow().getScaledWidth() / 2 + 95;
            int y = client.getWindow().getScaledHeight() - 22;
            EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND};
            for (EquipmentSlot slot : slots) {
                ItemStack stack = client.player.getEquippedStack(slot);
                if (!stack.isEmpty()) {
                    context.drawItem(stack, x, y);
                    context.drawItemInSlot(client.textRenderer, stack, x, y);
                    if (stack.isDamageable()) {
                        int dur = stack.getMaxDamage() - stack.getDamage();
                        context.getMatrices().push();
                        context.getMatrices().scale(0.5f, 0.5f, 0.5f);
                        context.drawTextWithShadow(client.textRenderer, dur + "", (x + 1) * 2, (y - 8) * 2, 0xFFFFFF);
                        context.getMatrices().pop();
                    }
                    x += 18;
                }
            }
        }

        private static void renderPotionStatus(DrawContext context, MinecraftClient client) {
            Collection<StatusEffectInstance> effects = client.player.getStatusEffects();
            int y = 55;
            for (StatusEffectInstance effect : effects) {
                String duration = String.format("%d:%02d", effect.getDuration() / 1200, (effect.getDuration() % 1200) / 20);
                String name = Text.translatable(effect.getEffectType().getTranslationKey()).getString();
                RenderUtils.drawFrostedGlass(context, 10, y, 110, 18);
                context.drawTextWithShadow(client.textRenderer, name + " " + duration, 14, y + 5, 0x00FFCC);
                y += 22;
            }
        }

        private static void drawHudCard(DrawContext context, TextRenderer font, String label, String value, int x, int y) {
            RenderUtils.drawFrostedGlass(context, x, y, 120, 18);
            context.drawTextWithShadow(font, label, x + 6, y + 5, 0x9999FF);
            context.drawTextWithShadow(font, value, x + 42, y + 5, 0xFFFFFF);
        }

        private static void drawKey(DrawContext context, TextRenderer font, String key, int x, int y, int w, int h, boolean pressed) {
            int bg = pressed ? 0xDD00FFCC : 0x8812121E;
            int textCol = pressed ? 0x000000 : 0xFFFFFF;
            RenderUtils.drawRoundedRect(context, x, y, w, h, 3, bg);
            context.drawCenteredTextWithShadow(font, key, x + w / 2, y + (h / 2) - 4, textCol);
        }
    }

    public static class ClickGUI extends Screen {
        private Category selectedCategory = Category.COMBAT;
        public ClickGUI() { super(Text.literal("Galaxy Client ClickGUI")); }

        @Override
        public void render(DrawContext context, int mouseX, int mouseY, float delta) {
            renderBackground(context, mouseX, mouseY, delta);
            int x = (this.width - 360) / 2;
            int y = (this.height - 220) / 2;
            RenderUtils.drawFrostedGlass(context, x, y, 360, 220);

            int catY = y + 15;
            for (Category cat : Category.values()) {
                boolean isSelected = cat == selectedCategory;
                int color = isSelected ? 0x00FFCC : 0xAAAAAA;
                if (isSelected) RenderUtils.drawRoundedRect(context, x + 8, catY - 2, 75, 18, 4, 0x3300FFCC);
                context.drawTextWithShadow(this.textRenderer, cat.name, x + 15, catY, color);
                catY += 24;
            }

            context.fill(x + 90, y + 10, x + 91, y + 210, 0x33FFFFFF);

            int modY = y + 15;
            for (Module mod : ModuleManager.getModulesByCategory(selectedCategory)) {
                RenderUtils.drawRoundedRect(context, x + 100, modY, 245, 26, 4, 0x44000000);
                context.drawTextWithShadow(this.textRenderer, mod.getName(), x + 110, modY + 5, 0xFFFFFF);
                context.drawTextWithShadow(this.textRenderer, mod.getDescription(), x + 110, modY + 15, 0x777777);
                int toggleBg = mod.isEnabled() ? 0xFF00FFCC : 0xFF444455;
                RenderUtils.drawRoundedRect(context, x + 315, modY + 6, 22, 12, 6, toggleBg);
                modY += 30;
            }
            super.render(context, mouseX, mouseY, delta);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            int x = (this.width - 360) / 2;
            int y = (this.height - 220) / 2;
            if (button == 0) {
                int catY = y + 15;
                for (Category cat : Category.values()) {
                    if (mouseX >= x + 8 && mouseX <= x + 83 && mouseY >= catY - 2 && mouseY <= catY + 16) {
                        selectedCategory = cat;
                        return true;
                    }
                    catY += 24;
                }

                int modY = y + 15;
                for (Module mod : ModuleManager.getModulesByCategory(selectedCategory)) {
                    if (mouseX >= x + 100 && mouseX <= x + 345 && mouseY >= modY && mouseY <= modY + 26) {
                        mod.toggle();
                        return true;
                    }
                    modY += 30;
                }
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public boolean shouldPause() { return false; }
    }

    @Mixin(TitleScreen.class)
    public static class TitleScreenMixin extends Screen {
        protected TitleScreenMixin(Text title) { super(title); }

        @Inject(method = "render", at = @At("HEAD"), cancellable = true)
        public void renderCustomMainMenu(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
            ci.cancel();
            RenderUtils.drawGalaxyBackground(context, this.width, this.height, delta);

            context.getMatrices().push();
            context.getMatrices().scale(2.5f, 2.5f, 2.5f);
            context.drawCenteredTextWithShadow(this.textRenderer, CLIENT_NAME, (int) (this.width / 5.0f), (int) (this.height / 5.0f) - 20, 0x00FFCC);
            context.getMatrices().pop();

            int centerX = this.width / 2;
            int startY = this.height / 2 - 10;

            drawCustomButton(context, "Singleplayer", centerX - 80, startY, 160, 20, mouseX, mouseY, () -> {
                this.client.setScreen(new net.minecraft.client.gui.screen.world.SelectWorldScreen(this));
            });
            drawCustomButton(context, "Multiplayer", centerX - 80, startY + 26, 160, 20, mouseX, mouseY, () -> {
                this.client.setScreen(new net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen(this));
            });
            drawCustomButton(context, "Options", centerX - 80, startY + 52, 160, 20, mouseX, mouseY, () -> {
                this.client.setScreen(new net.minecraft.client.gui.screen.option.OptionsScreen(this, this.client.options));
            });
            drawCustomButton(context, "Quit Game", centerX - 80, startY + 78, 160, 20, mouseX, mouseY, () -> {
                this.client.scheduleStop();
            });
        }

        private void drawCustomButton(DrawContext context, String text, int x, int y, int w, int h, int mouseX, int mouseY, Runnable action) {
            boolean hovered = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
            int bg = hovered ? 0xDD00FFCC : 0xAA12121E;
            int textCol = hovered ? 0x000000 : 0xFFFFFF;

            RenderUtils.drawRoundedRect(context, x, y, w, h, 4, bg);
            context.drawCenteredTextWithShadow(this.textRenderer, text, x + w / 2, y + 6, textCol);

            if (hovered && GLFW.glfwGetMouseButton(MinecraftClient.getInstance().getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_1) == GLFW.GLFW_PRESS) {
                action.run();
            }
        }
    }

    @Mixin(InGameHud.class)
    public static class InGameHudMixin {
        @Inject(method = "render", at = @At("TAIL"))
        public void renderGalaxyHUD(DrawContext context, float tickDelta, CallbackInfo ci) {
            HUDManager.render(context, tickDelta);
        }
    }
}
