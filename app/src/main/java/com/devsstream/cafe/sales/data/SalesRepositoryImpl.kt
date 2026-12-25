package com.devsstream.cafe.sales.data

import com.devsstream.cafe.order.data.local.CafeDatabase
import com.devsstream.cafe.sales.domain.model.DaySummary
import com.devsstream.cafe.sales.domain.model.ItemUnits
import com.devsstream.cafe.sales.domain.repository.SalesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SalesRepositoryImpl @Inject constructor(
    private val db: CafeDatabase
) : SalesRepository {
    override fun observeSummary(day: String): Flow<DaySummary> = db.dao().summary(day).map { row ->
        DaySummary(
            payablePoisha = row.payablePoisha ?: 0,
            orderCount = row.orderCount,
            cashPoisha = row.cashPoisha ?: 0,
            cardPoisha = row.cardPoisha ?: 0,
            unsyncedCount = row.unsyncedCount
        )
    }

    override fun observeTopItem(day: String): Flow<ItemUnits?> = db.dao().topItem(day).map { row ->
        row?.let { ItemUnits(it.productName, it.units ?: 0) }
    }
}
