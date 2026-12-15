package app.mealbook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.mealbook.ui.theme.AppIcons
import app.mealbook.ui.theme.LocalTheme
import app.mealbook.ui.theme.Radius
import app.mealbook.ui.theme.Space
import app.mealbook.ui.theme.TypeVariant

/** A labelled one-line text field (Compose foundation only, no Material). */
@Composable
fun TextInput(
    label: String,
    state: TextFieldState,
    modifier: Modifier = Modifier,
    hint: String? = null,
    keyboard: KeyboardType = KeyboardType.Text,
    capitalize: Boolean = false,
    lines: Int = 1,
) {
    val t = LocalTheme.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AppText(label, variant = TypeVariant.Label, color = t.c.muted)
        BasicTextField(
            state = state,
            lineLimits = if (lines == 1) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(minHeightInLines = lines, maxHeightInLines = lines + 2),
            textStyle = t.type(TypeVariant.Body),
            cursorBrush = SolidColor(t.c.primary),
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboard,
                capitalization = if (capitalize) KeyboardCapitalization.Words else KeyboardCapitalization.None,
                imeAction = if (lines == 1) ImeAction.Done else ImeAction.Default,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(Radius.cell))
                .background(t.c.card)
                .border(1.5.dp, t.c.line, RoundedCornerShape(Radius.cell))
                .padding(horizontal = Space.md, vertical = 14.dp)
                .semantics { contentDescription = label },
            decorator = { inner ->
                Box {
                    if (state.text.isEmpty() && hint != null) AppText(hint, color = t.c.muted, maxLines = lines)
                    inner()
                }
            },
        )
    }
}

/** A row of chips where one is chosen. */
@Composable
fun <T> ChoiceChips(options: List<Pair<T, String>>, chosen: T, onChoose: (T) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        options.forEach { (value, label) ->
            Chip(label, if (value == chosen) ChipLook.Filled else ChipLook.Mint) { onChoose(value) }
        }
    }
}

/** − value + for picking a day; [label] says what the value means. */
@Composable
fun Stepper(label: String, value: String, onMinus: (() -> Unit)?, onPlus: (() -> Unit)?, minusLabel: String, plusLabel: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        Column(Modifier.weight(1f)) {
            AppText(label, variant = TypeVariant.Label, color = LocalTheme.current.c.muted)
            AppText(value, variant = TypeVariant.CardTitle)
        }
        IconButton(AppIcons.Back, minusLabel, { onMinus?.invoke() }, enabled = onMinus != null)
        IconButton(AppIcons.Forward, plusLabel, { onPlus?.invoke() }, enabled = onPlus != null)
    }
}

/** A text-only button for smaller actions ("Change", "Sign out"). */
@Composable
fun TextButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, danger: Boolean = false, enabled: Boolean = true) {
    val t = LocalTheme.current
    Box(
        modifier
            .heightIn(min = 44.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(Radius.pill))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.md),
        contentAlignment = Alignment.Center,
    ) {
        AppText(label, color = if (danger) t.c.negative else t.c.primary, bold = true, maxLines = 1)
    }
}

/** A round letter avatar for a member. */
@Composable
fun Avatar(name: String, modifier: Modifier = Modifier, dim: Boolean = false) {
    val t = LocalTheme.current
    Box(
        modifier.size(40.dp).alpha(if (dim) 0.5f else 1f).clip(CircleShape).background(t.c.mintPale),
        contentAlignment = Alignment.Center,
    ) {
        AppText(name.trim().take(1).uppercase().ifEmpty { "?" }, variant = TypeVariant.CardTitle, color = t.c.primaryDark)
    }
}

/** A small icon + text line, for notes under a card. */
@Composable
fun NoteLine(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    val t = LocalTheme.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        Icon(icon, 16.dp, t.c.muted)
        AppText(text, variant = TypeVariant.Secondary, color = t.c.muted)
    }
}
