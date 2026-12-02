package com.timewell.core

/** Everything sold here is cosmetic. No item has a field that could touch limits, budgets or time. */
enum class ShopCategory { THEME, AVATAR, LAYOUT, FRAME, BADGE_STYLE, WALLPAPER }

data class ShopItem(val id: String, val category: ShopCategory, val name: String, val cost: Int)

object ShopCatalog {
    private fun i(id: String, c: ShopCategory, name: String, cost: Int) = ShopItem(id, c, name, cost)
    val ITEMS: List<ShopItem> = listOf(
        i("theme_cyan", ShopCategory.THEME, "Cyan Core", 0),
        i("theme_violet", ShopCategory.THEME, "Violet Pulse", 300),
        i("theme_emerald", ShopCategory.THEME, "Emerald Grid", 300),
        i("theme_amber", ShopCategory.THEME, "Amber Signal", 300),
        i("theme_mono", ShopCategory.THEME, "Mono Ice", 400),
        i("avatar_hex", ShopCategory.AVATAR, "Hex", 0),
        i("avatar_triangle", ShopCategory.AVATAR, "Vector", 150),
        i("avatar_ring", ShopCategory.AVATAR, "Ring", 150),
        i("avatar_grid", ShopCategory.AVATAR, "Grid", 200),
        i("avatar_bolt", ShopCategory.AVATAR, "Bolt", 250),
        i("avatar_orbit", ShopCategory.AVATAR, "Orbit", 250),
        i("layout_command", ShopCategory.LAYOUT, "Command", 0),
        i("layout_compact", ShopCategory.LAYOUT, "Compact", 200),
        i("layout_focus", ShopCategory.LAYOUT, "Focus Ring", 300),
        i("frame_thin", ShopCategory.FRAME, "Thin", 0),
        i("frame_double", ShopCategory.FRAME, "Double", 200),
        i("frame_glow", ShopCategory.FRAME, "Glow", 350),
        i("badge_outline", ShopCategory.BADGE_STYLE, "Outline", 0),
        i("badge_solid", ShopCategory.BADGE_STYLE, "Solid", 150),
        i("badge_glow", ShopCategory.BADGE_STYLE, "Glow", 250),
    ) + (1..6).map { i("wallpaper_%02d".format(it), ShopCategory.WALLPAPER, "Wallpaper %02d".format(it), 400) }

    fun byId(id: String) = ITEMS.firstOrNull { it.id == id }
    val FREE_IDS: Set<String> = ITEMS.filter { it.cost == 0 }.map { it.id }.toSet()
    fun defaultFor(c: ShopCategory): String? = ITEMS.firstOrNull { it.category == c && it.cost == 0 }?.id
}

sealed interface BuyResult {
    data object Ok : BuyResult
    data object Unknown : BuyResult
    data object AlreadyOwned : BuyResult
    data class NotEnough(val missing: Int) : BuyResult
}

object Wallet {
    fun balance(earned: Int, spent: Int) = earned - spent

    fun canBuy(itemId: String, balance: Int, owned: Set<String>): BuyResult {
        val item = ShopCatalog.byId(itemId) ?: return BuyResult.Unknown
        if (itemId in owned || itemId in ShopCatalog.FREE_IDS) return BuyResult.AlreadyOwned
        return if (balance >= item.cost) BuyResult.Ok else BuyResult.NotEnough(item.cost - balance)
    }
}
