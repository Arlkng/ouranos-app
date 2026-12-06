package com.ouranos.app.notes

import android.graphics.Typeface
import android.text.Editable
import android.text.Spannable
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.em

// Styles propres aux notes (sous-classes pour ne pas confondre avec les styles du clavier).
class NBold : StyleSpan(Typeface.BOLD)
class NItalic : StyleSpan(Typeface.ITALIC)
class NUnderline : UnderlineSpan()
class NStrike : StrikethroughSpan()
class NColor(color: Int) : ForegroundColorSpan(color)
class NHighlight(color: Int) : BackgroundColorSpan(color)
class NSize(proportion: Float) : RelativeSizeSpan(proportion)

/** Types d'effets. Les effets "à valeur" (couleur, surlignage, taille) se remplacent entre eux. */
enum class Effect(val code: String) { BOLD("b"), ITALIC("i"), UNDERLINE("u"), STRIKE("s"), COLOR("fg"), HIGHLIGHT("bg"), SIZE("size") }

private fun Effect.spanClass(): Class<*> = when (this) {
    Effect.BOLD -> NBold::class.java
    Effect.ITALIC -> NItalic::class.java
    Effect.UNDERLINE -> NUnderline::class.java
    Effect.STRIKE -> NStrike::class.java
    Effect.COLOR -> NColor::class.java
    Effect.HIGHLIGHT -> NHighlight::class.java
    Effect.SIZE -> NSize::class.java
}

private fun newSpan(effect: Effect, value: Double): Any = when (effect) {
    Effect.BOLD -> NBold()
    Effect.ITALIC -> NItalic()
    Effect.UNDERLINE -> NUnderline()
    Effect.STRIKE -> NStrike()
    Effect.COLOR -> NColor(value.toLong().toInt())
    Effect.HIGHLIGHT -> NHighlight(value.toLong().toInt())
    Effect.SIZE -> NSize(value.toFloat())
}

private fun valueOf(span: Any): Double = when (span) {
    is NColor -> span.foregroundColor.toLong().and(0xFFFFFFFFL).toDouble()
    is NHighlight -> span.backgroundColor.toLong().and(0xFFFFFFFFL).toDouble()
    is NSize -> span.sizeChange.toDouble()
    else -> 0.0
}

private fun effectOf(span: Any): Effect? = when (span) {
    is NBold -> Effect.BOLD
    is NItalic -> Effect.ITALIC
    is NUnderline -> Effect.UNDERLINE
    is NStrike -> Effect.STRIKE
    is NColor -> Effect.COLOR
    is NHighlight -> Effect.HIGHLIGHT
    is NSize -> Effect.SIZE
    else -> null
}

private const val FLAGS = Spanned.SPAN_EXCLUSIVE_INCLUSIVE

/** Retire un effet sur [start, end) en gardant ce qui dépasse de part et d'autre. */
fun Editable.removeEffect(effect: Effect, start: Int, end: Int) {
    getSpans(start, end, effect.spanClass()).forEach { span ->
        val s = getSpanStart(span)
        val e = getSpanEnd(span)
        if (e < start || s > end) return@forEach
        if (e == start && s < start) return@forEach
        if (s == end && e > end) return@forEach
        val v = valueOf(span)
        removeSpan(span)
        if (s < start) setSpan(newSpan(effect, v), s, start, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (e > end) setSpan(newSpan(effect, v), end, e, FLAGS)
    }
}

/** L'effet couvre-t-il entièrement [start, end) ? (au curseur : est-il actif à cet endroit ?) */
fun Spannable.hasEffect(effect: Effect, start: Int, end: Int): Boolean {
    if (start == end) {
        return getSpans(start, end, effect.spanClass()).any {
            val s = getSpanStart(it); val e = getSpanEnd(it)
            (s < start && e >= start) || (s == start && e == start)
        }
    }
    var pos = start
    while (pos < end) {
        val covering = getSpans(pos, pos + 1, effect.spanClass()).filter { getSpanStart(it) <= pos && getSpanEnd(it) > pos }
        if (covering.isEmpty()) return false
        pos = covering.maxOf { getSpanEnd(it) }
    }
    return true
}

/** Active / désactive un effet simple (gras, italique, souligné, barré). */
fun Editable.toggleEffect(effect: Effect, start: Int, end: Int) {
    if (hasEffect(effect, start, end)) {
        if (start == end) {
            // Au curseur : on coupe l'effet pour que la suite ne soit plus stylée.
            getSpans(start, end, effect.spanClass()).forEach { span ->
                val s = getSpanStart(span); val e = getSpanEnd(span)
                removeSpan(span)
                if (s < start) setSpan(newSpan(effect, 0.0), s, start, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                if (e > start) setSpan(newSpan(effect, 0.0), start, e, FLAGS)
            }
        } else removeEffect(effect, start, end)
    } else {
        applyEffect(effect, start, end, 0.0)
    }
}

/** Applique un effet (avec valeur pour couleur, surlignage, taille). */
fun Editable.applyEffect(effect: Effect, start: Int, end: Int, value: Double) {
    removeEffect(effect, start, end)
    if (start == end) {
        // Au curseur : le texte tapé ensuite prendra l'effet.
        setSpan(newSpan(effect, value), start, end, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
    } else {
        setSpan(newSpan(effect, value), start, end, FLAGS)
    }
}

/** Retire tous les effets de la sélection. */
fun Editable.clearEffects(start: Int, end: Int) = Effect.entries.forEach { removeEffect(it, start, end) }

/** Convertit les styles du texte en liste enregistrable. */
fun Spanned.toStyleRanges(): List<StyleRange> = getSpans(0, length, Any::class.java).mapNotNull { span ->
    val effect = effectOf(span) ?: return@mapNotNull null
    val s = getSpanStart(span); val e = getSpanEnd(span)
    if (e <= s) null else StyleRange(effect.code, s, e, valueOf(span))
}.sortedWith(compareBy({ it.start }, { it.type }))

/** Remet les styles enregistrés sur un texte. */
fun Editable.applyStyleRanges(ranges: List<StyleRange>) {
    ranges.forEach { r ->
        val effect = Effect.entries.find { it.code == r.type } ?: return@forEach
        val s = r.start.coerceIn(0, length); val e = r.end.coerceIn(0, length)
        if (e > s) setSpan(newSpan(effect, r.value), s, e, FLAGS)
    }
}

/** Aperçu stylé du début d'une note, pour la liste. */
fun previewOf(text: String, styles: List<StyleRange>, maxChars: Int = 280): AnnotatedString {
    val cut = text.take(maxChars)
    return buildAnnotatedString {
        append(cut)
        styles.forEach { r ->
            val s = r.start.coerceIn(0, cut.length); val e = r.end.coerceIn(0, cut.length)
            if (e <= s) return@forEach
            val style = when (r.type) {
                "b" -> SpanStyle(fontWeight = FontWeight.Bold)
                "i" -> SpanStyle(fontStyle = FontStyle.Italic)
                "u" -> SpanStyle(textDecoration = TextDecoration.Underline)
                "s" -> SpanStyle(textDecoration = TextDecoration.LineThrough)
                "fg" -> SpanStyle(color = Color(r.value.toLong().toInt()))
                "bg" -> SpanStyle(background = Color(r.value.toLong().toInt()))
                "size" -> SpanStyle(fontSize = r.value.toFloat().em)
                else -> null
            } ?: return@forEach
            addStyle(style, s, e)
        }
    }
}
