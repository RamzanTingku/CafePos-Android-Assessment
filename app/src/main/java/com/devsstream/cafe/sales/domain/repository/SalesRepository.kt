package com.devsstream.cafe.sales.domain.repository

import com.devsstream.cafe.sales.domain.model.DaySummary
import com.devsstream.cafe.sales.domain.model.ItemUnits
import kotlinx.coroutines.flow.Flow

interface SalesRepository {
    fun observeSummary(day: String): Flow<DaySummary>
    fun observeTopItem(day: String): Flow<ItemUnits?>
}
