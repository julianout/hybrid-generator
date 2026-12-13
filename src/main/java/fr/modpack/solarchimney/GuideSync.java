package fr.modpack.solarchimney;

import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.jetbrains.annotations.Nullable;

@EventBusSubscriber(modid = SolarChimney.ID)
record GuideSync(int minHeight, int maxHeight, int minRadius, int maxRadius, List<ResourceLocation> stages)
    implements CustomPacketPayload {
    private static final Type<GuideSync> TYPE = new Type<>(SolarChimney.id("guide"));
    private static final StreamCodec<RegistryFriendlyByteBuf, GuideSync> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, GuideSync::minHeight, ByteBufCodecs.VAR_INT, GuideSync::maxHeight,
        ByteBufCodecs.VAR_INT, GuideSync::minRadius, ByteBufCodecs.VAR_INT, GuideSync::maxRadius,
        ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list(SolarConfig.SHAFT_LIMIT)), GuideSync::stages, GuideSync::new);

    @Nullable private static volatile GuideSync fromServer;
    private static volatile List<TagKey<Block>> clientShafts = List.of();
    private static volatile List<FuelProfile> clientFuels = List.of();

    private static volatile Set<ResourceLocation> clientRunners = Set.of();

    static boolean isClientRunner(BlockState state) {
        return !clientRunners.isEmpty() && clientRunners.contains(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }

    @Override
    public Type<GuideSync> type() {
        return TYPE;
    }

    @Nullable
    static GuideSync client() {
        return fromServer;
    }

    private static void receiveGuide(GuideSync guide) {
        clientShafts = guide.stages().stream().map(id -> TagKey.create(Registries.BLOCK, id)).toList();
        fromServer = guide;
    }

    static boolean isClientShaft(BlockState state) {
        for (var tag : clientShafts) if (state.is(tag)) return true;
        return false;
    }

    static void clearClient() {
        clientShafts = List.of();
        fromServer = null;
        clientRunners = Set.of();
        clientFuels = List.of();
    }

    static List<FuelProfile> fuels() {
        return clientFuels;
    }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional()
            .playToClient(Runners.TYPE, Runners.CODEC, (payload, context) -> clientRunners = Set.copyOf(payload.blocks()))
            .playToClient(TYPE, CODEC, (payload, context) -> receiveGuide(payload))
            .playToClient(FuelProfiles.TYPE, FuelProfiles.CODEC, (payload, context) -> clientFuels = payload.entries());
    }

    @SubscribeEvent
    static void sendGuide(OnDatapackSyncEvent event) {
        var players = event.getRelevantPlayers()
            .filter(player -> player.connection.hasChannel(TYPE) || player.connection.hasChannel(FuelProfiles.TYPE)
                || player.connection.hasChannel(Runners.TYPE)).toList();
        if (players.isEmpty()) {
            return;
        }
        var settings = SolarConfig.settings();
        var data = SolarData.forResources(event.getPlayerList().getServer().getResourceManager());
        var plans = new GuideSync(settings.minHeight(), settings.maxHeight(), settings.minRadius(), settings.maxRadius(), data.tiers().guideStages());
        var fuels = new FuelProfiles(data.fuels().entries().stream().map(FuelProfile::from).toList());
        var runners = new Runners(data.hydroTiers().stages().stream()
            .map(stage -> BuiltInRegistries.BLOCK.getKey(stage.runner())).distinct().toList());
        for (var player : players) {
            if (player.connection.hasChannel(Runners.TYPE)) {
                PacketDistributor.sendToPlayer(player, runners);
            }
            if (player.connection.hasChannel(TYPE)) {
                PacketDistributor.sendToPlayer(player, plans);
            }
            if (player.connection.hasChannel(FuelProfiles.TYPE)) {
                PacketDistributor.sendToPlayer(player, fuels);
            }
        }
    }

    // Optional standalone payload keeps the guide wire format compatible with older clients.
    private record Runners(List<ResourceLocation> blocks) implements CustomPacketPayload {
        private static final Type<Runners> TYPE = new Type<>(SolarChimney.id("hydro_runners"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Runners> CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list(HydroTiers.LIMIT)), Runners::blocks, Runners::new);

        @Override public Type<Runners> type() { return TYPE; }
    }

    record FuelProfile(ResourceLocation id, ResourceLocation itemTag, int tier, int duration, int output) {
        private static final StreamCodec<RegistryFriendlyByteBuf, FuelProfile> CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, FuelProfile::id, ResourceLocation.STREAM_CODEC, FuelProfile::itemTag,
            ByteBufCodecs.VAR_INT, FuelProfile::tier, ByteBufCodecs.VAR_INT, FuelProfile::duration,
            ByteBufCodecs.VAR_INT, FuelProfile::output, FuelProfile::new);

        private static FuelProfile from(Fuels.Entry entry) {
            return new FuelProfile(entry.id(), entry.items().location(), entry.heat().minimumTier(),
                entry.heat().duration(), entry.heat().output());
        }
    }

    private record FuelProfiles(List<FuelProfile> entries) implements CustomPacketPayload {
        private static final Type<FuelProfiles> TYPE = new Type<>(SolarChimney.id("fuel_guide"));
        private static final StreamCodec<RegistryFriendlyByteBuf, FuelProfiles> CODEC = StreamCodec.composite(
            FuelProfile.CODEC.apply(ByteBufCodecs.list()), FuelProfiles::entries, FuelProfiles::new);

        @Override
        public Type<FuelProfiles> type() {
            return TYPE;
        }
    }
}
