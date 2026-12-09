package fr.modpack.solarchimney;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

final class SolarConfig {
    static final int SHAFT_LIMIT = 64;
    static final int RADIUS_LIMIT = 16;
    static final ModConfigSpec SPEC;

    private static final Settings DEFAULTS = new Settings(3, 24, 1, 8, 10, 64, 32, 32, 16_384, 50, 25);
    private static final ModConfigSpec.IntValue MIN_HEIGHT;
    private static final ModConfigSpec.IntValue MAX_HEIGHT;
    private static final ModConfigSpec.IntValue MIN_RADIUS;
    private static final ModConfigSpec.IntValue MAX_RADIUS;
    private static final ModConfigSpec.IntValue RESCAN_TICKS;
    private static final ModConfigSpec.IntValue BASE_OUTPUT;
    private static final ModConfigSpec.IntValue COLLECTOR_OUTPUT;
    private static final ModConfigSpec.IntValue SHAFT_OUTPUT;
    private static final ModConfigSpec.IntValue MAX_OUTPUT;
    private static final ModConfigSpec.IntValue RAIN_PERCENT;
    private static final ModConfigSpec.IntValue THUNDER_PERCENT;
    private static volatile Settings current = DEFAULTS;

    static {
        var builder = new ModConfigSpec.Builder();
        builder.push("structure");
        MIN_HEIGHT = builder.comment("Minimum number of stacked shaft blocks above the turbine.")
            .defineInRange("minimumHeight", DEFAULTS.minHeight(), 1, SHAFT_LIMIT);
        MAX_HEIGHT = builder.comment("Tallest valid shaft. Values under minimumHeight use minimumHeight instead.")
            .defineInRange("maximumHeight", DEFAULTS.maxHeight(), 1, SHAFT_LIMIT);
        MIN_RADIUS = builder.comment("Minimum ring radius of the square collector roof, in blocks from the shaft.")
            .defineInRange("minimumRadius", DEFAULTS.minRadius(), 1, RADIUS_LIMIT);
        MAX_RADIUS = builder.comment("Largest counted collector ring. Values under minimumRadius use minimumRadius instead.")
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
        MAX_OUTPUT = builder.comment("Hard generation cap in FE/t. Set to 0 to disable generation.")
            .defineInRange("maximumFePerTick", DEFAULTS.maxOutput(), 0, Integer.MAX_VALUE);
        RAIN_PERCENT = builder.comment("Percentage of normal sunlight output during rain.")
            .defineInRange("rainOutputPercent", DEFAULTS.rainPercent(), 0, 100);
        THUNDER_PERCENT = builder.comment("Percentage of normal sunlight output during a thunderstorm.")
            .defineInRange("thunderOutputPercent", DEFAULTS.thunderPercent(), 0, 100);
        builder.pop();
        SPEC = builder.build();
    }

    private SolarConfig() {}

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
        }
    }

    private static void update(ModConfigEvent event) {
        if (event.getConfig().getSpec() != SPEC) {
            return;
        }
        int height = MIN_HEIGHT.get();
        int radius = MIN_RADIUS.get();
        current = new Settings(height, Math.max(height, MAX_HEIGHT.get()), radius, Math.max(radius, MAX_RADIUS.get()),
            RESCAN_TICKS.get(), BASE_OUTPUT.get(), COLLECTOR_OUTPUT.get(), SHAFT_OUTPUT.get(), MAX_OUTPUT.get(),
            RAIN_PERCENT.get(), THUNDER_PERCENT.get());
    }

    record Settings(int minHeight, int maxHeight, int minRadius, int maxRadius, int rescanTicks,
                    int baseOutput, int collectorOutput, int shaftOutput, int maxOutput,
                    int rainPercent, int thunderPercent) {}
}
