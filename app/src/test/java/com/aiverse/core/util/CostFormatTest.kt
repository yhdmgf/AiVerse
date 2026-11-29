package com.aiverse.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [formatCostUsd] 费用展示分段：零值、极小值、亚分、常规金额。
 */
class CostFormatTest {

    @Test
    fun zeroAndNegative_roundToZeroDollars() {
        assertEquals("$0.00", formatCostUsd(0.0))
        assertEquals("$0.00", formatCostUsd(-1.0))
    }

    @Test
    fun tinyCost_isCollapsed() {
        assertEquals("<$0.0001", formatCostUsd(0.00005))
    }

    @Test
    fun subCent_costUsesFourDecimals() {
        assertEquals("$0.0050", formatCostUsd(0.005))
    }

    @Test
    fun normalCost_usesTwoDecimals() {
        assertEquals("$1.23", formatCostUsd(1.234))
    }
}
