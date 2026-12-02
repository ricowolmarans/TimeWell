package com.timewell.app.data.repo

import androidx.room.withTransaction
import com.timewell.app.data.db.*
import com.timewell.core.*
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ShopRepository @Inject constructor(
    private val db: TimewellDatabase,
    private val ledger: GamificationDao,
    private val shop: ShopDao,
) {
    suspend fun owned(): Set<String> = ShopCatalog.FREE_IDS + shop.all().map { it.itemId }
    suspend fun balance(): Int = Wallet.balance(ledger.earnedCoins(), shop.spent())

    /** Atomic: the balance check and the purchase happen in one transaction, and the item id is the primary key. */
    suspend fun buy(itemId: String): BuyResult = db.withTransaction {
        val r = Wallet.canBuy(itemId, balance(), owned())
        if (r is BuyResult.Ok) shop.insert(PurchaseEntity(itemId, ShopCatalog.byId(itemId)!!.cost, System.currentTimeMillis()))
        r
    }
}
