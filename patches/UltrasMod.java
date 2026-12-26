package kr.ultrasmod;

import kr.ultrasmod.block.SupporterFlagBlock;
import kr.ultrasmod.block.entity.FlagPoleBlockEntity;
import kr.ultrasmod.item.SupporterFlagControllerItem;
import kr.ultrasmod.item.SupporterSmokeItem;
import kr.ultrasmod.item.SupporterSoundItem;
import kr.ultrasmod.item.SupporterMegaphoneItem;
import kr.ultrasmod.item.SupporterCanvasItem;
import kr.ultrasmod.item.UltrasFanStandItem;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.DyedColorComponent;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.EulerAngle;
import net.minecraft.util.math.BlockPos;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.ActionResult;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public class UltrasMod implements ModInitializer {
    public static final String MOD_ID = "ultrasmod";

    private static final RegistryKey<ItemGroup> ULTRAS_GROUP_KEY =
            RegistryKey.of(RegistryKeys.ITEM_GROUP, id("ultras"));

    private static final Map<ServerWorld, Map<UUID, CheerState>> ACTIVE_SUPPORTERS = new WeakHashMap<>();

    private static final int CHEER_JUMP = 0;
    private static final int CHEER_SYNC_JUMP = 1;
    private static final int CHEER_SYNC_JUMP_HIGH = 2;
    private static final int CHEER_CLAP_2 = 3;
    private static final int CHEER_CLAP_3 = 4;
    private static final int CHEER_CLAP_4 = 5;
    private static final int CHEER_HANDS = 6;
    private static final int CHEER_MIXED = 7;
    private static final int CHEER_MEDIUM_FLAG = 8;
    public static final int CHEER_SPIN_FLAG = 9;

    private static final class CheerState {
        private final ArmorStandEntity stand;
        private final double baseY;
        private final long jumpPhaseOffset;
        // Stable per-stand assignment: 25% idle, 65% synchronized hop, 10% right-arm wave.
        private final int mixedRole;
        private int mode;

        // Cached values prevent redundant tracked-data and entity-position updates.
        private double lastY = Double.NaN;
        private float leftPitch = Float.NaN, leftYaw = Float.NaN, leftRoll = Float.NaN;
        private float rightPitch = Float.NaN, rightYaw = Float.NaN, rightRoll = Float.NaN;

        private CheerState(ArmorStandEntity stand, double baseY, int mode, long jumpPhaseOffset) {
            this.stand = stand;
            this.baseY = baseY;
            this.mode = mode;
            this.jumpPhaseOffset = jumpPhaseOffset;
            this.mixedRole = Math.floorMod(stand.getUuid().hashCode(), 20);
        }
    }

    // 10 animation updates per second instead of 20; vanilla interpolation smooths the movement.
    private static final long ANIMATION_UPDATE_INTERVAL = 2L;

    private static final long JUMP_CYCLE_TICKS = 14L;

    // 깃발은 약 3×3m, 걸개는 12×3칸으로 한 번에 펼쳐진다.
    public static final Block SUPPORTER_FLAG_BLOCK = registerCanvasBlock("supporter_flag",
            new SupporterFlagBlock(AbstractBlock.Settings.copy(Blocks.WHITE_WOOL)
                    .registryKey(RegistryKey.of(RegistryKeys.BLOCK, id("supporter_flag")))
                    .strength(0.7f).nonOpaque().noCollision()), 3, 3);
    public static final Block SUPPORTER_BANNER_BLOCK = registerCanvasBlock("supporter_banner",
            new SupporterFlagBlock(AbstractBlock.Settings.copy(Blocks.WHITE_WOOL)
                    .registryKey(RegistryKey.of(RegistryKeys.BLOCK, id("supporter_banner")))
                    .strength(0.7f).nonOpaque().noCollision(), false, null), 12, 3);

    // Compact 2m installed flags: each item has a fixed fabric color and no custom design slot.
    public static final Block SUPPORTER_FLAG_2M_GREEN = registerPresetFlagBlock("supporter_flag_2m_green", "green");
    public static final Block SUPPORTER_FLAG_2M_BLUE = registerPresetFlagBlock("supporter_flag_2m_blue", "blue");
    public static final Block SUPPORTER_FLAG_2M_RED = registerPresetFlagBlock("supporter_flag_2m_red", "red");
    public static final Block SUPPORTER_FLAG_2M_YELLOW = registerPresetFlagBlock("supporter_flag_2m_yellow", "yellow");
    public static final Block SUPPORTER_FLAG_2M_BLACK = registerPresetFlagBlock("supporter_flag_2m_black", "black");
    public static final Block SUPPORTER_FLAG_2M_WHITE = registerPresetFlagBlock("supporter_flag_2m_white", "white");
    public static final Block SUPPORTER_FLAG_2M_PURPLE = registerPresetFlagBlock("supporter_flag_2m_purple", "purple");
    public static final Block SUPPORTER_FLAG_2M_ORANGE = registerPresetFlagBlock("supporter_flag_2m_orange", "orange");

    // Full-size preset-color installed flags; the original Ultras flag keeps its custom art editor.
    public static final Block SUPPORTER_FLAG_LARGE_GREEN = registerLargePresetFlagBlock("supporter_flag_large_green", "green");
    public static final Block SUPPORTER_FLAG_LARGE_BLUE = registerLargePresetFlagBlock("supporter_flag_large_blue", "blue");
    public static final Block SUPPORTER_FLAG_LARGE_RED = registerLargePresetFlagBlock("supporter_flag_large_red", "red");
    public static final Block SUPPORTER_FLAG_LARGE_YELLOW = registerLargePresetFlagBlock("supporter_flag_large_yellow", "yellow");
    public static final Block SUPPORTER_FLAG_LARGE_BLACK = registerLargePresetFlagBlock("supporter_flag_large_black", "black");
    public static final Block SUPPORTER_FLAG_LARGE_WHITE = registerLargePresetFlagBlock("supporter_flag_large_white", "white");
    public static final Block SUPPORTER_FLAG_LARGE_PURPLE = registerLargePresetFlagBlock("supporter_flag_large_purple", "purple");
    public static final Block SUPPORTER_FLAG_LARGE_ORANGE = registerLargePresetFlagBlock("supporter_flag_large_orange", "orange");

    // Block entity state is attached to each tile; the renderer draws the full cloth from PART=0.
    public static final BlockEntityType<FlagPoleBlockEntity> FLAG_POLE_BLOCK_ENTITY = Registry.register(
            Registries.BLOCK_ENTITY_TYPE,
            id("flag_pole"),
            FabricBlockEntityTypeBuilder.create(FlagPoleBlockEntity::new,
                    SUPPORTER_FLAG_BLOCK, SUPPORTER_BANNER_BLOCK,
                    SUPPORTER_FLAG_2M_GREEN, SUPPORTER_FLAG_2M_BLUE,
                    SUPPORTER_FLAG_2M_RED, SUPPORTER_FLAG_2M_YELLOW,
                    SUPPORTER_FLAG_2M_BLACK, SUPPORTER_FLAG_2M_WHITE,
                    SUPPORTER_FLAG_2M_PURPLE, SUPPORTER_FLAG_2M_ORANGE,
                    SUPPORTER_FLAG_LARGE_GREEN, SUPPORTER_FLAG_LARGE_BLUE,
                    SUPPORTER_FLAG_LARGE_RED, SUPPORTER_FLAG_LARGE_YELLOW,
                    SUPPORTER_FLAG_LARGE_BLACK, SUPPORTER_FLAG_LARGE_WHITE,
                    SUPPORTER_FLAG_LARGE_PURPLE, SUPPORTER_FLAG_LARGE_ORANGE).build()
    );
    public static final Item SUPPORTER_FLAG_CONTROLLER = registerItem("supporter_flag_controller",
            new SupporterFlagControllerItem(itemSettings("supporter_flag_controller").maxCount(1)));

    // Holding one of these items shows a clothed supporter stand; right-click to place it.
    public static final Item SUPPORTER_GREEN = registerSupporterStand("ultras_supporter_stand_green", 0x168A45, 0xFFFFFF);
    public static final Item SUPPORTER_BLUE = registerSupporterStand("ultras_supporter_stand_blue", 0x1769AA, 0xE7F4FF);
    public static final Item SUPPORTER_RED = registerSupporterStand("ultras_supporter_stand_red", 0xC62828, 0xFFFFFF);
    public static final Item SUPPORTER_YELLOW = registerSupporterStand("ultras_supporter_stand_yellow", 0xF4C430, 0x202020);
    public static final Item SUPPORTER_BLACK = registerSupporterStand("ultras_supporter_stand_black", 0x202020, 0xEEEEEE);
    public static final Item SUPPORTER_WHITE = registerSupporterStand("ultras_supporter_stand_white", 0xEEEEEE, 0x333333);
    public static final Item SUPPORTER_PURPLE = registerSupporterStand("ultras_supporter_stand_purple", 0x7B3FA1, 0xFFFFFF);
    public static final Item SUPPORTER_ORANGE = registerSupporterStand("ultras_supporter_stand_orange", 0xE87519, 0xFFFFFF);

    public static final SoundEvent MEGAPHONE_SOUND = registerSound("megaphone_call");
    public static final SoundEvent DRUM_SOUND = registerSound("drum_hit");
    public static final SoundEvent CLAPPER_SOUND = registerSound("clapper");


    public static final Item SUPPORTER_SCARF = registerItem("supporter_scarf");
    // Green is the default large flag; other variants match the stand's uniform color.
    public static final Item SUPPORTER_HAND_FLAG = registerItem("supporter_hand_flag");
    public static final Item SUPPORTER_HAND_FLAG_BLUE = registerItem("supporter_hand_flag_blue");
    public static final Item SUPPORTER_HAND_FLAG_RED = registerItem("supporter_hand_flag_red");
    public static final Item SUPPORTER_HAND_FLAG_YELLOW = registerItem("supporter_hand_flag_yellow");
    public static final Item SUPPORTER_HAND_FLAG_BLACK = registerItem("supporter_hand_flag_black");
    public static final Item SUPPORTER_HAND_FLAG_WHITE = registerItem("supporter_hand_flag_white");
    public static final Item SUPPORTER_HAND_FLAG_PURPLE = registerItem("supporter_hand_flag_purple");
    public static final Item SUPPORTER_HAND_FLAG_ORANGE = registerItem("supporter_hand_flag_orange");

    // Medium and mini flag tools equip the matching colour on the clicked supporter.
    public static final Item SUPPORTER_MEDIUM_FLAG = registerItem("supporter_medium_flag");
    public static final Item SUPPORTER_MEDIUM_FLAG_BLUE = registerItem("supporter_medium_flag_blue");
    public static final Item SUPPORTER_MEDIUM_FLAG_RED = registerItem("supporter_medium_flag_red");
    public static final Item SUPPORTER_MEDIUM_FLAG_YELLOW = registerItem("supporter_medium_flag_yellow");
    public static final Item SUPPORTER_MEDIUM_FLAG_BLACK = registerItem("supporter_medium_flag_black");
    public static final Item SUPPORTER_MEDIUM_FLAG_WHITE = registerItem("supporter_medium_flag_white");
    public static final Item SUPPORTER_MEDIUM_FLAG_PURPLE = registerItem("supporter_medium_flag_purple");
    public static final Item SUPPORTER_MEDIUM_FLAG_ORANGE = registerItem("supporter_medium_flag_orange");

    public static final Item SUPPORTER_MINI_FLAG = registerItem("supporter_mini_flag");
    public static final Item SUPPORTER_MINI_FLAG_BLUE = registerItem("supporter_mini_flag_blue");
    public static final Item SUPPORTER_MINI_FLAG_RED = registerItem("supporter_mini_flag_red");
    public static final Item SUPPORTER_MINI_FLAG_YELLOW = registerItem("supporter_mini_flag_yellow");
    public static final Item SUPPORTER_MINI_FLAG_BLACK = registerItem("supporter_mini_flag_black");
    public static final Item SUPPORTER_MINI_FLAG_WHITE = registerItem("supporter_mini_flag_white");
    public static final Item SUPPORTER_MINI_FLAG_PURPLE = registerItem("supporter_mini_flag_purple");
    public static final Item SUPPORTER_MINI_FLAG_ORANGE = registerItem("supporter_mini_flag_orange");

    public static final Item MEGAPHONE = registerItem("megaphone",
            new SupporterMegaphoneItem(MEGAPHONE_SOUND, itemSettings("megaphone").maxCount(1)));
    public static final Item SUPPORTER_DRUM = registerItem("supporter_drum",
            new SupporterSoundItem(DRUM_SOUND, itemSettings("supporter_drum").maxCount(1)));
    public static final Item CLAPPER = registerItem("clapper",
            new SupporterSoundItem(CLAPPER_SOUND, itemSettings("clapper").maxCount(1)));
    public static final Item RED_SUPPORTER_SMOKE = registerItem("red_supporter_smoke",
            new SupporterSmokeItem(itemSettings("red_supporter_smoke").maxCount(16)));
    public static final Item DESIGN_PALETTE = registerItem("design_palette",
            new Item(itemSettings("design_palette").maxCount(1)));

    public static final ItemGroup ULTRAS_GROUP = Registry.register(
            Registries.ITEM_GROUP,
            ULTRAS_GROUP_KEY,
            FabricItemGroup.builder()
                    .displayName(Text.literal("울트라스"))
                    .icon(() -> new ItemStack(SUPPORTER_FLAG_BLOCK))
                    .entries((displayContext, entries) -> {
                        // 깃발과 걸개
                        entries.add(SUPPORTER_FLAG_BLOCK);
                        entries.add(SUPPORTER_BANNER_BLOCK);
                        entries.add(SUPPORTER_FLAG_LARGE_GREEN);
                        entries.add(SUPPORTER_FLAG_LARGE_BLUE);
                        entries.add(SUPPORTER_FLAG_LARGE_RED);
                        entries.add(SUPPORTER_FLAG_LARGE_YELLOW);
                        entries.add(SUPPORTER_FLAG_LARGE_BLACK);
                        entries.add(SUPPORTER_FLAG_LARGE_WHITE);
                        entries.add(SUPPORTER_FLAG_LARGE_PURPLE);
                        entries.add(SUPPORTER_FLAG_LARGE_ORANGE);
                        entries.add(SUPPORTER_FLAG_2M_GREEN);
                        entries.add(SUPPORTER_FLAG_2M_BLUE);
                        entries.add(SUPPORTER_FLAG_2M_RED);
                        entries.add(SUPPORTER_FLAG_2M_YELLOW);
                        entries.add(SUPPORTER_FLAG_2M_BLACK);
                        entries.add(SUPPORTER_FLAG_2M_WHITE);
                        entries.add(SUPPORTER_FLAG_2M_PURPLE);
                        entries.add(SUPPORTER_FLAG_2M_ORANGE);
                        entries.add(SUPPORTER_FLAG_CONTROLLER);

                        // 그림판
                        entries.add(DESIGN_PALETTE);

                        // 응원 도구
                        entries.add(SUPPORTER_SCARF);
                        entries.add(SUPPORTER_MEDIUM_FLAG);
                        entries.add(SUPPORTER_MINI_FLAG);
                        entries.add(MEGAPHONE);
                        entries.add(SUPPORTER_DRUM);
                        entries.add(CLAPPER);
                        entries.add(RED_SUPPORTER_SMOKE);

                        // 팀 유니폼을 입힌 갑옷 거치대 설치 아이템
                        entries.add(SUPPORTER_GREEN);
                        entries.add(SUPPORTER_BLUE);
                        entries.add(SUPPORTER_RED);
                        entries.add(SUPPORTER_YELLOW);
                        entries.add(SUPPORTER_BLACK);
                        entries.add(SUPPORTER_WHITE);
                        entries.add(SUPPORTER_PURPLE);
                        entries.add(SUPPORTER_ORANGE);
                    })
                    .build()
    );

    private static Identifier id(String path) {
        return Identifier.of(MOD_ID, path);
    }

    private static SoundEvent registerSound(String path) {
        Identifier soundId = id(path);
        return Registry.register(Registries.SOUND_EVENT, soundId, SoundEvent.of(soundId));
    }

    private static Item.Settings itemSettings(String name) {
        return new Item.Settings()
                .registryKey(RegistryKey.of(RegistryKeys.ITEM, id(name)));
    }

    private static Block registerCanvasBlock(String name, Block block, int width, int height) {
        Block registered = Registry.register(Registries.BLOCK, id(name), block);
        Item.Settings settings = itemSettings(name).useBlockPrefixedTranslationKey();
        Registry.register(Registries.ITEM, id(name),
                new SupporterCanvasItem(registered, width, height, settings));
        return registered;
    }

    private static Block registerPresetFlagBlock(String name, String color) {
        return registerCanvasBlock(name,
                new SupporterFlagBlock(AbstractBlock.Settings.copy(Blocks.WHITE_WOOL)
                        .registryKey(RegistryKey.of(RegistryKeys.BLOCK, id(name)))
                        .strength(0.7f).nonOpaque().noCollision(), true, color, true),
                2, 2);
    }

    private static Block registerLargePresetFlagBlock(String name, String color) {
        return registerCanvasBlock(name,
                new SupporterFlagBlock(AbstractBlock.Settings.copy(Blocks.WHITE_WOOL)
                        .registryKey(RegistryKey.of(RegistryKeys.BLOCK, id(name)))
                        .strength(0.7f).nonOpaque().noCollision(), true, color, false),
                3, 3);
    }

    private static Block registerBlock(String name, Block block) {
        Block registered = Registry.register(Registries.BLOCK, id(name), block);
        Item.Settings settings = itemSettings(name).useBlockPrefixedTranslationKey();
        Registry.register(Registries.ITEM, id(name), new BlockItem(registered, settings));
        return registered;
    }

    private static Item registerItem(String name) {
        return registerItem(name, new Item(itemSettings(name).maxCount(1)));
    }

    private static Item registerItem(String name, Item item) {
        return Registry.register(Registries.ITEM, id(name), item);
    }

    private static Item registerSupporterStand(String name, int teamColor, int trimColor) {
        return registerItem(name, new UltrasFanStandItem(
                teamColor, trimColor, itemSettings(name).maxCount(16)));
    }

    private static String supporterClothingColor(ArmorStandEntity stand) {
        ItemStack chest = stand.getEquippedStack(EquipmentSlot.CHEST);
        DyedColorComponent dyed = chest.get(DataComponentTypes.DYED_COLOR);
        if (dyed != null) {
            int colour = dyed.rgb();
            String[] names = {"green", "blue", "red", "yellow", "black", "white", "purple", "orange"};
            int[] colours = {0x168A45, 0x1769AA, 0xC62828, 0xF4C430,
                    0x202020, 0xEEEEEE, 0x7B3FA1, 0xE87519};
            String closest = "green";
            long bestDistance = Long.MAX_VALUE;
            for (int i = 0; i < colours.length; i++) {
                int candidate = colours[i];
                int dr = ((colour >> 16) & 255) - ((candidate >> 16) & 255);
                int dg = ((colour >> 8) & 255) - ((candidate >> 8) & 255);
                int db = (colour & 255) - (candidate & 255);
                long distance = (long) dr * dr + (long) dg * dg + (long) db * db;
                if (distance < bestDistance) {
                    bestDistance = distance;
                    closest = names[i];
                }
            }
            return closest;
        }

        // Team tags are the fallback for supporters whose chest armour has no dye component.
        for (String team : new String[]{"blue", "red", "yellow", "black", "white", "purple", "orange"}) {
            if (stand.getCommandTags().contains("ultrasmod_team_" + team)) return team;
        }
        return "green";
    }

    public static Item handFlagForSupporter(ArmorStandEntity stand) {
        return switch (supporterClothingColor(stand)) {
            case "blue" -> SUPPORTER_HAND_FLAG_BLUE;
            case "red" -> SUPPORTER_HAND_FLAG_RED;
            case "yellow" -> SUPPORTER_HAND_FLAG_YELLOW;
            case "black" -> SUPPORTER_HAND_FLAG_BLACK;
            case "white" -> SUPPORTER_HAND_FLAG_WHITE;
            case "purple" -> SUPPORTER_HAND_FLAG_PURPLE;
            case "orange" -> SUPPORTER_HAND_FLAG_ORANGE;
            default -> SUPPORTER_HAND_FLAG;
        };
    }

    public static Item mediumFlagForSupporter(ArmorStandEntity stand) {
        return switch (supporterClothingColor(stand)) {
            case "blue" -> SUPPORTER_MEDIUM_FLAG_BLUE;
            case "red" -> SUPPORTER_MEDIUM_FLAG_RED;
            case "yellow" -> SUPPORTER_MEDIUM_FLAG_YELLOW;
            case "black" -> SUPPORTER_MEDIUM_FLAG_BLACK;
            case "white" -> SUPPORTER_MEDIUM_FLAG_WHITE;
            case "purple" -> SUPPORTER_MEDIUM_FLAG_PURPLE;
            case "orange" -> SUPPORTER_MEDIUM_FLAG_ORANGE;
            default -> SUPPORTER_MEDIUM_FLAG;
        };
    }

    public static Item miniFlagForSupporter(ArmorStandEntity stand) {
        return switch (supporterClothingColor(stand)) {
            case "blue" -> SUPPORTER_MINI_FLAG_BLUE;
            case "red" -> SUPPORTER_MINI_FLAG_RED;
            case "yellow" -> SUPPORTER_MINI_FLAG_YELLOW;
            case "black" -> SUPPORTER_MINI_FLAG_BLACK;
            case "white" -> SUPPORTER_MINI_FLAG_WHITE;
            case "purple" -> SUPPORTER_MINI_FLAG_PURPLE;
            case "orange" -> SUPPORTER_MINI_FLAG_ORANGE;
            default -> SUPPORTER_MINI_FLAG;
        };
    }

    private static boolean isMediumFlagTool(ItemStack stack) {
        return stack.isOf(SUPPORTER_MEDIUM_FLAG) || stack.isOf(SUPPORTER_MEDIUM_FLAG_BLUE)
                || stack.isOf(SUPPORTER_MEDIUM_FLAG_RED) || stack.isOf(SUPPORTER_MEDIUM_FLAG_YELLOW)
                || stack.isOf(SUPPORTER_MEDIUM_FLAG_BLACK) || stack.isOf(SUPPORTER_MEDIUM_FLAG_WHITE)
                || stack.isOf(SUPPORTER_MEDIUM_FLAG_PURPLE) || stack.isOf(SUPPORTER_MEDIUM_FLAG_ORANGE);
    }

    private static boolean isMiniFlagTool(ItemStack stack) {
        return stack.isOf(SUPPORTER_MINI_FLAG) || stack.isOf(SUPPORTER_MINI_FLAG_BLUE)
                || stack.isOf(SUPPORTER_MINI_FLAG_RED) || stack.isOf(SUPPORTER_MINI_FLAG_YELLOW)
                || stack.isOf(SUPPORTER_MINI_FLAG_BLACK) || stack.isOf(SUPPORTER_MINI_FLAG_WHITE)
                || stack.isOf(SUPPORTER_MINI_FLAG_PURPLE) || stack.isOf(SUPPORTER_MINI_FLAG_ORANGE);
    }

    /**
     * Starts a deterministic animation for one supporter stand.
     * The stand is kept at a fixed baseline and its animation is calculated
     * from elapsed ticks, so no accumulated velocity can make it drift upward.
     */
    public static void setCheeringMode(ServerWorld world, ArmorStandEntity stand, int mode) {
        Map<UUID, CheerState> active =
                ACTIVE_SUPPORTERS.computeIfAbsent(world, key -> new java.util.HashMap<>());
        CheerState state = active.get(stand.getUuid());

        if (state == null) {
            // Recover legacy v0.4.9 stands that may have been left floating above their installation point.
            double baseY = stand.getCommandTags().contains("ultrasmod_jump")
                    ? findGroundPosition(world, stand) : stand.getY();
            long jumpPhaseOffset = Math.floorMod(
                    (long) stand.getUuid().hashCode(), JUMP_CYCLE_TICKS);
            state = new CheerState(stand, baseY, mode, jumpPhaseOffset);
        } else {
            state.mode = mode;
        }

        stand.removeCommandTag("ultrasmod_cheering");
        stand.removeCommandTag("ultrasmod_jump");
        stand.removeCommandTag("ultrasmod_clap");
        stand.removeCommandTag("ultrasmod_hands");
        stand.removeCommandTag("ultrasmod_sync_jump");
        stand.removeCommandTag("ultrasmod_sync_jump_high");
        stand.removeCommandTag("ultrasmod_clap3");
        stand.removeCommandTag("ultrasmod_clap4");
        stand.removeCommandTag("ultrasmod_mixed");
        stand.removeCommandTag("ultrasmod_medium_flag");
        stand.removeCommandTag("ultrasmod_spin_flag");
        stand.addCommandTag("ultrasmod_cheering");

        switch (mode) {
            case CHEER_JUMP -> stand.addCommandTag("ultrasmod_jump");
            case CHEER_CLAP_2 -> stand.addCommandTag("ultrasmod_clap");
            case CHEER_HANDS -> stand.addCommandTag("ultrasmod_hands");
            case CHEER_SYNC_JUMP -> stand.addCommandTag("ultrasmod_sync_jump");
            case CHEER_SYNC_JUMP_HIGH -> stand.addCommandTag("ultrasmod_sync_jump_high");
            case CHEER_CLAP_3 -> stand.addCommandTag("ultrasmod_clap3");
            case CHEER_CLAP_4 -> stand.addCommandTag("ultrasmod_clap4");
            case CHEER_MIXED -> stand.addCommandTag("ultrasmod_mixed");
            case CHEER_MEDIUM_FLAG -> stand.addCommandTag("ultrasmod_medium_flag");
            case CHEER_SPIN_FLAG -> stand.addCommandTag("ultrasmod_spin_flag");
            default -> throw new IllegalArgumentException("Unknown cheer mode " + mode);
        }

        // Invariant entity settings are changed only when a player selects a mode, never per tick.
        stand.setShowArms(true);
        stand.setNoGravity(true);
        if (stand.getVelocity().lengthSquared() > 1.0E-8) {
            stand.setVelocity(0.0, 0.0, 0.0);
        }
        setStandY(state, stand, state.baseY);

        if (!stand.getEquippedStack(EquipmentSlot.MAINHAND).isEmpty()) {
            stand.equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        }
        if (!stand.getEquippedStack(EquipmentSlot.OFFHAND).isEmpty()) {
            stand.equipStack(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        }
        if (mode == CHEER_MEDIUM_FLAG) {
            stand.equipStack(EquipmentSlot.MAINHAND, new ItemStack(mediumFlagForSupporter(stand)));
        } else if (mode == CHEER_SPIN_FLAG) {
            stand.equipStack(EquipmentSlot.MAINHAND, new ItemStack(miniFlagForSupporter(stand)));
        }

        if (mode == CHEER_MIXED && state.mixedRole < 5) {
            // The 25% idle group is static and is deliberately not ticked.
            setArmPose(state, stand, -10.0f, 0.0f, -10.0f, -10.0f, 0.0f, 10.0f);
            active.remove(stand.getUuid());
        } else {
            active.put(stand.getUuid(), state);
        }

        if (active.isEmpty()) ACTIVE_SUPPORTERS.remove(world);
    }

    private static double findGroundPosition(ServerWorld world, ArmorStandEntity stand) {
        int x = net.minecraft.util.math.MathHelper.floor(stand.getX());
        int z = net.minecraft.util.math.MathHelper.floor(stand.getZ());
        int startY = net.minecraft.util.math.MathHelper.floor(stand.getY()) - 1;
        int bottomY = Math.max(world.getBottomY(), startY - 512);
        BlockPos.Mutable pos = new BlockPos.Mutable(x, startY, z);
        for (int y = startY; y >= bottomY; y--) {
            pos.set(x, y, z);
            if (world.getBlockState(pos).isSolidBlock(world, pos)) return y + 1.0;
        }
        return stand.getY();
    }

    private static void tickActiveSupporters(ServerWorld world) {
        Map<UUID, CheerState> active = ACTIVE_SUPPORTERS.get(world);
        if (active == null || active.isEmpty()) return;

        long time = world.getTime();
        if (Math.floorMod(time, ANIMATION_UPDATE_INTERVAL) != 0L) return;

        // Shared values are calculated once per world, not once per supporter.
        float handWave = (float) Math.sin(time * 0.72);

        var iterator = active.values().iterator();
        while (iterator.hasNext()) {
            CheerState state = iterator.next();
            ArmorStandEntity stand = state.stand;
            if (stand.isRemoved() || stand.getWorld() != world) {
                iterator.remove();
                continue;
            }

            // NoGravity, show-arms, and velocity are invariant after mode selection.
            // Re-applying them here caused needless work for every active stand every tick.
            switch (state.mode) {
                case CHEER_JUMP -> applyJumpPose(state, stand, time, true);
                case CHEER_SYNC_JUMP -> applySyncJumpPose(state, stand, time);
                case CHEER_SYNC_JUMP_HIGH -> applySyncJumpHighPose(state, stand, time);
                case CHEER_CLAP_2 -> {
                    setStandY(state, stand, state.baseY);
                    applyClapPose(state, stand, time, 2);
                }
                case CHEER_CLAP_3 -> {
                    setStandY(state, stand, state.baseY);
                    applyClapPose(state, stand, time, 3);
                }
                case CHEER_CLAP_4 -> {
                    setStandY(state, stand, state.baseY);
                    applyClapPose(state, stand, time, 4);
                }
                case CHEER_HANDS -> applyRightArmPose(state, stand, handWave);
                case CHEER_MEDIUM_FLAG -> applyMediumFlagPose(state, stand, time);
                case CHEER_SPIN_FLAG -> applyMiniFlagSpinPose(state, stand, time);
                case CHEER_MIXED -> {
                    switch (state.mixedRole) {
                        case 0, 1, 2, 3, 4 -> {
                            setStandY(state, stand, state.baseY);
                            setArmPose(state, stand,
                                    -10.0f, 0.0f, -10.0f,
                                    -10.0f, 0.0f, 10.0f);
                            iterator.remove();
                        }
                        case 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17 ->
                                applySyncJumpPose(state, stand, time);
                        default -> applyRightArmPose(state, stand, handWave);
                    }
                }
                default -> {
                    setStandY(state, stand, state.baseY);
                    iterator.remove();
                }
            }
        }
        if (active.isEmpty()) ACTIVE_SUPPORTERS.remove(world);
    }

    /** Writes an entity position only when its target height actually changed. */
    private static void setStandY(CheerState state, ArmorStandEntity stand, double targetY) {
        if (Math.abs(stand.getY() - targetY) > 1.0E-4) {
            stand.setPosition(stand.getX(), targetY, stand.getZ());
        }
        state.lastY = targetY;
    }

    /** Writes each tracked arm pose only when the requested angles changed. */
    private static void setArmPose(CheerState state, ArmorStandEntity stand,
                                   float leftPitch, float leftYaw, float leftRoll,
                                   float rightPitch, float rightYaw, float rightRoll) {
        if (Float.isNaN(state.leftPitch)
                || Math.abs(state.leftPitch - leftPitch) > 0.25f
                || Math.abs(state.leftYaw - leftYaw) > 0.25f
                || Math.abs(state.leftRoll - leftRoll) > 0.25f) {
            stand.setLeftArmRotation(new EulerAngle(leftPitch, leftYaw, leftRoll));
            state.leftPitch = leftPitch;
            state.leftYaw = leftYaw;
            state.leftRoll = leftRoll;
        }
        if (Float.isNaN(state.rightPitch)
                || Math.abs(state.rightPitch - rightPitch) > 0.25f
                || Math.abs(state.rightYaw - rightYaw) > 0.25f
                || Math.abs(state.rightRoll - rightRoll) > 0.25f) {
            stand.setRightArmRotation(new EulerAngle(rightPitch, rightYaw, rightRoll));
            state.rightPitch = rightPitch;
            state.rightYaw = rightYaw;
            state.rightRoll = rightRoll;
        }
    }

    private static void applyRightArmPose(CheerState state, ArmorStandEntity stand, float wave) {
        setStandY(state, stand, state.baseY);
        float yaw = wave * 28.0f;
        float roll = 150.0f + wave * 16.0f;
        setArmPose(state, stand,
                -10.0f, 0.0f, -10.0f,
                -8.0f, -yaw, roll);
    }

    /** Broad, slightly delayed arm strokes for a medium-sized supporter flag. */
    private static void applyMediumFlagPose(CheerState state, ArmorStandEntity stand, long time) {
        setStandY(state, stand, state.baseY);
        double offset = state.jumpPhaseOffset * (Math.PI * 2.0 / JUMP_CYCLE_TICKS);
        float wave = (float) Math.sin(time * 0.43 + offset);
        setArmPose(state, stand,
                -10.0f, 0.0f, -10.0f,
                -20.0f + wave * 15.0f, wave * 24.0f, 126.0f + wave * 24.0f);
    }

    /** Small flags rotate continuously, with a slight circular shoulder motion. */
    private static void applyMiniFlagSpinPose(CheerState state, ArmorStandEntity stand, long time) {
        setStandY(state, stand, state.baseY);
        double offset = state.jumpPhaseOffset * (Math.PI * 2.0 / JUMP_CYCLE_TICKS);
        float spin = (float) ((time * 18.0 + Math.toDegrees(offset)) % 360.0);
        float circle = (float) Math.sin(time * 0.34 + offset);
        float pitch = -38.0f + circle * 9.0f;
        float yaw = (float) Math.sin(Math.toRadians(spin)) * 22.0f;
        setArmPose(state, stand,
                -10.0f, 0.0f, -10.0f,
                pitch, yaw, 105.0f + spin);
    }

    /** Synchronized terrace-style bounce with no added idle pause. */
    private static void applySyncJumpPose(CheerState state, ArmorStandEntity stand, long time) {
        long phase = Math.floorMod(time, 8L);
        double t = phase / 7.0;
        double hop = 4.0 * 0.38 * t * (1.0 - t);
        setStandY(state, stand, state.baseY + hop);
        setArmPose(state, stand,
                -8.0f, 0.0f, -142.0f,
                -8.0f, 0.0f, 142.0f);
    }

    /** High synchronized hop: same height curve as staggered jumping, but one shared phase. */
    private static void applySyncJumpHighPose(CheerState state, ArmorStandEntity stand, long time) {
        long jumpPhase = Math.floorMod(time, JUMP_CYCLE_TICKS);
        double jumpHeight = Math.max(0.0,
                0.42 * jumpPhase - 0.04 * jumpPhase * jumpPhase);
        setStandY(state, stand, state.baseY + jumpHeight);

        float lift = (float) (150.0 + 10.0 * Math.sin(time * 0.38));
        setArmPose(state, stand,
                -8.0f, 0.0f, -lift,
                -8.0f, 0.0f, lift);
    }

    private static void applyJumpPose(CheerState state, ArmorStandEntity stand,
                                      long time, boolean staggered) {
        long offset = staggered ? state.jumpPhaseOffset : 0L;
        long jumpPhase = Math.floorMod(time + offset, JUMP_CYCLE_TICKS);
        double jumpHeight = Math.max(0.0,
                0.42 * jumpPhase - 0.04 * jumpPhase * jumpPhase);
        setStandY(state, stand, state.baseY + jumpHeight);

        float lift = (float) (150.0 + 10.0 * Math.sin(time * 0.38));
        setArmPose(state, stand,
                -8.0f, 0.0f, -lift,
                -8.0f, 0.0f, lift);
    }

    /** 2/3/4-beat clapping with both arms kept raised above the head throughout. */
    private static void applyClapPose(CheerState state, ArmorStandEntity stand, long time, int beats) {
        long ticksPerBeat = 10L;
        long barPosition = Math.floorMod(time, ticksPerBeat * beats);
        long beatPosition = barPosition % ticksPerBeat;

        float pulse;
        if (beatPosition <= 2L) {
            pulse = beatPosition / 2.0f;
        } else if (beatPosition <= 4L) {
            pulse = (4L - beatPosition) / 2.0f;
        } else {
            pulse = 0.0f;
        }

        float spread = 28.0f - pulse * 22.0f;
        setArmPose(state, stand,
                -8.0f, spread, -150.0f,
                -8.0f, -spread, 150.0f);
    }


    @Override
    public void onInitialize() {
        // Right-clicking a supporter stand equips a flag matched to the actual dyed shirt.
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (!(entity instanceof ArmorStandEntity stand)
                    || !stand.getCommandTags().contains("ultrasmod_supporter")) {
                return ActionResult.PASS;
            }
            ItemStack held = player.getStackInHand(hand);
            boolean mediumFlag = isMediumFlagTool(held);
            boolean miniFlag = isMiniFlagTool(held);
            if (!mediumFlag && !miniFlag) return ActionResult.PASS;
            if (world.isClient) return ActionResult.SUCCESS;
            if (!(world instanceof ServerWorld serverWorld)) return ActionResult.PASS;

            setCheeringMode(serverWorld, stand,
                    mediumFlag ? CHEER_MEDIUM_FLAG : CHEER_SPIN_FLAG);
            if (!player.getAbilities().creativeMode) held.decrement(1);
            player.sendMessage(Text.literal(
                    mediumFlag ? "중형기를 들고 흔들기 시작했습니다." : "소형기를 돌리기 시작했습니다."
            ), true);
            return ActionResult.CONSUME;
        });

        // Only actively cheering stands are updated. Idle stands are never scanned.
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            tickActiveSupporters(world);
            SupporterSmokeItem.tick(world);
        });
    }
}
