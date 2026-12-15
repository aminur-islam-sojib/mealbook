package app.mealbook.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mealbook.core.Money
import app.mealbook.ui.theme.AppIcons
import app.mealbook.ui.theme.LocalTheme
import app.mealbook.ui.theme.Radius
import app.mealbook.ui.theme.Space
import app.mealbook.ui.theme.TypeVariant

/** All text goes through here so the text-size setting applies everywhere. */
@Composable
fun AppText(
    text: String,
    modifier: Modifier = Modifier,
    variant: TypeVariant = TypeVariant.Body,
    color: Color? = null,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign? = null,
    bold: Boolean = false,
    /** Shrink the text to fit on one line instead of cutting it off (for amounts in tiles). */
    shrinkToFit: Boolean = false,
) {
    val t = LocalTheme.current
    val base = t.type(variant)
    BasicText(
        text = text,
        modifier = modifier,
        style = base.copy(
            color = color ?: base.color,
            textAlign = align ?: TextAlign.Unspecified,
            fontWeight = if (bold) FontWeight.Bold else base.fontWeight,
        ),
        maxLines = if (shrinkToFit) 1 else maxLines,
        overflow = TextOverflow.Ellipsis,
        autoSize = if (shrinkToFit) TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = base.fontSize, stepSize = 0.5.sp) else null,
    )
}

/** A line icon. Size in dp, so it doesn't grow with the text-size setting. Hidden from TalkBack. */
@Composable
fun Icon(icon: ImageVector, size: Dp = 24.dp, color: Color? = null, modifier: Modifier = Modifier) {
    val t = LocalTheme.current
    Image(
        painter = rememberVectorPainter(icon),
        contentDescription = null,
        modifier = modifier.size(size).clearAndSetSemantics {},
        colorFilter = ColorFilter.tint(color ?: t.c.ink),
    )
}

/** The soft green-tinted shadow under cards. */
fun Modifier.softShadow(radius: Dp, color: Color): Modifier =
    shadow(elevation = 6.dp, shape = RoundedCornerShape(radius), ambientColor = color, spotColor = color)

/** A white card, radius 20, with the soft shadow. */
@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val t = LocalTheme.current
    Column(
        modifier
            .fillMaxWidth()
            .softShadow(Radius.card, t.c.primary.copy(alpha = 0.08f))
            .clip(RoundedCornerShape(Radius.card))
            .background(t.c.card)
            .padding(Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
        content = content,
    )
}

/** The mint gradient card at the top of Home: the only gradient in the app. */
@Composable
fun HeroCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val t = LocalTheme.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.hero))
            .background(Brush.linearGradient(listOf(t.c.heroFrom, t.c.heroTo)))
            .padding(Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
        content = content,
    )
}

enum class TileLook { Green, Mint, Gold }

/** A stat tile: label, big number, an optional thin progress bar and a note. */
@Composable
fun StatTile(label: String, value: String, look: TileLook, modifier: Modifier = Modifier, note: String? = null, progress: Float? = null) {
    val t = LocalTheme.current
    val (bg, fg) = when (look) {
        TileLook.Green -> t.c.greenCard to Color.White
        TileLook.Mint -> t.c.mintLight to t.c.primaryDark
        TileLook.Gold -> t.c.gold to t.c.onGold
    }
    Column(
        modifier
            .clip(RoundedCornerShape(Radius.tile))
            .background(bg)
            .padding(Space.md)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        AppText(label, variant = TypeVariant.Label, color = fg, maxLines = 1)
        AppText(value, variant = TypeVariant.Stat, color = fg, shrinkToFit = true)
        if (progress != null) {
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(fg.copy(alpha = 0.25f))) {
                Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(4.dp).clip(CircleShape).background(fg))
            }
        }
        if (note != null) AppText(note, variant = TypeVariant.Tiny, color = fg.copy(alpha = 0.85f), maxLines = 1)
    }
}

enum class PillTone { Filled, Outline }

/** A 46 dp pill button: filled green or green outline. */
@Composable
fun PillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tone: PillTone = PillTone.Filled,
    enabled: Boolean = true,
) {
    val t = LocalTheme.current
    val shape = RoundedCornerShape(Radius.pill)
    val fg = if (tone == PillTone.Filled) t.c.onPrimary else t.c.primary
    Row(
        modifier
            .heightIn(min = 46.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .then(if (tone == PillTone.Filled) Modifier.background(t.c.primary) else Modifier.border(1.5.dp, t.c.primary, shape))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, 18.dp, fg)
        BasicText(label, style = t.type(TypeVariant.Body).copy(color = fg, fontWeight = FontWeight.Bold), maxLines = 1)
    }
}

enum class ChipLook {
    Filled,

    /** On the mint hero card or the page background. */
    Pale,

    /** On a white card. */
    Mint,
    Gold,
}

/** A small 24 dp chip, e.g. "December" or "Waiting approval". */
@Composable
fun Chip(label: String, look: ChipLook = ChipLook.Pale, onClick: (() -> Unit)? = null) {
    val t = LocalTheme.current
    val (bg, fg) = when (look) {
        ChipLook.Filled -> t.c.primary to t.c.onPrimary
        ChipLook.Pale -> t.c.card.copy(alpha = 0.7f) to t.c.primaryDark
        ChipLook.Mint -> t.c.mintPale to t.c.primaryDark
        ChipLook.Gold -> t.c.gold to t.c.onGold
    }
    Box(
        Modifier
            .heightIn(min = 24.dp)
            .clip(RoundedCornerShape(Radius.chip))
            .background(bg)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        AppText(label, variant = TypeVariant.Label, color = fg, maxLines = 1)
    }
}

/** A 34 × 20 switch with a white knob. The whole row should be the touch target, so pass [modifier]. */
@Composable
fun Toggle(on: Boolean) {
    val t = LocalTheme.current
    Box(
        Modifier
            .size(34.dp, 20.dp)
            .clip(CircleShape)
            .background(if (on) t.c.primary else t.c.offTrack)
            .padding(2.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(16.dp).clip(CircleShape).background(Color.White))
    }
}

/** A row with a label and a toggle; the whole row toggles. */
@Composable
fun ToggleRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppText(label, Modifier.weight(1f))
        Toggle(on)
    }
}

/** Round icon button, 48 dp touch target. */
@Composable
fun IconButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val t = LocalTheme.current
    Box(
        modifier
            .size(48.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(t.c.card)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, 22.dp, t.c.ink)
    }
}

/** Label on the left, value on the right. */
@Composable
fun KeyValueRow(label: String, value: String, valueColor: Color? = null, strong: Boolean = false) {
    val t = LocalTheme.current
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        AppText(label, Modifier.weight(1f), TypeVariant.Secondary, t.c.muted)
        AppText(value, variant = if (strong) TypeVariant.CardTitle else TypeVariant.Body, color = valueColor, bold = strong)
    }
}

/**
 * A balance: sign, ৳ amount and a word, never colour alone.
 * Positive = gets back (পাবে), negative = must pay (দিবে).
 */
@Composable
fun BalanceAmount(paisa: Long, getsBack: String, mustPay: String, bangla: Boolean, variant: TypeVariant = TypeVariant.Body) {
    val t = LocalTheme.current
    val color = if (paisa < 0) t.c.negative else t.c.primary
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AppText(Money.formatSigned(paisa, bangla), variant = variant, color = color, bold = true, maxLines = 1)
        AppText(if (paisa < 0) mustPay else getsBack, variant = TypeVariant.Label, color = color, maxLines = 1)
    }
}

/** A screen title row with an optional back button. */
@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)?, backLabel: String, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Space.screen - 6.dp, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(AppIcons.Back, backLabel, onBack)
            Spacer(Modifier.width(Space.sm))
        } else {
            Spacer(Modifier.width(6.dp))
        }
        AppText(title, Modifier.weight(1f).semantics { heading() }, TypeVariant.Title, maxLines = 1)
        trailing()
    }
}

/** A list row: icon tile, title, note, chevron. With [onClick] null it is a plain information row. */
@Composable
fun NavRow(icon: ImageVector, title: String, note: String, onClick: (() -> Unit)?, badge: String? = null) {
    val t = LocalTheme.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(Radius.tile))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier.semantics(mergeDescendants = true) {})
            .padding(vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(Radius.cell)).background(t.c.mintPale), contentAlignment = Alignment.Center) {
            Icon(icon, 20.dp, t.c.primary)
        }
        Column(Modifier.weight(1f)) {
            AppText(title, variant = TypeVariant.CardTitle, maxLines = 1)
            AppText(note, variant = TypeVariant.Secondary, color = t.c.muted, maxLines = 2)
        }
        if (badge != null) Chip(badge, ChipLook.Pale)
        if (onClick != null) Icon(AppIcons.Forward, 18.dp, t.c.muted, Modifier.offset(x = 2.dp))
    }
}
