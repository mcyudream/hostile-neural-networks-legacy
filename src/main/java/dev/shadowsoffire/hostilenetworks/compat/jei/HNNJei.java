package dev.shadowsoffire.hostilenetworks.compat.jei;

import dev.shadowsoffire.hostilenetworks.*;
import dev.shadowsoffire.hostilenetworks.client.*;
import dev.shadowsoffire.hostilenetworks.data.*;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import mezz.jei.api.*;
import mezz.jei.api.gui.*;
import mezz.jei.api.ingredients.IIngredientRegistry;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

/** Optional, client-side JEI 4 adapter. Its classes are discovered only by JEI. */
@JEIPlugin
public final class HNNJei implements IModPlugin {
    private static final String SIM = "hostilenetworks.simulation", FAB = "hostilenetworks.fabrication";
    private static final int FAB_COLUMNS = 6, FAB_SLOTS = FAB_COLUMNS * 3, FAB_OUTPUT_X = 58, FAB_SLOT_Y = 16;
    private static HNNJei active;
    private IRecipeRegistry recipeRegistry;
    private IIngredientRegistry ingredientRegistry;
    private Map<ResourceLocation, ModelRecipes> registeredModels = new LinkedHashMap<>();

    @Override public void registerItemSubtypes(ISubtypeRegistry registry) {
        registry.registerSubtypeInterpreter(Hostile.item("data_model"), HNNJei::modelSubtype);
        registry.registerSubtypeInterpreter(Hostile.item("prediction"), HNNJei::modelSubtype);
    }

    private static String modelSubtype(ItemStack stack) {
        // Model identity stays the same as the model gains data and through registry reloads.
        NBTTagCompound tag = stack.getTagCompound();
        String id = tag == null ? "" : tag.getString("model");
        if (id.isEmpty()) return ISubtypeRegistry.ISubtypeInterpreter.NONE;
        return id.indexOf(':') < 0 ? HostileNetworks.id(id).toString() : id;
    }

    @Override public void registerCategories(IRecipeCategoryRegistration registry) {
        registry.addRecipeCategories(new Category(registry.getJeiHelpers().getGuiHelper(), false), new Category(registry.getJeiHelpers().getGuiHelper(), true));
    }
    @Override public void register(IModRegistry registry) {
        // JEI's default GuiContainer bounds omit HNN's side tabs and use unscaled logical pixels.
        registry.addGuiScreenHandler(LearnerScreen.class, HNNJei::properties);
        registry.addGuiScreenHandler(MachineScreen.class, HNNJei::properties);
        registry.addGuiScreenHandler(ExpansionScreen.class, HNNJei::properties);
        ingredientRegistry = registry.getIngredientRegistry();
        registeredModels.clear();
        List<Recipe> simulations = new ArrayList<>(), fabrications = new ArrayList<>();
        for (DataModel model : ModelRegistry.models()) {
            ModelRecipes recipes = new ModelRecipes(model);
            registeredModels.put(model.id, recipes);
            for (Recipe recipe : recipes.recipes) (recipe.fabrication ? fabrications : simulations).add(recipe);
        }
        registry.addRecipes(simulations, SIM); registry.addRecipes(fabrications, FAB);
        registry.addRecipeCatalyst(Hostile.stack("sim_chamber"), SIM); registry.addRecipeCatalyst(Hostile.stack("loot_fabricator"), FAB);
        registry.addIngredientInfo(Hostile.stack("data_center"), ItemStack.class, "hnn.ponder.floor", "hnn.ponder.shell", "hnn.ponder.controller", "hnn.ponder.parallel");
        registry.addIngredientInfo(Hostile.stack("data_center_io_port"), ItemStack.class, "hnn.ponder.ports");
        registry.addIngredientInfo(Hostile.stack("merger_camera"), ItemStack.class, "hnn.extra.jei.merge");
        registry.addIngredientInfo(Hostile.stack("blank_extra_data_model"), ItemStack.class, "hnn.extra.jei.merge");
        registry.addIngredientInfo(Hostile.stack("simulator_modeling"), ItemStack.class, "hnn.extra.jei.train");
        for (int v = 1; v <= 4; v++) {
            registry.addRecipeCatalyst(Hostile.stack("ultimate_sim_chamber_v" + v), SIM);
            registry.addRecipeCatalyst(Hostile.stack("ultimate_loot_fabricator_v" + v), FAB);
            registry.addIngredientInfo(Hostile.stack("ultimate_sim_chamber_v" + v), ItemStack.class, "hnn.extra.jei.sim");
            registry.addIngredientInfo(Hostile.stack("ultimate_loot_fabricator_v" + v), ItemStack.class, "hnn.extra.jei.fab");
        }
        if (Hostile.item("digital_agonizer") != null) {
            registry.addIngredientInfo(Hostile.stack("digital_agonizer"), ItemStack.class, "hnn.extra.jei.agonizer");
            registry.addIngredientInfo(Hostile.stack("altar_linker"), ItemStack.class, "hnn.info.altar_linker");
        }
    }

    @Override public void onRuntimeAvailable(IJeiRuntime runtime) {
        recipeRegistry = runtime.getRecipeRegistry();
        active = this;
    }

    public static void refreshModels() {
        if (active != null) active.updateRecipes();
    }

    private void updateRecipes() {
        Map<ResourceLocation, ModelRecipes> updatedModels = new LinkedHashMap<>();
        List<ItemStack> added = new ArrayList<>(), removed = new ArrayList<>();
        for (DataModel model : ModelRegistry.models()) {
            ModelRecipes old = registeredModels.get(model.id);
            if (old != null && old.model.json.equals(model.json)) {
                updatedModels.put(model.id, old);
                continue;
            }
            if (old != null) {
                removeRecipes(old);
            } else {
                added.add(ModelStack.create(model, false));
                added.add(ModelStack.create(model, true));
            }
            ModelRecipes replacement = new ModelRecipes(model);
            for (Recipe recipe : replacement.recipes) recipeRegistry.addRecipe(recipe, recipe.category());
            updatedModels.put(model.id, replacement);
        }
        for (ModelRecipes old : registeredModels.values()) {
            if (updatedModels.containsKey(old.model.id)) continue;
            removeRecipes(old);
            removed.add(ModelStack.create(old.model, false));
            removed.add(ModelStack.create(old.model, true));
        }
        if (!removed.isEmpty()) ingredientRegistry.removeIngredientsAtRuntime(VanillaTypes.ITEM, removed);
        if (!added.isEmpty()) ingredientRegistry.addIngredientsAtRuntime(VanillaTypes.ITEM, added);
        registeredModels = updatedModels;
    }

    private void removeRecipes(ModelRecipes model) {
        for (Recipe recipe : model.recipes) recipeRegistry.removeRecipe(recipe, recipe.category());
    }

    private record ModelRecipes(DataModel model, List<Recipe> recipes) {
        ModelRecipes(DataModel model) {
            this(model, model.drops.isEmpty() ? List.of(new Recipe(model, false)) : List.of(new Recipe(model, false), new Recipe(model, true)));
        }
    }

    private static IGuiProperties properties(ResponsiveContainer screen) {
        Rectangle area = screen.getVisibleArea();
        ScaledResolution resolution = new ScaledResolution(Minecraft.getMinecraft());
        return new IGuiProperties() {
            @Override public Class<? extends net.minecraft.client.gui.GuiScreen> getGuiClass() { return screen.getClass(); }
            @Override public int getGuiLeft() { return area.x; }
            @Override public int getGuiTop() { return area.y; }
            @Override public int getGuiXSize() { return area.width; }
            @Override public int getGuiYSize() { return area.height; }
            @Override public int getScreenWidth() { return resolution.getScaledWidth(); }
            @Override public int getScreenHeight() { return resolution.getScaledHeight(); }
        };
    }
    private record Recipe(DataModel model, boolean fabrication) implements IRecipeWrapper {
        String category() { return fabrication ? FAB : SIM; }

        @Override public void getIngredients(IIngredients ingredients) {
            if (fabrication) {
                ingredients.setInput(VanillaTypes.ITEM, ModelStack.create(model, true));
                List<List<ItemStack>> outputs = new ArrayList<>();
                for (int i = 0; i < Math.min(FAB_SLOTS, model.drops.size()); i++) {
                    // Larger custom pools cycle in the same slots while every drop remains searchable.
                    List<ItemStack> slot = new ArrayList<>();
                    for (int j = i; j < model.drops.size(); j += FAB_SLOTS) slot.add(model.drops.get(j).copy());
                    outputs.add(slot);
                }
                ingredients.setOutputLists(VanillaTypes.ITEM, outputs);
            } else {
                ItemStack stack = ModelStack.create(model, false);
                ModelStack.setData(stack, model.required(ModelRegistry.tiers().getLast()));
                ingredients.setInputLists(VanillaTypes.ITEM, List.of(List.of(stack), model.inputs));
                ItemStack prediction = ModelStack.create(model, true);
                ingredients.setOutputs(VanillaTypes.ITEM, model.baseDrop.isEmpty() ? List.of(prediction) : List.of(model.baseDrop, prediction));
            }
        }
        @Override public void drawInfo(Minecraft mc, int width, int height, int mx, int my) {
            if (fabrication) {
                mc.fontRenderer.drawString(I18n.format("hnn.jei.fab.choose_one"), FAB_OUTPUT_X, 4, 0x555555);
                mc.fontRenderer.drawString("→", 36, FAB_SLOT_Y + 5, 0x555555);
                mc.fontRenderer.drawString(I18n.format("hnn.jei.fab.power", HostileConfig.fabPowerCost), 4, 76, 0x555555);
                String duration = I18n.format("hnn.jei.fab.duration", 60);
                mc.fontRenderer.drawString(duration, width - 4 - mc.fontRenderer.getStringWidth(duration), 76, 0x555555);
            } else {
                mc.fontRenderer.drawString(I18n.format("hnn.model_cost", model.simCost), 4, 44, 0x555555);
                mc.fontRenderer.drawString("240 ticks / Inference", 4, 58, 0x555555);
                mc.fontRenderer.drawString(I18n.format("hnn.jei_training"), 4, 72, 0x555555);
            }
        }
    }
    private static final class Category implements IRecipeCategory<Recipe> {
        private final IDrawable background, icon, slot;
        private final boolean fab;
        Category(IGuiHelper helper, boolean fab) {
            this.fab = fab;
            background = helper.createBlankDrawable(170, 88);
            icon = helper.createDrawableIngredient(Hostile.stack(fab ? "loot_fabricator" : "sim_chamber"));
            slot = helper.getSlotDrawable();
        }
        @Override public String getUid() { return fab ? FAB : SIM; }
        @Override public String getTitle() { return I18n.format("block.hostilenetworks." + (fab ? "loot_fabricator" : "sim_chamber")); }
        @Override public String getModName() { return "Hostile Neural Networks"; }
        @Override public IDrawable getBackground() { return background; }
        @Override public IDrawable getIcon() { return icon; }
        @Override public void setRecipe(IRecipeLayout layout, Recipe recipe, IIngredients ingredients) {
            IGuiItemStackGroup slots = layout.getItemStacks();
            List<List<ItemStack>> inputs = ingredients.getInputs(VanillaTypes.ITEM);
            List<List<ItemStack>> outputs = ingredients.getOutputs(VanillaTypes.ITEM);
            for (int i = 0; i < inputs.size(); i++) {
                slots.init(i, true, 4 + i * 26, fab ? FAB_SLOT_Y : 12);
                if (fab) slots.setBackground(i, slot);
                slots.set(i, inputs.get(i));
            }
            for (int i = 0; i < outputs.size(); i++) {
                int index = inputs.size() + i;
                int x = fab ? FAB_OUTPUT_X + i % FAB_COLUMNS * 18 : 106 + i * 26;
                int y = fab ? FAB_SLOT_Y + i / FAB_COLUMNS * 18 : 12;
                slots.init(index, false, x, y);
                if (fab) slots.setBackground(index, slot);
                slots.set(index, outputs.get(i));
            }
        }
    }
}
