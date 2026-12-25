package com.devsstream.cafe.catalog.domain.usecase

import com.devsstream.cafe.catalog.domain.model.Catalog
import com.devsstream.cafe.catalog.domain.model.Product
import com.devsstream.cafe.catalog.domain.model.Rule
import com.devsstream.cafe.catalog.domain.model.Selection
import com.devsstream.cafe.catalog.domain.model.Violation

fun validate(selection: Selection, product: Product, catalog: Catalog): List<Violation> {
    val violations = mutableListOf<Violation>()
    val choices = selection.modifiers
    val allowedGroups = product.modifierGroupIds.toSet()

    if (product.sizes.isNotEmpty() && (selection.sizeId == null || product.sizes.none { it.id == selection.sizeId })) {
        violations += Violation("SIZE", "${product.name}: exactly one size is required")
    }

    for (group in catalog.groups) {
        if (group.id !in allowedGroups) continue
        val quantities = choices.filterKeys { key -> group.options.any { it.id == key } }
        val total = quantities.values.sum()
        group.max?.let { if (total > it) violations += Violation(group.id, "${group.name}: maximum $it units") }
        val distinct = quantities.count { it.value > 0 }
        group.maxDistinct?.let { if (distinct > it) violations += Violation(group.id, "${group.name}: maximum $it different options") }
        group.maxPerOption?.let { limit ->
            quantities.filter { it.value > limit }.forEach { (id, _) ->
                val name = group.options.first { it.id == id }.name
                violations += Violation(group.id, "$name: maximum $limit per option")
            }
        }
    }

    for (rule in catalog.rules) {
        val selected = choices.filterValues { it > 0 }.keys
        if (rule.optionId !in selected) continue
        when (rule.type) {
            "requires" -> if (rule.targets.none { it in selected }) {
                violations += Violation(rule.id, "${rule.optionIdName(catalog)} requires one of ${rule.targets.joinToString { it.optionName(catalog) }}")
            }
            "excludes" -> {
                val conflict = rule.targets.filter { it in selected }
                if (conflict.isNotEmpty()) violations += Violation(rule.id, "${rule.optionIdName(catalog)} excludes ${conflict.joinToString { it.optionName(catalog) }}")
            }
        }
    }
    return violations
}

private fun String.optionName(catalog: Catalog) =
    catalog.groups.flatMap { it.options }.firstOrNull { it.id == this }?.name ?: this

private fun Rule.optionIdName(catalog: Catalog) = optionId.optionName(catalog)
