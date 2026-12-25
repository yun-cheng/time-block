package dev.timeblock.shared

import androidx.compose.ui.graphics.Color
import dev.timeblock.core.BlockCategory
import dev.timeblock.core.BlockCell
import dev.timeblock.core.BlockLog
import dev.timeblock.core.Mood
import dev.timeblock.core.RGB

fun RGB.toColor(alpha: Float = 1f): Color = Color(r.toFloat(), g.toFloat(), b.toFloat(), alpha)

fun hexColor(hex: Int, alpha: Float = 1f): Color = RGB.hex(hex).toColor(alpha)

/** How a block is filled. */
sealed interface CellPaint {
    data class Solid(val color: Color) : CellPaint

    /** A future block with something pre-logged; calendar events are dashed. */
    data class Planned(val color: Color, val dashed: Boolean) : CellPaint

    data class Empty(val color: Color) : CellPaint
}

/** Colors for one mood, as TimeBlockUI's `MoodTheme`. Calm moods follow light/dark mode; past bedtime it is always
 *  dark. */
class MoodTheme(val mood: Mood, isDark: Boolean) {
    val backgroundTop: Color
    val backgroundBottom: Color
    val text: Color
    val secondaryText: Color

    /** Counter color and highlights. */
    val accent: Color
    val emptyBlock: Color
    val unloggedBlock: Color
    val overtimeBlock: Color

    /** A block set aside to wind down with nothing planned, and one that went unlogged. */
    val windDownEmptyBlock: Color
    val windDownUnloggedBlock: Color

    init {
        when (mood) {
            Mood.CALM, Mood.WIND_DOWN -> {
                val warm = mood == Mood.WIND_DOWN
                if (isDark) {
                    backgroundTop = hexColor(if (warm) 0x2B2017 else 0x1D1F24)
                    backgroundBottom = hexColor(if (warm) 0x17110C else 0x121317)
                    text = Color.White.copy(alpha = 0.93f)
                    secondaryText = Color.White.copy(alpha = 0.55f)
                    emptyBlock = Color.White.copy(alpha = 0.09f)
                    unloggedBlock = Color.White.copy(alpha = 0.24f)
                } else {
                    backgroundTop = hexColor(if (warm) 0xFFF3E2 else 0xFAFAF8)
                    backgroundBottom = hexColor(if (warm) 0xF5E1C8 else 0xEDEDE9)
                    text = Color.Black.copy(alpha = 0.88f)
                    secondaryText = Color.Black.copy(alpha = 0.5f)
                    emptyBlock = Color.Black.copy(alpha = 0.07f)
                    unloggedBlock = Color.Black.copy(alpha = 0.2f)
                }
                accent = if (warm) windDownHue else text
                overtimeBlock = hexColor(0xC0182A)
                windDownEmptyBlock = windDownHue.copy(alpha = if (isDark) 0.2f else 0.22f)
                windDownUnloggedBlock = windDownHue.copy(alpha = 0.5f)
            }
            Mood.UNEASY -> {
                backgroundTop = hexColor(0x241518)
                backgroundBottom = hexColor(0x0F0A0B)
                text = hexColor(0xF3DADA)
                secondaryText = hexColor(0xF3DADA, 0.55f)
                accent = hexColor(0xFF4D4D)
                emptyBlock = Color.White.copy(alpha = 0.07f)
                unloggedBlock = hexColor(0x5A3A3D)
                overtimeBlock = hexColor(0xB0303C)
                // Past bedtime, the time to wind down has gone by like the rest.
                windDownEmptyBlock = emptyBlock
                windDownUnloggedBlock = unloggedBlock
            }
            Mood.DREAD -> {
                backgroundTop = hexColor(0x2E0609)
                backgroundBottom = hexColor(0x0B0203)
                text = hexColor(0xFFC7C7)
                secondaryText = hexColor(0xFFC7C7, 0.5f)
                accent = hexColor(0xFF2E2E)
                emptyBlock = hexColor(0xFF2E2E, 0.1f)
                unloggedBlock = hexColor(0x4A1C1F)
                overtimeBlock = hexColor(0xC8142A)
                windDownEmptyBlock = emptyBlock
                windDownUnloggedBlock = unloggedBlock
            }
            Mood.NIGHTMARE -> {
                backgroundTop = hexColor(0x170000)
                backgroundBottom = Color.Black
                text = hexColor(0xFF3B3B)
                secondaryText = hexColor(0xFF3B3B, 0.5f)
                accent = hexColor(0xFF1A1A)
                emptyBlock = hexColor(0xFF1A1A, 0.08f)
                unloggedBlock = hexColor(0x3A0A0D)
                overtimeBlock = hexColor(0xE0101E)
                windDownEmptyBlock = emptyBlock
                windDownUnloggedBlock = unloggedBlock
            }
        }
    }

    /** Category colors drain toward blood red the later it gets. */
    fun grade(color: RGB): RGB = when (mood) {
        Mood.CALM, Mood.WIND_DOWN -> color
        Mood.UNEASY -> color.desaturated(0.55).mixed(RGB.hex(0x2A1416), 0.25)
        Mood.DREAD -> color.desaturated(0.7).mixed(RGB.hex(0x7A0A10), 0.55)
        Mood.NIGHTMARE -> color.desaturated(0.9).mixed(RGB.hex(0x3A0004), 0.75)
    }

    fun color(of: BlockCategory): Color = grade(of.color).toColor()

    fun paint(cell: BlockCell, categories: Map<String, BlockCategory>): CellPaint {
        if (cell.isOvertime && cell.phase != BlockCell.Phase.FUTURE) return CellPaint.Solid(overtimeBlock)
        val category = cell.categoryID?.let { categories[it] }
        return when (cell.phase) {
            BlockCell.Phase.PAST, BlockCell.Phase.CURRENT -> when {
                category != null -> CellPaint.Solid(color(category))
                cell.phase == BlockCell.Phase.CURRENT -> CellPaint.Solid(accent.copy(alpha = accent.alpha * 0.85f))
                else -> CellPaint.Solid(if (cell.isWindDown) windDownUnloggedBlock else unloggedBlock)
            }
            BlockCell.Phase.FUTURE ->
                if (category != null) {
                    CellPaint.Planned(color(category), dashed = cell.source == BlockLog.Source.CALENDAR)
                } else {
                    CellPaint.Empty(if (cell.isWindDown) windDownEmptyBlock else emptyBlock)
                }
        }
    }

    companion object {
        /** The hue of winding down: the warm light before bed. */
        val windDownHue = hexColor(0xF59E0B)
    }
}

object MoodCopy {
    fun caption(mood: Mood): String = when (mood) {
        Mood.CALM -> "blocks left"
        Mood.WIND_DOWN -> "blocks until bed"
        Mood.UNEASY -> "blocks past bedtime"
        Mood.DREAD -> "borrowed from tomorrow"
        Mood.NIGHTMARE -> "stolen from tomorrow"
    }

    fun line(mood: Mood): String? = when (mood) {
        Mood.CALM -> null
        Mood.WIND_DOWN -> "Start winding down."
        Mood.UNEASY -> "It's past your bedtime."
        Mood.DREAD -> "Every block now comes out of tomorrow."
        Mood.NIGHTMARE -> "You are not getting these back. Go to sleep."
    }
}
