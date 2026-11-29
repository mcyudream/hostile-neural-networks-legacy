package dev.shadowsoffire.hostilenetworks.dev;

import com.google.gson.JsonArray;
import dev.shadowsoffire.hostilenetworks.HostileConfig;
import dev.shadowsoffire.hostilenetworks.HostileNetworks;
import dev.shadowsoffire.hostilenetworks.data.DataModel;
import dev.shadowsoffire.hostilenetworks.data.ModelRegistry;
import dev.shadowsoffire.hostilenetworks.data.ModelStack;
import java.util.List;
import java.util.function.BiConsumer;
import mezz.jei.api.*;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IRecipeWrapper;
import net.minecraft.item.ItemStack;

/** Optional JEI test plugin, never shipped with the mod. */
@JEIPlugin
public final class JeiSmoke implements IModPlugin {
    private static final String SIM = "hostilenetworks.simulation", FAB = "hostilenetworks.fabrication";
    private static IJeiRuntime runtime;
    @Override public void onRuntimeAvailable(IJeiRuntime value) { runtime = value; }

    @SuppressWarnings("unchecked")
    public static void verify(BiConsumer<Boolean, String> check) {
        check.accept(runtime != null, "JEI initializes its optional HNN plugin in the client");
        IRecipeRegistry registry = runtime.getRecipeRegistry();
        IRecipeCategory<IRecipeWrapper> sim = registry.getRecipeCategory(SIM), fab = registry.getRecipeCategory(FAB);
        check.accept(sim != null && fab != null, "JEI discovers both simulation and fabrication categories");
        check.accept(registry.getRecipeWrappers(sim).size() == ModelRegistry.models().size(), "JEI simulation recipes cover every loaded model");
        check.accept(registry.getRecipeWrappers(fab).size() == ModelRegistry.models().stream().filter(model -> !model.drops.isEmpty()).count(),
                "JEI registers one fabrication recipe per model with selectable drops");
        for (DataModel model : ModelRegistry.models()) {
            ItemStack prediction = ModelStack.create(model, true);
            var fromPrediction = registry.getRecipeWrappers(sim, registry.createFocus(IFocus.Mode.OUTPUT, prediction));
            ItemStack trained = ModelStack.create(model, false);
            ModelStack.setData(trained, 7);
            ModelStack.iteration(trained);
            if (model.id.getNamespace().equals("hostilenetworks")) ModelStack.tag(trained).setString("model", model.id.getPath());
            check.accept(fromPrediction.size() == 1 && fromPrediction.equals(registry.getRecipeWrappers(sim, registry.createFocus(IFocus.Mode.INPUT, trained))),
                    model.id + " prediction and trained model find the same simulation recipe");
            if (!model.drops.isEmpty()) verifyDrops(check, registry, fab, model);
        }
        verifySync(check, registry, fab);
        runtime.getRecipesGui().showCategories(List.of(SIM));
    }

    private static void verifyDrops(BiConsumer<Boolean, String> check, IRecipeRegistry registry, IRecipeCategory<IRecipeWrapper> fab, DataModel model) {
        var focus = registry.createFocus(IFocus.Mode.INPUT, ModelStack.create(model, true));
        var recipes = registry.getRecipeWrappers(fab, focus);
        check.accept(recipes.size() == 1, model.id + " prediction has one fabrication use");
        IRecipeWrapper recipe = recipes.getFirst();
        var slots = registry.createRecipeLayoutDrawable(fab, recipe, focus).getItemStacks().getGuiIngredients();
        var drops = slots.values().stream().filter(slot -> !slot.isInput()).flatMap(slot -> slot.getAllIngredients().stream()).toList();
        check.accept(drops.size() == model.drops.size() && model.drops.stream().allMatch(drop -> drops.stream().anyMatch(shown -> ItemStack.areItemStacksEqual(drop, shown))),
                model.id + " displays all selectable drops with their configured counts");
        check.accept(model.drops.stream().allMatch(drop -> registry.getRecipeWrappers(fab, registry.createFocus(IFocus.Mode.OUTPUT, drop)).contains(recipe)),
                model.id + " is discoverable from each selectable drop");
    }

    private static void verifySync(BiConsumer<Boolean, String> check, IRecipeRegistry registry, IRecipeCategory<IRecipeWrapper> fab) {
        var initial = ModelRegistry.snapshot();
        var updated = initial.deepCopy();
        var models = updated.getAsJsonObject("models");
        var sheep = ModelRegistry.get("sheep");
        var fixture = models.remove(sheep.id.toString()).getAsJsonObject();
        String fixtureId = "hnn_verification:jei_fixture", fixtureName = "HNN Test Loot";
        fixture.addProperty("name", fixtureName);
        fixture.getAsJsonArray("fabricator_drops").add("minecraft:paper");
        fixture.getAsJsonArray("fabricator_drops").add("minecraft:book");
        models.add(fixtureId, fixture);
        JsonArray zombieDrops = new JsonArray();
        zombieDrops.add("minecraft:emerald");
        models.getAsJsonObject("hostilenetworks:zombie").add("fabricator_drops", zombieDrops);

        var filter = runtime.getIngredientFilter();
        String oldFilter = filter.getFilterText();
        var config = HostileConfig.syncTag();
        var removed = registry.createFocus(IFocus.Mode.INPUT, ModelStack.create(sheep, true));
        var zombie = ModelRegistry.get("zombie");
        var zombieUse = registry.createFocus(IFocus.Mode.INPUT, ModelStack.create(zombie, true));
        var oldRecipe = registry.getRecipeWrappers(fab, zombieUse).getFirst();
        var oldDrop = registry.createFocus(IFocus.Mode.OUTPUT, zombie.drops.getFirst());
        try {
            HostileNetworks.proxy.receiveRegistry(updated.toString(), config);
            check.accept(registry.getRecipeWrappers(fab, removed).isEmpty(), "JEI drops recipes removed by model synchronization");
            DataModel added = ModelRegistry.get(fixtureId);
            verifyDrops(check, registry, fab, added);
            verifyDrops(check, registry, fab, ModelRegistry.get("zombie"));
            var replacement = registry.getRecipeWrappers(fab, zombieUse).getFirst();
            var oldDropRecipes = registry.getRecipeWrappers(fab, oldDrop);
            check.accept(!oldDropRecipes.contains(oldRecipe) && !oldDropRecipes.contains(replacement),
                    "JEI drops old output lookups when a synced model changes");
            filter.setFilterText("hnn test loot");
            check.accept(filter.getFilteredIngredients().stream().filter(value -> value instanceof ItemStack stack && ModelStack.model(stack) == added).count() == 2,
                    "JEI search lists both the newly synchronized model and its prediction");
        } finally {
            HostileNetworks.proxy.receiveRegistry(initial.toString(), config);
            filter.setFilterText(oldFilter);
        }
        check.accept(registry.getRecipeWrappers(fab, removed).size() == 1, "JEI restores the original fabrication uses on the next synchronization");
    }
    public static void verifyArea(BiConsumer<Boolean, String> check, String name) throws ReflectiveOperationException {
        var screen = (dev.shadowsoffire.hostilenetworks.client.ResponsiveContainer) net.minecraft.client.Minecraft.getMinecraft().currentScreen;
        var overlay = runtime.getIngredientListOverlay();
        var field = overlay.getClass().getDeclaredField("displayArea"); field.setAccessible(true);
        var area = (java.awt.Rectangle) field.get(overlay);
        if (area == null || area.intersects(screen.getVisibleArea())) throw new IllegalStateException("JEI overlap for " + name + ": list=" + area + ", HNN=" + screen.getVisibleArea());
        check.accept(true, "JEI item list leaves the " + name + " unobstructed");
    }
    public static void fabrication() {
        var prediction = ModelStack.create(ModelRegistry.get("sheep"), true);
        runtime.getRecipesGui().show(runtime.getRecipeRegistry().createFocus(IFocus.Mode.INPUT, prediction));
    }
}
