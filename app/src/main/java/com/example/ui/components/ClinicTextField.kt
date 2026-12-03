package com.example.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private class TextFieldSyncTracker(
  var lastSeenPropValue: String,
  var lastEmittedText: String
) {
  val pendingEchoes = ArrayDeque<String>()
}

/**
 * Maintains a synchronous Jetpack Compose [TextFieldValue] state that preserves cursor selection
 * and Android IME composing spans on every keystroke (including single-tap Spacebar and Myanmar
 * Unicode syllable reordering), while absorbing stale parent echoes.
 */
@Composable
private fun rememberSyncedTextFieldValue(
  value: String,
  onValueChange: (String) -> Unit
): Pair<TextFieldValue, (TextFieldValue) -> Unit> {
  var tfv by remember {
    mutableStateOf(TextFieldValue(text = value, selection = TextRange(value.length)))
  }
  val latestOnValueChange by rememberUpdatedState(onValueChange)
  val tracker = remember {
    TextFieldSyncTracker(lastSeenPropValue = value, lastEmittedText = value)
  }

  if (value != tracker.lastSeenPropValue) {
    tracker.lastSeenPropValue = value
    val ackIdx = tracker.pendingEchoes.indexOf(value)
    if (ackIdx >= 0) {
      repeat(ackIdx + 1) { tracker.pendingEchoes.removeFirst() }
    } else {
      tracker.pendingEchoes.clear()
      if (tfv.text != value) {
        tracker.lastEmittedText = value
        val wasAtEndOrEmpty = tfv.selection.start >= tfv.text.length
        val nextCursor = if (wasAtEndOrEmpty) value.length else tfv.selection.start.coerceIn(0, value.length)
        tfv = TextFieldValue(
          text = value,
          selection = TextRange(nextCursor),
          composition = null
        )
      }
    }
  }

  val handleValueChange: (TextFieldValue) -> Unit = { newTfv ->
    tfv = newTfv
    val newText = newTfv.text
    if (newText != tracker.lastEmittedText) {
      tracker.lastEmittedText = newText
      tracker.pendingEchoes.addLast(newText)
      while (tracker.pendingEchoes.size > 64) {
        tracker.pendingEchoes.removeFirst()
      }
      latestOnValueChange(newText)
    }
  }

  return Pair(tfv, handleValueChange)
}

/**
 * Pure Jetpack Compose OutlinedTextField backed by synchronous [TextFieldValue] tracking.
 * Keeps cursor position, selection, Spacebar commits, and Myanmar/English IME composing spans
 * completely intact without AndroidView overhead or async StateFlow echo conflicts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClinicOutlinedTextField(
  value: String,
  onValueChange: (String) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  readOnly: Boolean = false,
  textStyle: TextStyle = LocalTextStyle.current,
  label: @Composable (() -> Unit)? = null,
  placeholder: @Composable (() -> Unit)? = null,
  leadingIcon: @Composable (() -> Unit)? = null,
  trailingIcon: @Composable (() -> Unit)? = null,
  prefix: @Composable (() -> Unit)? = null,
  suffix: @Composable (() -> Unit)? = null,
  supportingText: @Composable (() -> Unit)? = null,
  isError: Boolean = false,
  visualTransformation: VisualTransformation = VisualTransformation.None,
  keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
  keyboardActions: KeyboardActions = KeyboardActions.Default,
  singleLine: Boolean = false,
  maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
  minLines: Int = 1,
  interactionSource: MutableInteractionSource? = null,
  shape: Shape = OutlinedTextFieldDefaults.shape,
  colors: TextFieldColors = OutlinedTextFieldDefaults.colors()
) {
  val actualInteractionSource = interactionSource ?: remember { MutableInteractionSource() }
  val isFocused by actualInteractionSource.collectIsFocusedAsState()
  val isPassword = visualTransformation is PasswordVisualTransformation

  val resolvedTextColor = textStyle.color.takeOrElse {
    when {
      !enabled -> colors.disabledTextColor
      isError -> colors.errorTextColor
      isFocused -> colors.focusedTextColor
      else -> colors.unfocusedTextColor
    }
  }
  val mergedTextStyle = textStyle.merge(TextStyle(color = resolvedTextColor))
  val cursorColor = if (isError) colors.errorCursorColor else colors.cursorColor

  val safeMin = minLines.coerceAtLeast(1)
  val safeMax = if (singleLine) 1 else maxLines.coerceAtLeast(safeMin)

  val fieldModifier = modifier
    .let { if (label != null) it.padding(top = 8.dp) else it }
    .defaultMinSize(
      minWidth = OutlinedTextFieldDefaults.MinWidth,
      minHeight = OutlinedTextFieldDefaults.MinHeight
    )

  if (readOnly || !enabled) {
    val displayStr = if (isPassword && value.isNotEmpty()) "\u2022".repeat(value.length) else value
    Box(modifier = fieldModifier) {
      OutlinedTextFieldDefaults.DecorationBox(
        value = value,
        innerTextField = {
          Text(
            text = displayStr.ifEmpty { " " },
            style = mergedTextStyle,
            maxLines = safeMax,
            minLines = if (singleLine) 1 else safeMin,
            overflow = if (singleLine) TextOverflow.Ellipsis else TextOverflow.Clip,
            modifier = Modifier.fillMaxWidth()
          )
        },
        enabled = enabled,
        singleLine = singleLine,
        visualTransformation = VisualTransformation.None,
        interactionSource = actualInteractionSource,
        isError = isError,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        prefix = prefix,
        suffix = suffix,
        supportingText = supportingText,
        colors = colors,
        container = {
          OutlinedTextFieldDefaults.Container(
            enabled = enabled,
            isError = isError,
            interactionSource = actualInteractionSource,
            colors = colors,
            shape = shape
          )
        }
      )
    }
    return
  }

  val (tfv, handleValueChange) = rememberSyncedTextFieldValue(value = value, onValueChange = onValueChange)

  BasicTextField(
    value = tfv,
    onValueChange = handleValueChange,
    modifier = fieldModifier,
    enabled = enabled,
    readOnly = false,
    textStyle = mergedTextStyle,
    keyboardOptions = keyboardOptions,
    keyboardActions = keyboardActions,
    singleLine = singleLine,
    minLines = if (singleLine) 1 else safeMin,
    maxLines = safeMax,
    visualTransformation = visualTransformation,
    interactionSource = actualInteractionSource,
    cursorBrush = SolidColor(cursorColor),
    decorationBox = @Composable { innerTextField ->
      OutlinedTextFieldDefaults.DecorationBox(
        value = tfv.text,
        innerTextField = innerTextField,
        enabled = enabled,
        singleLine = singleLine,
        visualTransformation = visualTransformation,
        interactionSource = actualInteractionSource,
        isError = isError,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        prefix = prefix,
        suffix = suffix,
        supportingText = supportingText,
        colors = colors,
        container = {
          OutlinedTextFieldDefaults.Container(
            enabled = enabled,
            isError = isError,
            interactionSource = actualInteractionSource,
            colors = colors,
            shape = shape
          )
        }
      )
    }
  )
}

/**
 * Compact borderless pure-Compose text field for inline input boxes.
 */
@Composable
fun ClinicInlineTextField(
  value: String,
  onValueChange: (String) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  textStyle: TextStyle = LocalTextStyle.current,
  keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
  placeholder: @Composable (() -> Unit)? = null
) {
  val (tfv, handleValueChange) = rememberSyncedTextFieldValue(value = value, onValueChange = onValueChange)
  val textColor = textStyle.color.takeOrElse { Color(0xFF0F172A) }
  val mergedStyle = textStyle.merge(TextStyle(color = textColor))

  Box(modifier = modifier, contentAlignment = Alignment.CenterEnd) {
    if (tfv.text.isEmpty() && placeholder != null) {
      placeholder()
    }
    BasicTextField(
      value = tfv,
      onValueChange = handleValueChange,
      modifier = Modifier.fillMaxWidth(),
      enabled = enabled,
      textStyle = mergedStyle,
      keyboardOptions = keyboardOptions,
      singleLine = true,
      cursorBrush = SolidColor(Color(0xFF0F766E))
    )
  }
}
