package com.kragnoth.workbenchwisdom.rules;

import com.kragnoth.workbenchwisdom.WorkbenchWisdom;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Sends the bench rules to clients. The datapack sync event comes just before the recipes are sent, both on joining
 * and on {@code /reload}, so the rules are in place before JEI (which waits for the recipes) builds its lists.
 */
public final class RulesSync {
    private RulesSync() {}

    public record Payload(BenchRules rules) implements CustomPacketPayload {
        public static final Type<Payload> TYPE = new Type<>(WorkbenchWisdom.id("rules"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Payload> STREAM_CODEC =
                BenchRules.STREAM_CODEC.map(Payload::new, Payload::rules);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * 26.1.2: the stonecutter lists every recipe for its input without asking the recipe itself, so family cuts it
     * doesn't need (it has the cut already, or they're off in the config) come out of its list here, before it's sent.
     */
    public static void dropDoubledCuts(net.minecraft.server.level.ServerLevel level) {
        var recipes = level.recipeAccess();
        var all = recipes.stonecutterRecipes.entries();
        var kept = all.stream().filter(c -> !(c.recipe().recipe().map(h -> (Object) h.value()).orElse(null)
                instanceof com.kragnoth.workbenchwisdom.recipe.FamilyCutRecipe cut) || cut.isNeeded(level)).toList();
        if (kept.size() < all.size()) {
            recipes.stonecutterRecipes = new net.minecraft.world.item.crafting.SelectableRecipe.SingleInputSet<>(kept);
        }
    }

    public static void register(RegisterPayloadHandlersEvent e) {
        e.registrar("1").optional().playToClient(Payload.TYPE, Payload.STREAM_CODEC, (p, ctx) -> ClientRules.set(p.rules()));
    }

    public static void onSync(OnDatapackSyncEvent e) {
        dropDoubledCuts(e.getPlayerList().getServer().overworld());
        BenchRules rules = ServerRules.get(e.getPlayerList().getServer());
        Payload p = new Payload(rules);
        e.getRelevantPlayers().forEach(player -> PacketDistributor.sendToPlayer(player, p));
    }
}
