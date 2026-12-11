package com.example.rarityfx;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.BiPredicate;

public class RarityFxClient implements ClientModInitializer {

    // ================= animation styles =================
    enum Pat { NONE, BURST, FOUNTAIN, RAIN, SPIRAL, ORBIT, RISE, SNOW, IMPLODE, CROSS }

    static final class S {
        String label; int power; Pat pat; int count; float dur, scale, flash, shake;
        int glow, rings, beams, sound; boolean rainbow; int[] pal;
    }

    /** glow: 0 none, 1 solid edge glow, 2 rainbow edge glow, 3 fast pulse. sound: 0 none, 1 orb, 2 levelup, 3 big. */
    static S s(String label, int power, Pat pat, int count, float dur, float scale, int glow, int rings,
               int beams, float flash, float shake, boolean rainbow, int sound, int... pal) {
        S x = new S();
        x.label = label; x.power = power; x.pat = pat; x.count = count; x.dur = dur; x.scale = scale;
        x.glow = glow; x.rings = rings; x.beams = beams; x.flash = flash; x.shake = shake;
        x.rainbow = rainbow; x.sound = sound; x.pal = pal;
        return x;
    }

    // ================= rarity rules =================
    record Rule(BiPredicate<String, ItemStack> match, int style) { }

    static final List<S> STYLES = new ArrayList<>();
    static final List<Rule> RULES = new ArrayList<>();

    static BiPredicate<String, ItemStack> k(String... keys) {
        return (p, st) -> { for (String key : keys) if (p.contains(key)) return true; return false; };
    }

    static boolean ends(String p, String... suf) {
        for (String x : suf) if (p.endsWith(x)) return true;
        return false;
    }

    static BiPredicate<String, ItemStack> gear(String prefix, boolean armor) {
        return (p, st) -> p.startsWith(prefix) && (armor
                ? ends(p, "_helmet", "_chestplate", "_leggings", "_boots", "_horse_armor", "_nautilus_armor")
                : ends(p, "_sword", "_pickaxe", "_axe", "_shovel", "_hoe", "_spear"));
    }

    /** Registers a style. Rules are checked in the order they are registered (first match wins). */
    static void reg(BiPredicate<String, ItemStack> match, S style) {
        STYLES.add(style);
        RULES.add(new Rule(match, STYLES.size() - 1));
    }

    static void base(S style) { STYLES.add(style); }

    static {
        // ---- 0-4: base tiers (used as fallback by vanilla rarity; 4 is only shown by /rarityfx test 4) ----
        base(s("COMMON", 0, Pat.NONE, 0, 0.9f, 1.0f, 0, 0, 0, 0, 0, false, 0, 0xAAAAAA));
        base(s("UNCOMMON", 1, Pat.BURST, 14, 1.3f, 1.25f, 0, 0, 0, 0, 0, false, 1, 0xFFFF55, 0xFFFFFF));
        base(s("RARE", 2, Pat.BURST, 40, 1.8f, 1.5f, 1, 0, 0, 0, 0, false, 1, 0x55FFFF, 0xFFFFFF, 0x5555FF));
        base(s("EPIC", 3, Pat.BURST, 90, 2.4f, 1.75f, 1, 1, 0, 0, 0, false, 2, 0xFF55FF, 0x55FFFF, 0xFFFFFF, 0xFFD700));
        base(s("LEGENDARY", 4, Pat.BURST, 220, 3.4f, 2.0f, 2, 3, 12, 1f, 3, true, 3, 0xFFAA00));

        // ---- LEGENDARY-class (specific items first) ----
        reg(k("netherite_scrap", "ancient_debris"), s("SCRAP", 3, Pat.RISE, 80, 2.2f, 1.7f, 1, 0, 0, 0, 0, false, 2, 0x8A5A44, 0x3A2A22, 0xFF6A00));
        reg(gear("netherite_", true), s("NETHERITE AEGIS", 4, Pat.ORBIT, 200, 3.2f, 2.1f, 3, 3, 8, 0.6f, 3, false, 3, 0x4A3B52, 0xFF3300, 0xAA00FF));
        reg(gear("netherite_", false), s("NETHERITE BLADE", 4, Pat.CROSS, 200, 3.2f, 2.1f, 3, 3, 8, 0.6f, 3, false, 3, 0x2A2A2A, 0xFF3300, 0xFFAA00));
        reg(k("netherite"), s("NETHERITE", 4, Pat.IMPLODE, 160, 3.0f, 2.0f, 3, 2, 6, 0.5f, 2, false, 3, 0x4A3B52, 0xFF3300, 0xFFFFFF));
        reg(k("totem"), s("TOTEM", 4, Pat.SPIRAL, 220, 3.4f, 2.1f, 1, 3, 6, 0.6f, 2, false, 3, 0x44FF44, 0xFFD700, 0xFFFFFF));
        reg(k("elytra"), s("WINGS", 4, Pat.RISE, 200, 3.2f, 2.0f, 2, 2, 4, 0.5f, 1, false, 3, 0xCFE8FF, 0xFFFFFF, 0xB57BFF));
        reg(k("nether_star"), s("NOVA", 4, Pat.BURST, 260, 3.5f, 2.2f, 2, 3, 12, 0.9f, 3, true, 3, 0xFFFFFF));
        reg(k("enchanted_golden_apple"), s("GOD APPLE", 4, Pat.SPIRAL, 240, 3.4f, 2.1f, 2, 3, 12, 0.7f, 2, true, 3, 0xFFD700));
        reg(k("dragon_egg", "dragon_head"), s("DRAGON", 4, Pat.IMPLODE, 240, 3.6f, 2.2f, 3, 3, 10, 0.8f, 3, false, 3, 0xAA00FF, 0xFF55FF, 0x6600AA));
        reg(k("beacon"), s("BEACON", 4, Pat.RISE, 120, 3.0f, 2.0f, 1, 3, 16, 0.5f, 0, false, 3, 0x7FFFFF, 0xFFFFFF, 0x00BFFF));
        reg(k("trident"), s("STORM", 4, Pat.RAIN, 200, 3.0f, 2.0f, 3, 2, 6, 0.8f, 2, false, 3, 0x66CCFF, 0xFFFFFF, 0xFFFF66));
        reg(k("mace"), s("CRUSH", 4, Pat.BURST, 200, 3.0f, 2.0f, 1, 3, 0, 0.5f, 3, false, 3, 0xBBBBBB, 0xFFFFFF, 0xFF8800));
        reg(k("end_crystal"), s("CRYSTAL", 4, Pat.BURST, 180, 3.0f, 2.0f, 2, 2, 6, 0.6f, 2, false, 3, 0xFF55FF, 0xFFFFFF));

        // ---- EPIC-class ----
        reg(gear("diamond_", true), s("DIAMOND AEGIS", 3, Pat.ORBIT, 110, 2.4f, 1.8f, 3, 2, 0, 0, 0, false, 2, 0x4DEEEA, 0x1FB5C9, 0xFFFFFF));
        reg(gear("diamond_", false), s("DIAMOND BLADE", 3, Pat.CROSS, 120, 2.3f, 1.8f, 1, 1, 2, 0.3f, 1, false, 2, 0x4DEEEA, 0xFFFFFF));
        reg(k("diamond"), s("DIAMOND", 3, Pat.BURST, 110, 2.3f, 1.8f, 1, 2, 0, 0.3f, 0, false, 2, 0x4DEEEA, 0xFFFFFF, 0x00AAFF));
        reg(k("golden_apple"), s("DIVINE APPLE", 3, Pat.SPIRAL, 90, 2.2f, 1.7f, 1, 1, 0, 0, 0, false, 2, 0xFFD700, 0xFFFFFF));
        reg(k("emerald"), s("EMERALD", 3, Pat.CROSS, 80, 2.0f, 1.6f, 1, 1, 0, 0, 0, false, 2, 0x00E070, 0xA0FFC0));
        reg(k("obsidian"), s("OBSIDIAN", 3, Pat.IMPLODE, 80, 2.1f, 1.6f, 3, 1, 0, 0, 0, false, 2, 0x5A00B0, 0x2A0050, 0xFFFFFF));
        reg(k("enchanted_book"), s("ARCANE", 3, Pat.ORBIT, 70, 2.2f, 1.6f, 1, 1, 0, 0, 0, false, 2, 0xFF55FF, 0x7755FF, 0xFFFFFF));
        reg(k("blaze", "fire_charge", "lava_bucket"), s("INFERNO", 3, Pat.FOUNTAIN, 70, 2.0f, 1.6f, 1, 1, 0, 0, 1, false, 2, 0xFF6A00, 0xFFCC00, 0xFF2200));
        reg(k("shulker"), s("SHULKER", 3, Pat.ORBIT, 90, 2.3f, 1.7f, 1, 1, 0, 0, 0, false, 2, 0xCE93D8, 0xFFE0FF));
        reg(k("heart_of_the_sea"), s("ABYSS", 3, Pat.SPIRAL, 90, 2.3f, 1.7f, 1, 2, 0, 0, 0, false, 2, 0x2F6BFF, 0x00D0FF));
        reg(k("spawner"), s("SPAWNER", 3, Pat.CROSS, 80, 2.2f, 1.7f, 3, 1, 0, 0.3f, 0, false, 2, 0xFF2222, 0x222222));
        reg(k("skull", "_head"), s("SKULL", 3, Pat.RISE, 90, 2.3f, 1.7f, 1, 0, 0, 0, 0, false, 2, 0x222222, 0xAAAAAA, 0xFF2222));

        // ---- RARE-class ----
        reg(k("ender_pearl", "ender_eye"), s("VOID PEARL", 2, Pat.IMPLODE, 40, 1.6f, 1.4f, 1, 0, 0, 0, 0, false, 1, 0x9B30FF, 0x00FFAA));
        reg(k("gunpowder", "tnt", "firework"), s("BOOM", 2, Pat.BURST, 60, 1.5f, 1.5f, 0, 0, 0, 0.35f, 2, false, 1, 0xFF8800, 0xFFDD00, 0x555555));
        reg(k("gold"), s("GILT", 2, Pat.FOUNTAIN, 40, 1.6f, 1.4f, 1, 0, 0, 0, 0, false, 1, 0xFFD700, 0xFFF2A0));
        reg(k("amethyst"), s("AMETHYST", 2, Pat.ORBIT, 32, 1.6f, 1.4f, 1, 0, 0, 0, 0, false, 1, 0xB57BFF, 0xE0B0FF));
        reg(k("glowstone", "glow_"), s("GLOW", 2, Pat.BURST, 36, 1.5f, 1.4f, 3, 0, 0, 0, 0, false, 1, 0xFFE066, 0xFFAA00));
        reg((p, st) -> p.equals("ice") || p.endsWith("_ice") || p.contains("snow"),
                s("FROST", 2, Pat.SNOW, 50, 1.8f, 1.4f, 1, 0, 0, 0, 0, false, 1, 0xAEEBFF, 0xFFFFFF));
        reg(k("prismarine", "sea_lantern", "nautilus", "sponge", "conduit"),
                s("TIDAL", 2, Pat.SPIRAL, 40, 1.7f, 1.4f, 0, 1, 0, 0, 0, false, 1, 0x30E0C0, 0x2090FF));
        reg(k("experience_bottle"), s("XP SURGE", 2, Pat.RISE, 45, 1.7f, 1.4f, 0, 0, 0, 0, 0, false, 1, 0x7CFF2A, 0xE8FF6A));
        reg(k("music_disc", "disc_fragment"), s("MELODY", 2, Pat.ORBIT, 45, 1.8f, 1.4f, 2, 0, 0, 0, 0, true, 1, 0xFFFFFF));
        reg(k("potion"), s("BREW", 2, Pat.RISE, 40, 1.7f, 1.4f, 1, 0, 0, 0, 0, false, 1, 0xFF77DD, 0xAA55FF));
        reg(k("spawn_egg"), s("PARTY", 2, Pat.RAIN, 70, 2.0f, 1.5f, 2, 0, 0, 0, 0, true, 1, 0xFFFFFF));
        reg((p, st) -> st.isEnchanted(), s("SHIMMER", 2, Pat.ORBIT, 50, 1.9f, 1.5f, 2, 0, 0, 0, 0, false, 1, 0xC8A2FF, 0xFFFFFF));

        // ---- UNCOMMON-class ----
        reg(k("redstone"), s("REDSTONE", 1, Pat.SPIRAL, 22, 1.3f, 1.2f, 3, 0, 0, 0, 0, false, 1, 0xFF2222, 0xAA0000));
        reg(k("lapis"), s("LAPIS", 1, Pat.ORBIT, 18, 1.3f, 1.2f, 0, 0, 0, 0, 0, false, 1, 0x2B4BFF, 0x6A8CFF));
        reg(k("iron"), s("IRON", 1, Pat.CROSS, 16, 1.2f, 1.15f, 0, 0, 0, 0, 0, false, 1, 0xD8D8D8, 0xFFFFFF));
        reg(k("copper"), s("COPPER", 1, Pat.BURST, 18, 1.2f, 1.15f, 0, 0, 0, 0, 0, false, 1, 0xE07B39, 0x56C4A6));
        reg(k("quartz"), s("QUARTZ", 1, Pat.SNOW, 20, 1.3f, 1.2f, 0, 0, 0, 0, 0, false, 1, 0xFFFFFF, 0xF0E6DC));
        reg(k("slime", "honey", "magma_cream"), s("GOO", 1, Pat.FOUNTAIN, 18, 1.2f, 1.2f, 0, 0, 0, 0, 0, false, 1, 0x7CFF4D, 0xCFFF9A));
        reg(k("nether_wart", "crimson", "warped", "shroomlight", "soul_"), s("NETHER GROWTH", 1, Pat.RISE, 20, 1.3f, 1.2f, 0, 0, 0, 0, 0, false, 1, 0xCC2244, 0x22AAAA));
        reg(k("coal", "charcoal"), s("EMBER", 1, Pat.RISE, 16, 1.2f, 1.1f, 0, 0, 0, 0, 0, false, 0, 0x333333, 0xFF6A00));

        // ---- COMMON-class (checked last so "redstone"/"glowstone" etc. don't fall into DUST) ----
        reg(k("rotten_flesh", "bone", "string", "spider_eye", "arrow", "feather", "leather"),
                s("GRIME", 0, Pat.SNOW, 8, 1.0f, 1.0f, 0, 0, 0, 0, 0, false, 0, 0x6B6B3B, 0x8A8A4A));
        reg(k("bread", "apple", "carrot", "potato", "beef", "porkchop", "chicken", "mutton", "rabbit", "cod",
                "salmon", "cookie", "melon_slice", "berries", "pie", "stew", "soup", "cake", "cooked"),
                s("SNACK", 0, Pat.FOUNTAIN, 10, 1.0f, 1.0f, 0, 0, 0, 0, 0, false, 0, 0xFFAA55, 0xFFDD88));
        reg((p, st) -> k("log", "planks", "stick", "wood").test(p, st) && !p.contains("blog"),
                s("TIMBER", 0, Pat.BURST, 8, 0.9f, 1.0f, 0, 0, 0, 0, 0, false, 0, 0xA0724A, 0x6B4A2B));
        reg(k("seeds", "sapling", "wheat", "grass", "fern", "flower", "leaves", "vine", "tulip", "dandelion", "poppy"),
                s("SPROUT", 0, Pat.RISE, 10, 1.0f, 1.0f, 0, 0, 0, 0, 0, false, 0, 0x55FF55, 0x00AA00));
        reg(k("dirt", "gravel", "sand", "cobble", "stone", "netherrack", "deepslate", "andesite", "diorite",
                "granite", "clay", "tuff", "mud"),
                s("DUST", 0, Pat.SNOW, 8, 1.0f, 1.0f, 0, 0, 0, 0, 0, false, 0, 0x9E9E9E, 0xBDBDBD));
    }

    static int styleFor(ItemStack s) {
        String p = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
        for (Rule r : RULES) if (r.match().test(p, s)) return r.style();
        return Math.min(3, s.getRarity().ordinal()); // fallback: vanilla rarity -> styles 0..3
    }

    // ================= effect state =================
    static final class P { float ox, oy, vx, vy, g, size, life, ang0, omega, r0; int kind, rgb; }

    static final class Fx {
        long start; S st; ItemStack stack; String name;
        List<P> ps = new ArrayList<>();
    }

    static final Random RNG = new Random();
    static volatile Fx current;
    static boolean enabled = true;
    static boolean sound = true;
    static long lastWeak = 0;

    static Player lastPlayer;
    static Map<Item, Integer> lastInv = new HashMap<>();
    static Set<Item> lastNearbyDrops = new HashSet<>();

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(RarityFxClient::tick);

        HudElementRegistry.attachElementAfter(
                VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath("rarityfx", "overlay"),
                (graphics, deltaTracker) -> render(graphics));

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) ->
                dispatcher.register(ClientCommandManager.literal("rarityfx")
                        .then(ClientCommandManager.literal("toggle").executes(c -> {
                            enabled = !enabled;
                            c.getSource().sendFeedback(Component.literal("Rarity FX " + (enabled ? "on" : "off")));
                            return 1;
                        }))
                        .then(ClientCommandManager.literal("sound").executes(c -> {
                            sound = !sound;
                            c.getSource().sendFeedback(Component.literal("Rarity FX sound " + (sound ? "on" : "off")));
                            return 1;
                        }))
                        // list every style with its number
                        .then(ClientCommandManager.literal("styles").executes(c -> {
                            StringBuilder sb = new StringBuilder();
                            for (int i = 0; i < STYLES.size(); i++) {
                                sb.append(i).append(":").append(STYLES.get(i).label).append("  ");
                                if (i % 6 == 5 || i == STYLES.size() - 1) {
                                    c.getSource().sendFeedback(Component.literal(sb.toString()));
                                    sb.setLength(0);
                                }
                            }
                            return 1;
                        }))
                        // preview style N using the item in your hand (diamond if empty): /rarityfx style 0..54
                        .then(ClientCommandManager.literal("style")
                                .then(ClientCommandManager.argument("n", IntegerArgumentType.integer(0, 200))
                                        .executes(c -> {
                                            int n = IntegerArgumentType.getInteger(c, "n");
                                            if (n >= STYLES.size()) {
                                                c.getSource().sendFeedback(Component.literal("Max style is " + (STYLES.size() - 1)));
                                                return 0;
                                            }
                                            Minecraft mc = Minecraft.getInstance();
                                            ItemStack held = mc.player == null ? ItemStack.EMPTY : mc.player.getMainHandItem();
                                            trigger(held.isEmpty() ? new ItemStack(Items.DIAMOND) : held.copyWithCount(1), n);
                                            return 1;
                                        })))
                        // shows which style your held item would get
                        .then(ClientCommandManager.literal("which").executes(c -> {
                            Minecraft mc = Minecraft.getInstance();
                            ItemStack held = mc.player == null ? ItemStack.EMPTY : mc.player.getMainHandItem();
                            if (held.isEmpty()) return 0;
                            int n = styleFor(held);
                            c.getSource().sendFeedback(Component.literal("Style " + n + ": " + STYLES.get(n).label));
                            return 1;
                        }))));
    }

    // ================= pickup detection (no mixin) =================
    static void tick(Minecraft mc) {
        Player p = mc.player;
        if (p == null || mc.level == null) { lastPlayer = null; return; }

        Map<Item, Integer> inv = new HashMap<>();
        Map<Item, ItemStack> sample = new HashMap<>();
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.isEmpty()) continue;
            inv.merge(s.getItem(), s.getCount(), Integer::sum);
            sample.putIfAbsent(s.getItem(), s);
        }

        if (p == lastPlayer && mc.screen == null && enabled) {
            ItemStack best = null;
            int bestStyle = -1, bestPower = -1;
            for (Map.Entry<Item, Integer> e : inv.entrySet()) {
                int before = lastInv.getOrDefault(e.getKey(), 0);
                if (e.getValue() > before && lastNearbyDrops.contains(e.getKey())) {
                    ItemStack s = sample.get(e.getKey());
                    int st = styleFor(s);
                    if (STYLES.get(st).power > bestPower) { bestPower = STYLES.get(st).power; bestStyle = st; best = s; }
                }
            }
            if (best != null) trigger(best.copyWithCount(1), bestStyle);
        }

        Set<Item> nearby = new HashSet<>();
        for (ItemEntity ie : mc.level.getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(4.0))) {
            nearby.add(ie.getItem().getItem());
        }
        lastPlayer = p;
        lastInv = inv;
        lastNearbyDrops = nearby;
    }

    // ================= trigger / spawn =================
    static void trigger(ItemStack stack, int styleIdx) {
        Minecraft mc = Minecraft.getInstance();
        S st = STYLES.get(styleIdx);
        long now = System.currentTimeMillis();

        Fx cur = current;
        if (cur != null && now - cur.start < cur.st.dur * 1000f && cur.st.power > st.power) return;
        if (st.power == 0) {
            if (now - lastWeak < 600) return;
            lastWeak = now;
        }

        Fx fx = new Fx();
        fx.start = now;
        fx.st = st;
        fx.stack = stack;
        fx.name = stack.getHoverName().getString();

        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        spawn(fx, st, w, h, w / 2f, st.power == 0 ? h - 70 : h / 3f);
        current = fx;

        if (sound && st.sound > 0) {
            SoundEvent se = switch (st.sound) {
                case 1 -> SoundEvents.EXPERIENCE_ORB_PICKUP;
                case 2 -> SoundEvents.PLAYER_LEVELUP;
                default -> SoundEvents.UI_TOAST_CHALLENGE_COMPLETE;
            };
            float pitch = st.sound == 1 ? 1.0f + st.power * 0.2f : 1.0f;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(se, pitch, st.sound >= 2 ? 1.0f : 0.5f));
        }
    }

    static int hue(float h) { return Color.HSBtoRGB(((h % 1f) + 1f) % 1f, 0.7f, 1f) & 0xFFFFFF; }

    static void spawn(Fx fx, S st, int w, int h, float ox, float oy) {
        for (int i = 0; i < st.count; i++) {
            P q = new P();
            q.rgb = st.rainbow ? hue(RNG.nextFloat()) : st.pal[RNG.nextInt(st.pal.length)];
            q.size = 2 + (st.power >= 3 && RNG.nextBoolean() ? 1 : 0);
            float dur = st.dur;
            switch (st.pat) {
                case BURST -> {
                    double a = RNG.nextDouble() * Math.PI * 2;
                    float sp = 100 + RNG.nextFloat() * (150 + st.count);
                    q.ox = ox; q.oy = oy; q.vx = (float) Math.cos(a) * sp; q.vy = (float) Math.sin(a) * sp - 40;
                    q.g = 160; q.life = dur * (0.45f + RNG.nextFloat() * 0.35f);
                }
                case FOUNTAIN -> {
                    double a = Math.toRadians(-90 + (RNG.nextFloat() - 0.5f) * 70);
                    float sp = 180 + RNG.nextFloat() * 200;
                    q.ox = ox; q.oy = oy + 20; q.vx = (float) Math.cos(a) * sp; q.vy = (float) Math.sin(a) * sp;
                    q.g = 420; q.life = dur * (0.5f + RNG.nextFloat() * 0.3f);
                }
                case RAIN -> {
                    q.ox = RNG.nextFloat() * w; q.oy = -10 - RNG.nextFloat() * 60;
                    q.vx = (RNG.nextFloat() - 0.5f) * 30; q.vy = 120 + RNG.nextFloat() * 140;
                    q.life = dur * (0.6f + RNG.nextFloat() * 0.35f);
                }
                case SPIRAL -> {
                    q.kind = 1; q.ox = ox; q.oy = oy; q.ang0 = RNG.nextFloat() * 6.283f;
                    q.omega = (RNG.nextBoolean() ? 1 : -1) * (3 + RNG.nextFloat() * 3);
                    q.vx = 60 + RNG.nextFloat() * 160; q.life = dur * (0.5f + RNG.nextFloat() * 0.3f);
                }
                case ORBIT -> {
                    q.kind = 2; q.ox = ox; q.oy = oy; q.ang0 = RNG.nextFloat() * 6.283f;
                    q.omega = 2 + RNG.nextFloat() * 2; q.r0 = 40 + RNG.nextFloat() * 70;
                    q.life = dur * (0.6f + RNG.nextFloat() * 0.35f);
                }
                case RISE -> {
                    q.ox = RNG.nextFloat() * w; q.oy = h + 10;
                    q.vx = (RNG.nextFloat() - 0.5f) * 20; q.vy = -(60 + RNG.nextFloat() * 130);
                    q.life = dur * (0.6f + RNG.nextFloat() * 0.35f);
                }
                case SNOW -> {
                    q.kind = 3; q.ox = RNG.nextFloat() * w; q.oy = -10 - RNG.nextFloat() * 50; q.ang0 = RNG.nextFloat() * 6.283f;
                    q.vx = (RNG.nextFloat() - 0.5f) * 20; q.vy = 40 + RNG.nextFloat() * 60;
                    q.life = dur * (0.7f + RNG.nextFloat() * 0.3f);
                }
                case IMPLODE -> {
                    q.kind = 4; q.ox = ox; q.oy = oy; q.ang0 = RNG.nextFloat() * 6.283f;
                    q.r0 = 150 + RNG.nextFloat() * 150; q.life = dur * (0.35f + RNG.nextFloat() * 0.2f);
                }
                case CROSS -> {
                    double a = RNG.nextInt(8) * Math.PI / 4;
                    float sp = 80 + RNG.nextFloat() * 320;
                    q.ox = ox; q.oy = oy; q.vx = (float) Math.cos(a) * sp; q.vy = (float) Math.sin(a) * sp;
                    q.life = dur * (0.4f + RNG.nextFloat() * 0.3f);
                }
                default -> { continue; }
            }
            fx.ps.add(q);
        }
        if (st.power >= 4) { // extra falling confetti for legendary styles
            for (int i = 0; i < 100; i++) {
                P q = new P();
                q.ox = RNG.nextFloat() * w; q.oy = -10 - RNG.nextFloat() * 40;
                q.vx = (RNG.nextFloat() - 0.5f) * 40; q.vy = 80 + RNG.nextFloat() * 140;
                q.size = 2 + RNG.nextInt(3); q.life = st.dur * (0.7f + RNG.nextFloat() * 0.3f);
                q.rgb = hue(RNG.nextFloat());
                fx.ps.add(q);
            }
        }
    }

    // ================= render =================
    static int argb(float a, int rgb) {
        int al = Math.max(0, Math.min(255, (int) (a * 255)));
        return (al << 24) | (rgb & 0xFFFFFF);
    }

    static void render(GuiGraphics g) {
        Fx fx = current;
        if (fx == null || !enabled) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;

        S st = fx.st;
        float t = (System.currentTimeMillis() - fx.start) / 1000f;
        if (t > st.dur) { current = null; return; }

        int w = g.guiWidth(), h = g.guiHeight();
        float k = t / st.dur;
        float fade = k < 0.7f ? 1f : Math.max(0f, (1f - k) / 0.3f);
        int c0 = st.pal[0];

        // flash
        if (st.flash > 0 && t < 0.3f) g.fill(0, 0, w, h, argb((1f - t / 0.3f) * st.flash, 0xFFFFFF));

        // beams from the top
        for (int i = 0; i < st.beams; i++) {
            float a = fade * (0.25f + 0.25f * (float) Math.sin(t * 6 + i));
            int col = st.rainbow ? hue(t * 0.5f + i / (float) st.beams) : st.pal[i % st.pal.length];
            int bx = (int) (w * (i + 0.5f) / st.beams);
            g.fillGradient(bx - 3, 0, bx + 3, h, argb(a, col), argb(0f, col));
        }

        // edge glow
        if (st.glow > 0) {
            float pulse = (0.6f + 0.4f * (float) Math.sin(t * (st.glow == 3 ? 10 : 6))) * fade;
            int col = (st.glow == 2 || st.rainbow) ? hue(t * 0.7f) : c0;
            for (int i = 0; i < 8; i++) {
                float a = pulse * (1f - i / 8f) * (st.power >= 3 ? 0.4f : 0.28f);
                int c = argb(a, col), th = 4, in = i * th;
                g.fill(in, in, w - in, in + th, c);
                g.fill(in, h - in - th, w - in, h - in, c);
                g.fill(in, in + th, in + th, h - in - th, c);
                g.fill(w - in - th, in + th, w - in, h - in - th, c);
            }
        }

        float cx = w / 2f, cy = st.power == 0 ? h - 70 : h / 3f;

        // shockwave rings
        for (int r = 0; r < st.rings; r++) {
            float rt = t - r * 0.25f;
            if (rt <= 0 || rt > 1.4f) continue;
            float rad = rt * 260f, a = (1f - rt / 1.4f) * 0.9f;
            int col = st.rainbow ? hue(t * 0.6f + r * 0.2f) : st.pal[r % st.pal.length];
            int dots = Math.max(40, (int) (rad / 2));
            for (int d = 0; d < dots; d++) {
                double ang = d * Math.PI * 2 / dots;
                int x = (int) (cx + Math.cos(ang) * rad), y = (int) (cy + Math.sin(ang) * rad);
                g.fill(x, y, x + 2, y + 2, argb(a, col));
            }
        }

        // particles
        for (P q : fx.ps) {
            if (t > q.life) continue;
            float x, y;
            switch (q.kind) {
                case 1 -> { float r = q.vx * t, a = q.ang0 + q.omega * t; x = q.ox + (float) Math.cos(a) * r; y = q.oy + (float) Math.sin(a) * r; }
                case 2 -> { float r = q.r0 * (1f + 0.15f * (float) Math.sin(t * 4)), a = q.ang0 + q.omega * t; x = q.ox + (float) Math.cos(a) * r; y = q.oy + (float) Math.sin(a) * r * 0.6f; }
                case 3 -> { x = q.ox + q.vx * t + (float) Math.sin(t * 3 + q.ang0) * 14f; y = q.oy + q.vy * t; }
                case 4 -> { float r = q.r0 * (1f - t / q.life); x = q.ox + (float) Math.cos(q.ang0) * r; y = q.oy + (float) Math.sin(q.ang0) * r; }
                default -> { x = q.ox + q.vx * t; y = q.oy + q.vy * t + 0.5f * q.g * t * t; }
            }
            float a = 1f - t / q.life;
            g.fill((int) x, (int) y, (int) (x + q.size), (int) (y + q.size), argb(a, q.rgb));
        }

        // item icon + text with pop-in scale and shake
        float pop = 1f + 0.6f * Math.max(0f, 1f - t * 6f);
        float s = st.scale * pop;
        float shx = 0, shy = 0;
        if (st.shake > 0 && t < 0.5f) {
            float m = (1f - t / 0.5f) * st.shake;
            shx = (RNG.nextFloat() - 0.5f) * 2 * m;
            shy = (RNG.nextFloat() - 0.5f) * 2 * m;
        }
        int nameColor = st.rainbow ? hue(t * 0.8f) : (st.power == 0 ? 0xDDDDDD : c0);

        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(cx + shx, cy + shy);
        pose.scale(s, s);
        g.renderItem(fx.stack, -8, -28);
        g.drawCenteredString(mc.font, Component.literal(fx.name), 0, -6, argb(fade, nameColor));
        if (st.power > 0) {
            g.drawCenteredString(mc.font, Component.literal("* " + st.label + " *"), 0, 6, argb(fade, st.rainbow ? nameColor : c0));
        }
        pose.popMatrix();
    }
}
