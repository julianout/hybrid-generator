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
import net.minecraft.world.item.crafting.RecipeManager;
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
            // A missing item for a required stage also makes every higher tier unavailable.
            if (tier > 1 && stages.get(tier - 2).isEmpty()) break;
            var sections = stages.subList(0, tier - 1);
            if (tier <= guide.maxHeight()) {
                addPlan(plans, guide, tier, true, sections);
            }
            addPlan(plans, guide, tier, false, sections);
            if (tier > guide.maxHeight()) {
                break;
            }
        }
        return plans;
    }

    private static void addPlan(List<Page> plans, GuideSync guide, int tier, boolean mirror, List<List<ItemStack>> sections) {
        int height = mirror ? tier : Math.max(guide.minHeight(), tier - 1);
        int radius = guide.minRadius();
        int mirrors = 4 * radius;
        var shafts = new ArrayList<List<ItemStack>>();
        shafts.add(stack(ModContent.TURBINE.get(), 1));
        if (mirror) {
            shafts.add(stack(ModContent.RECEIVER.get(), 1));
        }
        shafts.addAll(sections);
        int standard = height + 1 - shafts.size();
        if (standard > 0) {
            shafts.add(stack(ModContent.SHAFT.get(), standard));
        }

        var materials = new ArrayList<GuideSlot>();
        List<BlockPos> field = List.of();
        if (mirror) {
            field = StarterAssembly.plan(BlockPos.ZERO, Direction.NORTH, height, mirrors, guide.maxRadius() + 2).stream()
                .filter(piece -> piece.part() == StarterAssembly.Part.MIRROR).map(StarterAssembly.Piece::pos).toList();
            addMaterial(materials, ModContent.SERVICE_HATCH.get(), 1);
            addMaterial(materials, ModContent.CONCENTRATOR_CASING.get(), (SolarConfig.machines().baseCorners() ? 7 : 3) + height * (SolarConfig.machines().shaftCorners() ? 8 : 4));
            addMaterial(materials, ModContent.HELIOSTAT.get(), mirrors);
            addMaterial(materials, ModContent.GANTRY.get(), mirrors * MirrorField.ELEVATION);
        } else {
            addMaterial(materials, ModContent.COLLECTOR.get(), 4 * radius * (radius + 1));
        }

        String layout = mirror ? "mirrors" : "canopy";
        var diagram = new Diagram(mirror, radius, field);
        String path = "plan/" + String.format(Locale.ROOT, "%02d_", tier) + layout;
        // The shaft order itself consists of interactive slots, including datapack tiers.
        int columns = 5;
        int perPage = columns * 4;
        int pages = Math.ceilDiv(shafts.size(), perPage);
        for (int page = 0; page < pages; page++) {
            var slots = new ArrayList<GuideSlot>();
            int start = page * perPage;
            for (int i = 0; i < perPage && start + i < shafts.size(); i++) {
                slots.add(new GuideSlot(3 + i % columns * 20, 30 + i / columns * 19, shafts.get(start + i)));
            }
            slots.addAll(materials);
            var title = Component.translatable(KEY + layout, tier);
            if (pages > 1) title.append(" (" + (page + 1) + "/" + pages + ")");
            var id = SolarChimney.id(page == 0 ? path : path + "/" + (page + 1));
            plans.add(new Page(id, title, slots, List.of(Component.translatable(KEY + (mirror ? "mirror_hint" : "canopy_hint"))), diagram));
        }
    }

    private static void addMaterial(ArrayList<GuideSlot> slots, ItemLike item, int count) {
        slots.add(new GuideSlot(3 + 26 * slots.size(), 106, stack(item, count)));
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

    record CardCraft(ResourceLocation id, List<ItemStack> materials, ItemStack result) {}

    static List<CardCraft> cardCrafts(RecipeManager recipes) {
        // A datapack can replace/remove the special recipe independently of the card settings.
        if (recipes.getRecipes().stream().noneMatch(holder -> holder.value() instanceof UpgradeCardRecipe)) {
            return List.of();
        }
        var settings = SolarConfig.settings();
        var crafts = new ArrayList<CardCraft>();
        for (var definition : settings.upgradeCards().values()) {
            var ingredient = definition.ingredient();
            if (!definition.enabled() || ingredient == null) continue;
            var items = definition.ingredientTag()
                ? BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, ingredient)).stream()
                    .flatMap(tag -> tag.stream()).map(holder -> holder.value())
                : BuiltInRegistries.ITEM.getOptional(ingredient).stream();
            // Match UpgradeCardRecipe even when several craftWith tags share a material.
            var materials = items.map(ItemStack::new)
                .filter(stack -> !stack.isEmpty() && !stack.is(ModContent.UPGRADE_CARD.get()))
                .filter(stack -> UpgradeCards.forIngredient(stack, settings) == definition).toList();
            if (!materials.isEmpty()) {
                crafts.add(new CardCraft(SolarChimney.id("card/craft/" + definition.id()), materials, definition.createStack()));
            }
        }
        return crafts;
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
            var page = new Page(id, title, List.of(new GuideSlot(3, 23, items)), details, null);
            pages.add(new FuelPage(profile.tier(), page));
        }
        return pages.stream().sorted(Comparator.comparingInt(FuelPage::tier)).map(FuelPage::page).toList();
    }

    private record FuelPage(int tier, Page page) {}

    private static Page card(String id, ItemStack stack, SolarConfig.Settings settings) {
        var effects = UpgradeCards.effects(stack, settings);
        var details = new ArrayList<Component>();
        var slots = new ArrayList<GuideSlot>();
        slots.add(new GuideSlot(3, 18, List.of(stack)));
        details.add(Component.translatable(KEY + "card_tier", UpgradeCards.minimumTier(stack, settings)));
        if (!GeneratorUpgrades.Support.ALL.accepts(effects) || settings.maxUpgradeCards() == 0) {
            details.add(Component.translatable(KEY + "card_disabled"));
        } else {
            slots.add(GuideSlot.machine(100, ModContent.TURBINE.get()));
            if (GeneratorUpgrades.Support.PRODUCTION.accepts(effects)) {
                slots.add(GuideSlot.machine(122, ModContent.HYDRO_TURBINE.get()));
                slots.add(GuideSlot.machine(144, ModContent.HEAT_RECOVERY.get()));
                details.add(Component.translatable(KEY + "card_power", effects.productionPercent()));
            }
            if (effects.fuelSavingPercent() > 0) {
                details.add(Component.translatable(KEY + "card_fuel", effects.fuelSavingPercent()));
            }
            if (effects.storageFe() > 0) {
                details.add(Component.translatable(KEY + "card_storage", effects.storageFe()));
            }
        }
        return new Page(SolarChimney.id("card/" + id), stack.getHoverName(), slots, details, null);
    }

    private static List<ItemStack> stack(ItemLike item, int count) {
        return List.of(new ItemStack(item, count));
    }

    record GuideSlot(int x, int y, List<ItemStack> items, boolean catalyst) {
        GuideSlot(int x, int y, List<ItemStack> items) {
            this(x, y, items, false);
        }

        static GuideSlot machine(int x, ItemLike item) {
            return new GuideSlot(x, 18, stack(item, 1), true);
        }
    }

    record Page(ResourceLocation id, Component title, List<GuideSlot> slots, List<Component> details, @Nullable Diagram diagram) {
        void draw(GuiGraphics graphics) {
            drawLine(graphics, title, 3, 3, WIDTH - 6, 0xFF202422);
            if (diagram != null) {
                diagram.draw(graphics);
                drawLine(graphics, details.getFirst(), 3, 126, WIDTH - 6, 0xFF343A38);
                return;
            }
            boolean machines = slots.getLast().catalyst();
            if (machines) {
                drawLine(graphics, Component.translatable(KEY + "card_machines"), 25, 22, 70, 0xFF343A38);
            }
            int x = machines ? 3 : 25;
            int y = machines ? 42 : 24;
            for (var detail : details) {
                drawLine(graphics, detail, x, y, WIDTH - x - 4, 0xFF343A38);
                y += 11;
            }
        }
    }

    // Both viewers reserve a fixed height per category. Keep one row per stat even
    // for large modpack values, translated names or a wider resource pack font.
    private static void drawLine(GuiGraphics graphics, Component text, int x, int y, int width, int color) {
        var font = Minecraft.getInstance().font;
        int measured = font.width(text);
        if (measured <= width) {
            graphics.drawString(font, text, x, y, color, false);
            return;
        }
        float scale = (float) width / measured;
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y + (1 - scale) * font.lineHeight / 2, 0);
        pose.scale(scale, scale, 1);
        graphics.drawString(font, text, 0, 0, color, false);
        pose.popPose();
    }

    private record Diagram(boolean mirror, int radius, List<BlockPos> field) {
        void draw(GuiGraphics graphics) {
            drawLine(graphics, Component.translatable(KEY + "shaft_order"), 3, 18, 99, 0xFF343A38);
            drawLine(graphics, Component.translatable(KEY + "top_view"), 106, 18, 57, 0xFF343A38);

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
                        if (x == 0 || z == 0 || SolarConfig.machines().baseCorners()) cell(graphics, centerX, centerY, size, x, z, 0xFF888983);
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
