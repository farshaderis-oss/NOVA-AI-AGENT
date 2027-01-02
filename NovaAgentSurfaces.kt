package com.example.novaaiagent.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.novaaiagent.domain.model.NovaAppearanceStyle
import com.example.novaaiagent.ui.theme.LocalNovaAppearanceStyle

/** The agent pages share geometry, but never override the selected appearance. */
internal data class NovaAgentPalette(
    val base: Color, val field: Color, val ink: Color, val muted: Color,
    val accent: Color, val outline: Color, val success: Color
)

internal fun novaAgentPalette(style: NovaAppearanceStyle, dark: Boolean): NovaAgentPalette =
    when (style) {
        NovaAppearanceStyle.CLASSIC_GLASS -> if (dark) {
            NovaAgentPalette(Color(0xFF22262F), Color(0xFF303640), Color(0xFFF0F2F9),
                Color(0xFFC1C8D7), Color(0xFFC2C8FF), Color(0xFF8C96AA), Color(0xFFA1E7C1))
        } else {
            NovaAgentPalette(Color(0xFFF1F2F7), Color(0xFFF8F9FC), Color(0xFF202633),
                Color(0xFF49566B), Color(0xFF5146AD), Color(0xFF728097), Color(0xFF135B3C))
        }
        NovaAppearanceStyle.LIVING_WATER -> if (dark) {
            NovaAgentPalette(Color(0xFF25364C), Color(0xFF314760), Color(0xFFEAF1FC),
                Color(0xFFC1D1E4), Color(0xFFC2C8FF), Color(0xFF869EBB), Color(0xFFA1E7C1))
        } else {
            NovaAgentPalette(Color(0xFFD6E5F7), Color(0xFFE4EEF9), Color(0xFF20334D),
                Color(0xFF43556D), Color(0xFF5147A0), Color(0xFF607999), Color(0xFF135B3C))
        }
    }

@Composable
private fun agentPalette(): NovaAgentPalette = novaAgentPalette(
    LocalNovaAppearanceStyle.current, MaterialTheme.colorScheme.background.luminance() < 0.35f
)

/** Optical paint is a measured sibling behind the content, never a modifier on a modal host. */
@Composable
fun NovaAgentCard(
    modifier: Modifier = Modifier,
    modal: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = agentPalette()
    val style = LocalNovaAppearanceStyle.current
    val shape = RoundedCornerShape(if (modal) 28.dp else 24.dp)
    Box(modifier.clip(shape)) {
        Box(
            Modifier.matchParentSize()
                .background(palette.base.copy(alpha = if (modal) 1f else 0.12f), shape)
                .then(
                    if (style == NovaAppearanceStyle.CLASSIC_GLASS)
                        Modifier.novaLiquidGlass(if (modal) 28.dp else 24.dp, panel = modal)
                    else Modifier.novaWaterPanel(seed = if (modal) 32 else 23)
                )
        )
        CompositionLocalProvider(LocalContentColor provides
            if (modal) palette.ink else MaterialTheme.colorScheme.onSurface) {
            content()
        }
    }
}

/** Bound footer height even with a large font or a small keyboard-reduced viewport.
 * A footer taller than this cap scrolls independently; it never consumes the form.
 */
internal fun novaAgentFooterMaxHeight(viewport: Dp): Dp =
    minOf(180.dp, viewport.coerceAtLeast(0.dp) * 0.45f)

/** Native modal with fixed header and optional action footer.
 * Only the form body normally scrolls. System and IME insets are consumed once.
 */
@Composable
fun NovaAgentWindow(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    closeLabel: String,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = agentPalette()
    val parent = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    MaterialTheme(
        colorScheme = parent.copy(surface = palette.base, surfaceVariant = palette.field,
            onSurface = palette.ink, onSurfaceVariant = palette.muted, primary = palette.accent,
            tertiary = palette.success, outline = palette.outline,
            outlineVariant = palette.outline.copy(alpha = 0.55f)),
        typography = type.copy(
            headlineSmall = type.headlineSmall.copy(fontSize = 22.sp, lineHeight = 28.sp),
            bodySmall = type.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
            labelLarge = type.labelLarge.copy(fontSize = 13.sp, lineHeight = 19.sp)
        )
    ) {
        Dialog(onDismissRequest = onDismissRequest,
            properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false,
                decorFitsSystemWindows = false)) {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(12.dp),
                contentAlignment = Alignment.Center) {
                val viewportHeight = maxHeight
                val footerLimit = novaAgentFooterMaxHeight(viewportHeight)
                NovaAgentCard(Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(max = viewportHeight), modal = true) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                ProvideTextStyle(MaterialTheme.typography.headlineSmall) { title() }
                            }
                            IconButton(onClick = onDismissRequest) {
                                Icon(Icons.Rounded.Close, contentDescription = closeLabel)
                            }
                        }
                        Column(
                            Modifier.fillMaxWidth().weight(1f, fill = false)
                                .verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            content = content
                        )
                        if (footer != null) {
                            // Non-weighted: Compose reserves this area before measuring the weighted body.
                            Column(Modifier.fillMaxWidth().heightIn(max = footerLimit)
                                .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                footer()
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NovaAgentAlertDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit
) {
    // Native dialog semantics, scoped to agent pages; chat dialogs are untouched.
    NovaAgentWindow(onDismissRequest, title, closeLabel =
        if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) "بستن" else "Close",
        footer = {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                dismissButton()
                confirmButton()
            }
        }) {
        text()
    }
}

@Composable
fun NovaAgentDropdown(
    expanded: Boolean, onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = agentPalette()
    CompositionLocalProvider(LocalContentColor provides palette.ink) {
        DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest,
            shape = RoundedCornerShape(20.dp), containerColor = palette.base,
            tonalElevation = 0.dp, border = BorderStroke(1.dp, palette.outline), content = content)
    }
}

/** Technical strings remain LTR in both languages; wrapped identifiers stay editable. */
@Composable
fun NovaAgentField(
    value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier,
    label: (@Composable () -> Unit)? = null, placeholder: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null, singleLine: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    technical: Boolean = false
) {
    val palette = agentPalette()
    val type = MaterialTheme.typography.bodyLarge
    val textStyle = if (technical) type.copy(textDirection = TextDirection.Ltr, textAlign = TextAlign.Left) else type
    OutlinedTextField(value = value, onValueChange = { next ->
        onValueChange(if (technical) next.replace("\n", "").replace("\r", "") else next)
    }, modifier = modifier, label = label, placeholder = placeholder, leadingIcon = leadingIcon,
        singleLine = singleLine, maxLines = if (singleLine) 1 else 3,
        textStyle = textStyle, visualTransformation = visualTransformation,
        shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = palette.ink, unfocusedTextColor = palette.ink,
            focusedContainerColor = palette.field, unfocusedContainerColor = palette.field,
            focusedBorderColor = palette.accent, unfocusedBorderColor = palette.outline,
            focusedLabelColor = palette.accent, unfocusedLabelColor = palette.muted,
            focusedPlaceholderColor = palette.muted, unfocusedPlaceholderColor = palette.muted
        ))
}
