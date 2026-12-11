package fr.modpack.solarchimney;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import org.jetbrains.annotations.Nullable;

@EventBusSubscriber(modid = SolarChimney.ID, value = Dist.CLIENT)
final class GuidePages {
    static final int WIDTH = 166;
    static final int PLAN_HEIGHT = 138;
    static final int CARD_HEIGHT = 89;
    static final int FUEL_HEIGHT = 64;
    private static final String KEY = "guide.solar_chimney.";

    private GuidePages() {}

    @SubscribeEvent
    static void logOut(ClientPlayerNetworkEvent.LoggingOut event) {
        GuideSync.clearClient();
    }

    static List<Page> plans() {
        var guide = GuideSync.client();
        if (guide == null) {
            return List.of();
        }
        var plans = new ArrayList<Page>();
        var stages = guide.stages().stream().map(GuidePages::stageItems).toList();
        for (int tier = 1; tier <= stages.size() + 1; tier++) {
            var sections = stages.subList(0, tier - 1);
            if (tier <= guide.maxHeight()) {
                plans.add(plan(guide, tier, true, sections));
            }
            plans.add(plan(guide, tier, false, sections));
            if (tier > guide.maxHeight()) {
                break;
            }
        }
        return plans;
    }

    private static Page plan(GuideSync guide, int tier, boolean mirror, List<List<ItemStack>> sections) {
        int height = mirror ? tier : Math.max(guide.minHeight(), tier - 1);
        int radius = guide.minRadius();
        int mirrors = 4 * radius;
        var shafts = new ArrayList<List<ItemStack>>();
        shafts.add(stack(ModContent.TURBINE.get(), 1));
        if (mirror) {
            shafts.add(stack(ModContent.RECEIVER.get(), 1));
        }
        shafts.addAll(sections);
        while (shafts.size() <= height) {
            shafts.add(stack(ModContent.SHAFT.get(), 1));
        }

        var slots = new ArrayList<GuideSlot>();
        slots.add(new GuideSlot(3, 106, shafts.getFirst()));
        List<BlockPos> field = List.of();
        if (mirror) {
            field = StarterAssembly.plan(BlockPos.ZERO, Direction.NORTH, height, mirrors, guide.maxRadius() + 2).stream()
                .filter(piece -> piece.part() == StarterAssembly.Part.MIRROR).map(StarterAssembly.Piece::pos).toList();
            addMaterial(slots, ModContent.RECEIVER.get(), 1);
            addMaterial(slots, ModContent.SERVICE_HATCH.get(), 1);
            addMaterial(slots, ModContent.CONCENTRATOR_CASING.get(), 8 * (height + 1) - 1);
            addMaterial(slots, ModContent.HELIOSTAT.get(), mirrors);
            addMaterial(slots, ModContent.GANTRY.get(), mirrors * MirrorField.ELEVATION);
        } else {
            addMaterial(slots, ModContent.COLLECTOR.get(), 4 * radius * (radius + 1));
            int standard = height - sections.size();
            if (standard > 0) {
                addMaterial(slots, ModContent.SHAFT.get(), standard);
            }
        }
        if (!sections.isEmpty()) {
            slots.add(new GuideSlot(3 + 22 * slots.size(), 106, sections.getLast()));
        }

        String layout = mirror ? "mirrors" : "canopy";
        var diagram = new Diagram(mirror, radius, field, shafts);
        var ingredients = new ArrayList<>(slots.stream().map(GuideSlot::items).toList());
        ingredients.addAll(sections);
        var id = SolarChimney.id("plan/" + String.format(Locale.ROOT, "%02d_", tier) + layout);
        return new Page(id, Component.translatable(KEY + layout, tier), slots, ingredients,
            List.of(Component.translatable(KEY + (mirror ? "mirror_hint" : "canopy_hint"))), diagram);
    }

    private static void addMaterial(ArrayList<GuideSlot> slots, ItemLike item, int count) {
        slots.add(new GuideSlot(3 + 22 * slots.size(), 106, stack(item, count)));
    }

    private static List<ItemStack> stageItems(ResourceLocation id) {
        return BuiltInRegistries.BLOCK.getTag(TagKey.create(Registries.BLOCK, id)).stream().flatMap(tag -> tag.stream())
            .map(block -> new ItemStack(block.value())).filter(stack -> !stack.isEmpty()).toList();
    }

    static List<Page> cards() {
        var settings = SolarConfig.settings();
        var pages = new ArrayList<Page>();
        pages.add(card("production", new ItemStack(ModContent.UPGRADE_CARD.get()), settings));
        for (var definition : settings.upgradeCards().values()) {
            pages.add(card("variant/" + definition.id(), definition.createStack(), settings));
        }
        return pages;
    }

    static List<Page> fuels() {
        var client = Minecraft.getInstance();
        var locale = Locale.forLanguageTag(client.getLanguageManager().getSelected().replace('_', '-'));
        var numbers = NumberFormat.getNumberInstance(locale);
        // The server sends profiles in match order. A fuel item uses the first matching profile.
        Set<Item> assigned = new HashSet<>();
        var pages = new ArrayList<FuelPage>();
        for (var profile : GuideSync.fuels()) {
            var tag = TagKey.create(Registries.ITEM, profile.itemTag());
            var items = BuiltInRegistries.ITEM.getTag(tag).stream().flatMap(holders -> holders.stream())
                .map(holder -> holder.value()).filter(assigned::add).map(ItemStack::new).filter(stack -> !stack.isEmpty()).toList();
            if (items.isEmpty()) {
                continue;
            }
            var title = items.size() == 1 ? items.getFirst().getHoverName() : Component.translatable(KEY + "fuel_group", profile.tier());
            var details = List.<Component>of(
                Component.translatable(KEY + "fuel_tier", profile.tier()),
                Component.translatable(KEY + "fuel_output", numbers.format(profile.output())),
                Component.translatable(KEY + "fuel_duration", numbers.format(profile.duration() / 20.0)));
            var id = SolarChimney.id("fuel/" + profile.id().getNamespace() + "/" + profile.id().getPath());
            var page = new Page(id, title, List.of(new GuideSlot(3, 23, items)), List.of(items), details, null);
            pages.add(new FuelPage(profile.tier(), page));
        }
        return pages.stream().sorted(Comparator.comparingInt(FuelPage::tier)).map(FuelPage::page).toList();
    }

    private record FuelPage(int tier, Page page) {}

    private static Page card(String id, ItemStack stack, SolarConfig.Settings settings) {
        var effects = UpgradeCards.effects(stack, settings);
        var details = new ArrayList<Component>();
        details.add(Component.translatable("tooltip.solar_chimney.upgrade_minimum_tier", UpgradeCards.minimumTier(stack, settings)));
        if (effects == null || settings.maxUpgradeCards() == 0) {
            details.add(Component.translatable(KEY + "card_disabled"));
        } else {
            if (effects.productionPercent() > 0) {
                details.add(Component.translatable("tooltip.solar_chimney.upgrade_power", effects.productionPercent()));
            }
            if (effects.fuelSavingPercent() > 0) {
                details.add(Component.translatable("tooltip.solar_chimney.upgrade_fuel", effects.fuelSavingPercent()));
            }
            if (effects.storageFe() > 0) {
                details.add(Component.translatable("tooltip.solar_chimney.upgrade_storage", effects.storageFe()));
            }
        }
        var items = List.of(stack);
        return new Page(SolarChimney.id("card/" + id), stack.getHoverName(), List.of(new GuideSlot(3, 23, items)),
            List.of(items), details, null);
    }

    private static List<ItemStack> stack(ItemLike item, int count) {
        return List.of(new ItemStack(item, count));
    }

    record GuideSlot(int x, int y, List<ItemStack> items) {}

    record Page(ResourceLocation id, Component title, List<GuideSlot> slots, List<List<ItemStack>> ingredients,
                List<Component> details, @Nullable Diagram diagram) {
        void draw(GuiGraphics graphics) {
            var font = Minecraft.getInstance().font;
            graphics.drawString(font, font.plainSubstrByWidth(title.getString(), WIDTH - 6), 3, 3, 0xFF202422, false);
            if (diagram != null) {
                diagram.draw(graphics);
                graphics.drawString(font, details.getFirst(), 3, 126, 0xFF343A38, false);
                return;
            }
            int y = 24;
            for (var detail : details) {
                for (var line : font.split(detail, WIDTH - 29)) {
                    graphics.drawString(font, line, 25, y, 0xFF343A38, false);
                    y += 11;
                }
            }
        }
    }

    private record Diagram(boolean mirror, int radius, List<BlockPos> field, List<List<ItemStack>> shaft) {
        void draw(GuiGraphics graphics) {
            var font = Minecraft.getInstance().font;
            graphics.drawString(font, Component.translatable(KEY + "shaft_order"), 3, 18, 0xFF343A38, false);
            graphics.drawString(font, Component.translatable(KEY + "top_view"), 107, 18, 0xFF343A38, false);
            int phase = (int) (System.currentTimeMillis() / 1200 % 1_000_000);
            for (int layer = 0; layer < shaft.size(); layer++) {
                int x = 3 + layer % 9 * 11;
                int y = 29 + layer / 9 * 9;
                var options = shaft.get(layer);
                if (options.isEmpty()) {
                    graphics.drawString(font, "?", x + 1, y, 0xFF763E22, false);
                } else {
                    var pose = graphics.pose();
                    pose.pushPose();
                    pose.translate(x, y, 0);
                    pose.scale(0.5F, 0.5F, 1);
                    graphics.renderItem(options.get(phase % options.size()), 0, 0);
                    pose.popPose();
                }
            }

            int reach = mirror ? field.stream().mapToInt(pos -> Math.max(Math.abs(pos.getX()), Math.abs(pos.getZ()))).max().orElse(1) : radius;
            int size = Math.max(1, 52 / (2 * reach + 1));
            int centerX = 134;
            int centerY = 58;
            graphics.fill(106, 30, 163, 87, 0xFF272E2C);
            for (int x = -radius; x <= radius && !mirror; x++) {
                for (int z = -radius; z <= radius; z++) {
                    cell(graphics, centerX, centerY, size, x, z, 0xFF659A90);
                }
            }
            if (mirror) {
                for (int x = -1; x <= 1; x++) {
                    for (int z = -1; z <= 1; z++) {
                        cell(graphics, centerX, centerY, size, x, z, 0xFF888983);
                    }
                }
                cell(graphics, centerX, centerY, size, 0, -1, 0xFFB98860);
                for (var pos : field) {
                    cell(graphics, centerX, centerY, size, pos.getX(), pos.getZ(), 0xFF7EC5D6);
                }
            }
            cell(graphics, centerX, centerY, size, 0, 0, 0xFFFFC875);
        }

        private static void cell(GuiGraphics graphics, int centerX, int centerY, int size, int x, int z, int color) {
            int left = centerX + x * size - size / 2;
            int top = centerY + z * size - size / 2;
            int edge = Math.max(1, size - 1);
            graphics.fill(left, top, left + edge, top + edge, color);
        }
    }
}
