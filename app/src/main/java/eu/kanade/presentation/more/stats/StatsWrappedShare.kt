package eu.kanade.presentation.more.stats

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import eu.kanade.tachiyomi.util.lang.toCountString
import eu.kanade.tachiyomi.util.system.toShareIntent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.core.common.i18n.stringResource as contextStringResource
import tachiyomi.i18n.kmk.KMR
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

private const val WRAPPED_WIDTH = 1080
private const val WRAPPED_HEIGHT = 1920

private val wrappedAccent = Color.rgb(125, 211, 252)
private val wrappedAccentAlt = Color.rgb(251, 191, 36)
private val wrappedAccentThird = Color.rgb(192, 132, 252)
private val wrappedMuted = Color.rgb(148, 163, 184)
private val wrappedCard = Color.argb(210, 30, 41, 59)

private data class WrappedShareTile(
    val label: String,
    val value: String,
)

fun renderWrappedBitmap(context: Context, summary: WrappedSummary): Bitmap {
    val bitmap = Bitmap.createBitmap(WRAPPED_WIDTH, WRAPPED_HEIGHT, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val width = WRAPPED_WIDTH.toFloat()
    val height = WRAPPED_HEIGHT.toFloat()
    val margin = 56f

    val background = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f,
            0f,
            width,
            height,
            Color.rgb(18, 24, 38),
            Color.rgb(38, 48, 72),
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, 0f, width, height, background)

    val brandPaint = textPaint(wrappedAccent, 32f, bold = true)
    val titlePaint = textPaint(Color.WHITE, 72f, bold = true)
    val subtitlePaint = textPaint(wrappedMuted, 30f)
    val sectionPaint = textPaint(Color.WHITE, 36f, bold = true)
    val labelPaint = textPaint(wrappedMuted, 26f)
    val valuePaint = textPaint(Color.WHITE, 40f, bold = true)
    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = wrappedCard }

    val marginX = margin
    val right = width - margin
    val contentWidth = right - marginX

    canvas.drawText("Chimahon", marginX, 116f, brandPaint)
    drawEllipsized(
        canvas = canvas,
        text = context.contextStringResource(KMR.strings.stats_wrapped_report_title),
        x = marginX,
        y = 214f,
        paint = titlePaint,
        maxWidth = contentWidth,
    )
    val periodLabel = when (summary.range) {
        WrappedRange.Month -> summary.startDate.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))
        WrappedRange.Year -> summary.startDate.year.toString()
        WrappedRange.AllTime -> context.contextStringResource(KMR.strings.stats_wrapped_range_all_time)
    }
    drawEllipsized(
        canvas = canvas,
        text = context.contextStringResource(KMR.strings.stats_wrapped_report_subtitle, periodLabel),
        x = marginX,
        y = 272f,
        paint = subtitlePaint,
        maxWidth = contentWidth,
    )

    // Hero card
    canvas.drawRoundRect(RectF(marginX, 330f, right, 670f), 44f, 44f, cardPaint)
    canvas.drawText(
        context.contextStringResource(KMR.strings.stats_wrapped_total_time),
        marginX + 44f,
        392f,
        labelPaint,
    )
    drawEllipsized(
        canvas = canvas,
        text = formatStatsDurationText(context, summary.totalDurationMs),
        x = marginX + 44f,
        y = 484f,
        paint = titlePaint,
        maxWidth = contentWidth - 88f,
    )
    val half = contentWidth / 2f
    canvas.drawText(
        context.contextStringResource(KMR.strings.stats_wrapped_total_characters),
        marginX + 44f,
        562f,
        labelPaint,
    )
    canvas.drawText(
        context.contextStringResource(KMR.strings.stats_wrapped_active_days),
        marginX + half + 20f,
        562f,
        labelPaint,
    )
    canvas.drawText(
        summary.totalCharacters.toCountString(),
        marginX + 44f,
        622f,
        valuePaint,
    )
    canvas.drawText(
        summary.activeDays.toString(),
        marginX + half + 20f,
        622f,
        valuePaint,
    )

    // Small stat tiles
    val tileGap = 24f
    val tileWidth = (contentWidth - tileGap * 2f) / 3f
    val tileTop = 700f
    val tileBottom = 852f

    val bestStreakValue = if (summary.bestStreak > 0) {
        if (summary.bestStreak == 1) {
            context.contextStringResource(KMR.strings.stats_streak_day, summary.bestStreak)
        } else {
            context.contextStringResource(KMR.strings.stats_streak_days, summary.bestStreak)
        }
    } else {
        "-"
    }
    val tiles = listOf(
        WrappedShareTile(context.contextStringResource(KMR.strings.stats_wrapped_best_streak), bestStreakValue),
        WrappedShareTile(
            context.contextStringResource(KMR.strings.stats_wrapped_avg_speed),
            summary.averageReadingSpeed?.let { formatSpeedText(context, it) } ?: "-",
        ),
        WrappedShareTile(
            context.contextStringResource(KMR.strings.stats_wrapped_anki_cards),
            summary.ankiCardsAdded?.toCountString() ?: "-",
        ),
    )
    tiles.forEachIndexed { index, tile ->
        val left = marginX + index * (tileWidth + tileGap)
        canvas.drawRoundRect(RectF(left, tileTop, left + tileWidth, tileBottom), 28f, 28f, cardPaint)
        drawEllipsized(
            canvas = canvas,
            text = tile.label,
            x = left + 24f,
            y = tileTop + 50f,
            paint = textPaint(wrappedMuted, 22f),
            maxWidth = tileWidth - 48f,
        )
        drawEllipsized(
            canvas = canvas,
            text = tile.value,
            x = left + 24f,
            y = tileTop + 112f,
            paint = textPaint(Color.WHITE, 30f, bold = true),
            maxWidth = tileWidth - 48f,
        )
    }

    // Activity mix
    canvas.drawText(
        context.contextStringResource(KMR.strings.stats_activity_mix_title),
        marginX,
        926f,
        sectionPaint,
    )
    val barRect = RectF(marginX, 954f, right, 1000f)
    canvas.drawRoundRect(barRect, 23f, 23f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(120, 148, 163, 184)
    })
    val totalMix = summary.activityMix.sumOf { it.value }
    if (totalMix > 0L) {
        val clip = Path().apply {
            addRoundRect(barRect, 23f, 23f, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clip)
        var cursor = marginX
        summary.activityMix.forEach { slice ->
            if (slice.value <= 0L) return@forEach
            val segmentWidth = contentWidth * slice.value.toFloat() / totalMix.toFloat()
            val sliceColor = when (slice.mediaType) {
                StatsMediaType.Manga -> wrappedAccent
                StatsMediaType.Novels -> wrappedAccentAlt
                StatsMediaType.Anime -> wrappedAccentThird
            }
            canvas.drawRect(cursor, barRect.top, cursor + segmentWidth, barRect.bottom, Paint().apply { color = sliceColor })
            cursor += segmentWidth
        }
        canvas.restore()
    }
    var legendX = marginX
    val legendWidth = contentWidth / 3f
    summary.activityMix.forEach { slice ->
        val sliceColor = when (slice.mediaType) {
            StatsMediaType.Manga -> wrappedAccent
            StatsMediaType.Novels -> wrappedAccentAlt
            StatsMediaType.Anime -> wrappedAccentThird
        }
        canvas.drawCircle(legendX + 12f, 1040f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = sliceColor })
        val label = when (slice.mediaType) {
            StatsMediaType.Manga -> context.contextStringResource(KMR.strings.stats_media_manga)
            StatsMediaType.Novels -> context.contextStringResource(KMR.strings.stats_media_novels)
            StatsMediaType.Anime -> context.contextStringResource(KMR.strings.stats_media_anime)
        }
        val percent = String.format(Locale.getDefault(), "%.0f%%", slice.percent)
        drawEllipsized(
            canvas = canvas,
            text = "$label $percent",
            x = legendX + 34f,
            y = 1050f,
            paint = textPaint(Color.WHITE, 25f),
            maxWidth = legendWidth - 44f,
        )
        legendX += legendWidth
    }

    // Top titles
    canvas.drawText(
        context.contextStringResource(KMR.strings.stats_wrapped_page_top_titles),
        marginX,
        1122f,
        sectionPaint,
    )
    if (summary.topTitles.isEmpty()) {
        canvas.drawText(
            context.contextStringResource(KMR.strings.stats_wrapped_no_data),
            marginX,
            1190f,
            labelPaint,
        )
    } else {
        val rankPaint = textPaint(wrappedAccent, 30f, bold = true)
        val namePaint = textPaint(Color.WHITE, 29f, bold = true)
        val itemValuePaint = textPaint(wrappedMuted, 23f)
        val rightAlignValue = textPaint(wrappedMuted, 23f).apply { textAlign = Paint.Align.RIGHT }
        summary.topTitles.take(5).forEachIndexed { index, title ->
            val top = 1164f + index * 84f
            canvas.drawText("${index + 1}", marginX, top + 32f, rankPaint)
            drawEllipsized(
                canvas = canvas,
                text = title.titleName,
                x = marginX + 44f,
                y = top + 30f,
                paint = namePaint,
                maxWidth = contentWidth - 280f,
            )
            canvas.drawText(
                formatStatsDurationText(context, title.durationMs),
                right,
                top + 30f,
                rightAlignValue,
            )
            canvas.drawText(
                title.characters.toCountString() + " " + context.contextStringResource(KMR.strings.stats_goal_characters_unit),
                right,
                top + 60f,
                rightAlignValue,
            )
        }
    }

    // Footer highlights
    var footerY = 1620f
    summary.favoriteWeekday?.let { weekday ->
        val weekdayLabel = when (weekday) {
            java.time.DayOfWeek.MONDAY -> context.contextStringResource(KMR.strings.stats_weekday_monday)
            java.time.DayOfWeek.TUESDAY -> context.contextStringResource(KMR.strings.stats_weekday_tuesday)
            java.time.DayOfWeek.WEDNESDAY -> context.contextStringResource(KMR.strings.stats_weekday_wednesday)
            java.time.DayOfWeek.THURSDAY -> context.contextStringResource(KMR.strings.stats_weekday_thursday)
            java.time.DayOfWeek.FRIDAY -> context.contextStringResource(KMR.strings.stats_weekday_friday)
            java.time.DayOfWeek.SATURDAY -> context.contextStringResource(KMR.strings.stats_weekday_saturday)
            java.time.DayOfWeek.SUNDAY -> context.contextStringResource(KMR.strings.stats_weekday_sunday)
        }
        drawEllipsized(
            canvas = canvas,
            text = "${context.contextStringResource(KMR.strings.stats_wrapped_favorite_weekday)}: $weekdayLabel",
            x = marginX,
            y = footerY,
            paint = textPaint(wrappedMuted, 28f),
            maxWidth = contentWidth,
        )
        footerY += 48f
    }
    summary.busiestDay?.let { busiest ->
        val date = busiest.date.format(java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()))
        drawEllipsized(
            canvas = canvas,
            text = "${context.contextStringResource(KMR.strings.stats_wrapped_busiest_day)}: $date",
            x = marginX,
            y = footerY,
            paint = textPaint(wrappedMuted, 28f),
            maxWidth = contentWidth,
        )
    }

    canvas.drawText(
        "Chimahon",
        marginX,
        1850f,
        textPaint(wrappedAccent, 26f, bold = true),
    )

    return bitmap
}

fun createWrappedShareFile(context: Context, summary: WrappedSummary): File {
    val bitmap = renderWrappedBitmap(context, summary)
    val file = File(context.cacheDir, "chimahon_wrapped_share.png")
    try {
        FileOutputStream(file).use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        }
    } finally {
        bitmap.recycle()
    }
    return file
}

suspend fun shareWrappedSummary(context: Context, summary: WrappedSummary) {
    val file = withContext(Dispatchers.Default) { createWrappedShareFile(context, summary) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
    val subject = context.contextStringResource(KMR.strings.stats_wrapped_share_subject)
    val intent = uri.toShareIntent(context, "image/png", subject)
    withContext(Dispatchers.Main) {
        context.startActivity(intent)
    }
}

private fun textPaint(
    color: Int,
    size: Float,
    bold: Boolean = false,
): Paint {
    return Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = size
        typeface = Typeface.create(
            Typeface.DEFAULT,
            if (bold) Typeface.BOLD else Typeface.NORMAL,
        )
    }
}

private fun drawEllipsized(
    canvas: Canvas,
    text: String,
    x: Float,
    y: Float,
    paint: Paint,
    maxWidth: Float,
) {
    val ellipsized = TextUtils.ellipsize(
        text,
        TextPaint(paint),
        maxWidth.coerceAtLeast(0f),
        TextUtils.TruncateAt.END,
    ).toString()
    canvas.drawText(ellipsized, x, y, paint)
}
