package com.kragnoth.workbenchwisdom.client;

import com.kragnoth.workbenchwisdom.WorkbenchWisdom;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

@Mod(value = WorkbenchWisdom.MODID, dist = Dist.CLIENT)
public final class WorkbenchWisdomClient {
    public WorkbenchWisdomClient(IEventBus modBus, ModContainer container) {
        modBus.addListener((RegisterMenuScreensEvent e) -> e.register(WorkbenchWisdom.REFORGING_MENU.get(), ReforgingScreen::new));
        // 26.1.2: the recipes the server synced (crafting, stonecutting, smithing), for RecipeIndex on the client
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RecipesReceivedEvent e) ->
                com.kragnoth.workbenchwisdom.rules.RecipeIndex.ClientRecipes.set(e.getRecipeMap()));
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
