package fr.modpack.solarchimney;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

final class SolarConfig {
    static final int MAX_TANK = 1_000_000;
    static final int SHAFT_LIMIT = 64;
    static final int RADIUS_LIMIT = 16;
    static final Cooling DEFAULT_COOLING = new Cooling(true, 16_000, 35);
    static final ModConfigSpec SPEC;

    private static final Settings DEFAULTS = new Settings(3, 24, 1, 8, 10, 64, 32, 32, 16_384, 50, 25,
        10, 10, UpgradeCards.readDefinitions(UpgradeCards.defaults()), DEFAULT_COOLING, true, 1, false, List.of());
    private static final ModConfigSpec.IntValue MIN_HEIGHT;
    private static final ModConfigSpec.IntValue MAX_HEIGHT;
    private static final ModConfigSpec.IntValue MIN_RADIUS;
    private static final ModConfigSpec.IntValue MAX_RADIUS;
    private static final ModConfigSpec.IntValue RESCAN_TICKS;
    private static final ModConfigSpec.IntValue BASE_OUTPUT;
    private static final ModConfigSpec.IntValue COLLECTOR_OUTPUT;
    private static final ModConfigSpec.IntValue SHAFT_OUTPUT;
    private static final ModConfigSpec.IntValue MAX_OUTPUT;
    private static final ModConfigSpec.ConfigValue<List<? extends Integer>> TIER_CAPS;
    private static final ModConfigSpec.IntValue RAIN_PERCENT;
    private static final ModConfigSpec.IntValue THUNDER_PERCENT;
    private static final ModConfigSpec.IntValue MAX_UPGRADE_CARDS;
    private static final ModConfigSpec.IntValue UPGRADE_BONUS_PER_CARD;
    private static final ModConfigSpec.BooleanValue PRODUCTION_CARD_ENABLED;
    private static final ModConfigSpec.IntValue PRODUCTION_CARD_MINIMUM_TIER;
    private static final ModConfigSpec.ConfigValue<List<? extends UnmodifiableConfig>> UPGRADE_CARDS;
    private static final ModConfigSpec.BooleanValue TEAM_ACCESS_ONLY;
    private static final ModConfigSpec.BooleanValue COOLING_ENABLED;
    private static final ModConfigSpec.IntValue COOLANT_FE_PER_MB;
    private static final ModConfigSpec.IntValue DRY_OUTPUT_PERCENT;
    private static volatile Settings current = DEFAULTS;

    private static final ModConfigSpec.IntValue SOLAR_MB, HYDRO_MB, HEAT_MB;
    private static final ModConfigSpec.BooleanValue BASE_CORNERS, SHAFT_CORNERS;

    static {
        var builder = new ModConfigSpec.Builder();
        builder.push("tanks");
        SOLAR_MB = builder.defineInRange("solarCapacityMb", TurbineCooling.TANK_CAPACITY, 1, MAX_TANK);
        HYDRO_MB = builder.defineInRange("hydroCapacityMb", HydroIntakeEntity.CAPACITY, 1, MAX_TANK);
        HEAT_MB = builder.defineInRange("heatCapacityMb", HeatRecoveryEntity.CAPACITY, 1, MAX_TANK);
        builder.pop();
        builder.push("structure");
        BASE_CORNERS = builder.comment("Include the four corner casings on the solar foundation.")
            .define("solarBaseCorners", true);
        SHAFT_CORNERS = builder.comment("Include the four corner casings on each solar tower layer.")
            .define("solarShaftCorners", true);
        MIN_HEIGHT = builder.comment("Minimum chimney height for the glass canopy layout.")
            .defineInRange("minimumHeight", DEFAULTS.minHeight(), 1, SHAFT_LIMIT);
        MAX_HEIGHT = builder.comment("Tallest valid shaft. Values under minimumHeight use minimumHeight instead.")
            .defineInRange("maximumHeight", DEFAULTS.maxHeight(), 1, SHAFT_LIMIT);
        MIN_RADIUS = builder.comment("Minimum canopy ring radius. A mirror field needs four aimed mirrors per unit.")
            .defineInRange("minimumRadius", DEFAULTS.minRadius(), 1, RADIUS_LIMIT);
        MAX_RADIUS = builder.comment("Largest counted canopy ring. Mirror range is this value plus two blocks.")
            .defineInRange("maximumRadius", DEFAULTS.maxRadius(), 1, RADIUS_LIMIT);
        RESCAN_TICKS = builder.comment("Ticks between roof, shaft and shade checks.")
            .defineInRange("rescanTicks", DEFAULTS.rescanTicks(), 1, 200);
        builder.pop();

        builder.push("generation");
        BASE_OUTPUT = builder.comment("Flat generation of a complete turbine in FE/t before sunlight and weather.")
            .defineInRange("baseFePerTick", DEFAULTS.baseOutput(), 0, 1_000_000);
        COLLECTOR_OUTPUT = builder.comment("Additional FE/t per collector before sunlight and weather.")
            .defineInRange("fePerCollector", DEFAULTS.collectorOutput(), 0, 1_000_000);
        SHAFT_OUTPUT = builder.comment("Additional FE/t per installed shaft block before sunlight and weather.")
            .defineInRange("fePerShaft", DEFAULTS.shaftOutput(), 0, 1_000_000);
        MAX_OUTPUT = builder.comment("Generation cap in FE/t before upgrade cards. Set to 0 to disable generation.")
            .defineInRange("maximumFePerTick", DEFAULTS.maxOutput(), 0, Integer.MAX_VALUE);
        TIER_CAPS = builder.comment("Optional solar FE/t ceilings by tier (T1 first), before cards.",
                "Missing tiers use maximumFePerTick. The global ceiling always applies.")
            .defineListAllowEmpty("tierCaps", () -> List.<Integer>of(), () -> DEFAULTS.maxOutput(),
                value -> value instanceof Integer cap && cap >= 0);
        RAIN_PERCENT = builder.comment("Percentage of normal sunlight output during rain.")
            .defineInRange("rainOutputPercent", DEFAULTS.rainPercent(), 0, 100);
        THUNDER_PERCENT = builder.comment("Percentage of normal sunlight output during a thunderstorm.")
            .defineInRange("thunderOutputPercent", DEFAULTS.thunderPercent(), 0, 100);
        builder.pop();

        builder.push("upgrades");
        MAX_UPGRADE_CARDS = builder.comment("Maximum installed cards across all upgrade slots. Set to 0 to disable upgrades.")
            .defineInRange("maxCards", DEFAULTS.maxUpgradeCards(), 0, Item.DEFAULT_MAX_STACK_SIZE);
        UPGRADE_BONUS_PER_CARD = builder.comment("Production bonus in percent for each standard upgrade card.")
            .defineInRange("bonusPercentPerCard", DEFAULTS.upgradeBonusPerCard(), 0, UpgradeCards.MAX_PERCENT_PER_CARD);
        PRODUCTION_CARD_ENABLED = builder.comment("Whether standard production cards can be used as upgrades.")
            .define("productionCardEnabled", DEFAULTS.productionCardEnabled());
        PRODUCTION_CARD_MINIMUM_TIER = builder.comment("Minimum generator tier to install or activate a standard production card.")
            .defineInRange("productionCardMinimumTier", DEFAULTS.productionCardMinimumTier(), 1, SHAFT_LIMIT + 1);
        UPGRADE_CARDS = builder.comment("Extra upgrade cards. Craft a standard card with the item or #item_tag in craftWith.",
                "Optional minimumTier defaults to 1. Set enabled = true to activate a variant. Color uses RGB hex.",
                "Optional icon: production, efficiency or storage.")
            .defineListAllowEmpty("cards", UpgradeCards::defaults, () -> UpgradeCards.defaults().getFirst(),
                value -> value instanceof UnmodifiableConfig);
        builder.pop();

        builder.push("cooling");
        COOLING_ENABLED = builder.comment("Whether Turbines heat up and use water to sustain generation.")
            .define("enabled", DEFAULT_COOLING.enabled());
        COOLANT_FE_PER_MB = builder.comment("Default energy per millibucket for coolants without a recipe profile override.")
            .defineInRange("fePerMillibucket", DEFAULT_COOLING.fePerMillibucket(), 1, Integer.MAX_VALUE);
        DRY_OUTPUT_PERCENT = builder.comment("Percentage of generation available at maximum temperature.")
            .defineInRange("dryOutputPercent", DEFAULT_COOLING.dryOutputPercent(), 1, 100);
        builder.pop();
        builder.push("access");
        TEAM_ACCESS_ONLY = builder.comment("Restricts manual controls on player-placed solar turbines only to their owner and FTB Teams teammates.",
                "Older turbines without an owner stay public. Automation is unaffected.")
            .define("teamAccessOnly", DEFAULTS.teamAccessOnly());
        builder.pop();
        SPEC = builder.build();
    }

    private SolarConfig() {}

    private static volatile Machines machines = new Machines(8000, 8000, 2000, true, true);
    static Machines machines() { return machines; }
    record Machines(int solar, int hydro, int heat, boolean baseCorners, boolean shaftCorners) {
        boolean corner(int y) { return y == 0 ? baseCorners : shaftCorners; }
    }

    static void registerListeners(IEventBus modBus) {
        modBus.addListener(SolarConfig::onLoading);
        modBus.addListener(SolarConfig::onReloading);
        modBus.addListener(SolarConfig::onUnloading);
    }

    static Settings settings() {
        return current;
    }

    private static void onLoading(ModConfigEvent.Loading event) {
        update(event);
    }

    private static void onReloading(ModConfigEvent.Reloading event) {
        update(event);
    }

    private static void onUnloading(ModConfigEvent.Unloading event) {
        if (event.getConfig().getSpec() == SPEC) {
            current = DEFAULTS;
            machines = new Machines(8000, 8000, 2000, true, true);
        }
    }

    private static void update(ModConfigEvent event) {
        if (event.getConfig().getSpec() != SPEC) {
            return;
        }
        machines = new Machines(SOLAR_MB.get(), HYDRO_MB.get(), HEAT_MB.get(), BASE_CORNERS.get(), SHAFT_CORNERS.get());
        int height = MIN_HEIGHT.get();
        int radius = MIN_RADIUS.get();
        current = new Settings(height, Math.max(height, MAX_HEIGHT.get()), radius, Math.max(radius, MAX_RADIUS.get()),
            RESCAN_TICKS.get(), BASE_OUTPUT.get(), COLLECTOR_OUTPUT.get(), SHAFT_OUTPUT.get(), MAX_OUTPUT.get(),
            RAIN_PERCENT.get(), THUNDER_PERCENT.get(), MAX_UPGRADE_CARDS.get(), UPGRADE_BONUS_PER_CARD.get(),
            UpgradeCards.readDefinitions(UPGRADE_CARDS.get()),
            new Cooling(COOLING_ENABLED.get(), COOLANT_FE_PER_MB.get(), DRY_OUTPUT_PERCENT.get()),
            PRODUCTION_CARD_ENABLED.get(), PRODUCTION_CARD_MINIMUM_TIER.get(), TEAM_ACCESS_ONLY.get(), List.copyOf(TIER_CAPS.get()));
    }

    record Settings(int minHeight, int maxHeight, int minRadius, int maxRadius, int rescanTicks,
                    int baseOutput, int collectorOutput, int shaftOutput, int maxOutput,
                    int rainPercent, int thunderPercent, int maxUpgradeCards, int upgradeBonusPerCard,
                    Map<String, UpgradeCards.Definition> upgradeCards, Cooling cooling, boolean productionCardEnabled,
                    int productionCardMinimumTier, boolean teamAccessOnly, List<Integer> tierCaps) {
        int maxOutput(int tier) {
            return tier < 1 || tier > tierCaps.size() ? maxOutput : Math.min(maxOutput, tierCaps.get(tier - 1));
        }

        int upgradeSlots() {
            return GeneratorUpgrades.activeSlots(this, GeneratorUpgrades.Support.ALL);
        }
    }

    record Cooling(boolean enabled, int fePerMillibucket, int dryOutputPercent) {}
}
