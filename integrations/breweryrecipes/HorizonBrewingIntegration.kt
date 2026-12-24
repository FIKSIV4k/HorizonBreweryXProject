package dev.jsinco.recipes.integration

import dev.horizon.brewery.api.HorizonBreweryApi
import dev.horizon.brewery.api.BrewRecipeView
import dev.jsinco.recipes.BreweryRecipes
import dev.jsinco.recipes.gui.GuiItem
import dev.jsinco.recipes.recipe.BreweryRecipe
import dev.jsinco.recipes.recipe.BreweryRecipeGroup
import dev.jsinco.recipes.recipe.RecipeDisplay
import dev.jsinco.recipes.recipe.UndiscoveredRecipe
import dev.jsinco.recipes.recipe.process.Ingredient
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import org.bukkit.Bukkit
import org.bukkit.Color
import org.bukkit.inventory.ItemStack
import java.util.Locale

/**
 * Provider adapter for HorizonBrewery's public ServicesManager API.
 *
 * This class is compiled inside a maintained BreweryRecipes 2.1.x build.
 * It does not modify or replace the BreweryX or TheBrewingProject providers.
 */
object HorizonBrewingIntegration : BrewingIntegration {
    private var api: HorizonBreweryApi? = null
    private var recipes: Map<String, BreweryRecipe> = emptyMap()
    private var views: Map<String, BrewRecipeView> = emptyMap()

    private fun api(): HorizonBreweryApi {
        val existing = api
        if (existing != null) return existing
        return Bukkit.getServicesManager().load(HorizonBreweryApi::class.java)
            ?.also { api = it }
            ?: error("HorizonBrewery is present, but its API service is not registered.")
    }

    override fun enable(breweryRecipes: BreweryRecipes) {
        reload()
    }

    override fun reload() {
        val provider = api()
        val latestViews = provider.recipes().associateBy { it.id().lowercase(Locale.ROOT) }
        views = latestViews
        recipes = latestViews.values.associate { view ->
            view.id().lowercase(Locale.ROOT) to convert(view)
        }
    }

    override fun createItem(identifier: String): ItemStack? {
        return api().createDrink(identifier, 1.15).orElse(null)
    }

    override fun createBrew(identifier: String, quality: BrewSpawnQuality): ItemStack? {
        val multiplier = when (quality) {
            BrewSpawnQuality.EXCELLENT -> 1.25
            BrewSpawnQuality.GOOD -> 1.0
            BrewSpawnQuality.BAD -> 0.7
        }
        return api().createDrink(identifier, multiplier).orElse(null)
    }

    override fun spawnBrewPermission(): String = "horizonbrewery.admin"

    override fun brewDisplayName(identifier: String, goodQuality: Boolean): Component? {
        val view = view(identifier) ?: return null
        return MiniMessage.miniMessage().deserialize(view.displayName())
    }

    override fun brewIngredientColor(ingredientKey: String): Color? {
        val view = view(ingredientKey) ?: return null
        return parseColor(view.color())
    }

    override fun ingredientColor(ingredientKey: String): Color? = null

    override fun cookingMinuteTicks(): Long = 1200L

    override fun agingYearTicks(): Long = 24000L

    override fun allRecipes(): Collection<BreweryRecipe> = recipes.values.toList()

    override fun getRecipe(id: String): BreweryRecipe? = recipes[id.lowercase(Locale.ROOT)]

    override fun allGroups(): Collection<String> = listOf("horizonbrewery")

    override fun getGroup(id: String): BreweryRecipeGroup? {
        if (!id.equals("horizonbrewery", ignoreCase = true)) return null
        return BreweryRecipeGroup(
            "horizonbrewery",
            Component.text("HorizonBrewery"),
            allRecipes().toList()
        )
    }

    override fun score(recipe: BreweryRecipe): Double = recipe.score

    override fun scoreDisplayName(recipe: BreweryRecipe): Component? =
        Component.text(String.format(Locale.US, "%.0f%%", recipe.score * 100.0))

    private fun view(id: String): BrewRecipeView? {
        val key = id.lowercase(Locale.ROOT)
        return views[key] ?: run {
            reload()
            views[key]
        }
    }

    private fun convert(view: BrewRecipeView): BreweryRecipe {
        val ingredientMap = view.ingredients().map { (materialName, amount) ->
            val material = materialName.lowercase(Locale.ROOT)
            Ingredient(
                "minecraft:$material",
                Component.translatable("item.minecraft.$material")
            ) to amount
        }.toMap()

        val builder = BreweryRecipe.Builder(view.id())
            .difficulty(0.35)
            .score(0.85)

        // BreweryRecipes has no dedicated fermentation step. Its mix stage is
        // used to communicate the fermentation duration and complete ingredient list.
        if (view.cookingSeconds() > 0L) {
            builder.cook(view.cookingSeconds() * 20L, view.cauldronType(), emptyMap())
        }
        builder.mix(
            maxOf(1L, view.fermentationSeconds() * 20L),
            view.cauldronType(),
            ingredientMap
        )
        if (view.distillationRuns() > 0) {
            builder.distill(view.distillationRuns().toLong())
        }
        if (view.agingSeconds() > 0L) {
            builder.age(view.agingSeconds() * 20L, view.barrelType())
        }
        return builder.build()
    }

    private fun parseColor(hex: String): Color? {
        return try {
            Color.fromRGB(hex.removePrefix("#").toInt(16))
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
