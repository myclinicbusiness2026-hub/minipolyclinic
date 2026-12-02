package com.example.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActionScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private class TextFieldSyncTracker(
  var lastSeenPropValue: String,
  var lastEmittedText: String
) {
  val pendingEchoes = ArrayDeque<String>()
}

/**
 * Maintains a stable Compose [TextFieldState] buffer that owns cursor position and IME composing
 * spans locally while syncing bidirectionally with an external String state.
 */
@Composable
private fun rememberSyncedTextFieldState(
  value: String,
  onValueChange: (String) -> Unit
): TextFieldState {
  val textFieldState = rememberTextFieldState(initialText = value)
  val latestValue by rememberUpdatedState(value)
  val latestOnValueChange by rememberUpdatedState(onValueChange)
  val tracker = remember {
    TextFieldSyncTracker(lastSeenPropValue = value, lastEmittedText = value)
  }

  // Forward user edits to parent callback without disturbing cursor or IME composition.
  LaunchedEffect(textFieldState) {
    snapshotFlow { textFieldState.text.toString() }
      .collect { currentText ->
        if (currentText != tracker.lastEmittedText) {
          tracker.lastEmittedText = currentText
          tracker.pendingEchoes.addLast(currentText)
          while (tracker.pendingEchoes.size > 64) {
            tracker.pendingEchoes.removeFirst()
          }
          latestOnValueChange(currentText)
        }
      }
  }

  // Apply genuine external updates (Clear button, Recall load, Preset fill) while ignoring
  // stale parent echoes of the user's own ongoing typing.
  SideEffect {
    if (value != tracker.lastSeenPropValue) {
      tracker.lastSeenPropValue = value
      val ackIdx = tracker.pendingEchoes.indexOf(value)
      if (ackIdx >= 0) {
        repeat(ackIdx + 1) { tracker.pendingEchoes.removeFirst() }
      } else {
        tracker.pendingEchoes.clear()
        if (textFieldState.text.toString() != value) {
          tracker.lastEmittedText = value
          textFieldState.edit {
            val wasAtEndOrEmpty = selection.start >= length
            val prevSel = selection.start
            replace(0, length, value)
            selection = TextRange(if (wasAtEndOrEmpty) length else prevSel.coerceIn(0, length))
          }
        }
      }
    }
  }

  // Reconcile if a parent callback rejected/filtered characters without updating `value`
  // (e.g., digits-only fields). Delayed so active Myanmar/English IME composition is untouched.
  val currentBufferText = textFieldState.text.toString()
  if (currentBufferText != value) {
    LaunchedEffect(value, currentBufferText) {
      delay(150)
      if (textFieldState.text.toString() != latestValue && tracker.lastSeenPropValue == latestValue) {
        tracker.pendingEchoes.clear()
        tracker.lastEmittedText = latestValue
        textFieldState.edit {
          val prevSel = selection.start
          replace(0, length, latestValue)
          selection = TextRange(prevSel.coerceIn(0, length))
        }
      }
    }
  }

  return textFieldState
}

@Composable
private fun rememberKeyboardActionHandler(
  keyboardActions: KeyboardActions,
  imeAction: ImeAction
): KeyboardActionHandler {
  val latestActions by rememberUpdatedState(keyboardActions)
  val latestImeAction by rememberUpdatedState(imeAction)
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val actionScope = remember(focusManager, keyboardController) {
    object : KeyboardActionScope {
      override fun defaultKeyboardAction(imeAction: ImeAction) {
        when (imeAction) {
          ImeAction.Next -> focusManager.moveFocus(FocusDirection.Down)
          ImeAction.Previous -> focusManager.moveFocus(FocusDirection.Up)
          ImeAction.Done -> {
            keyboardController?.hide()
            focusManager.clearFocus()
          }
          else -> {}
        }
      }
    }
  }
  return remember(actionScope) {
    KeyboardActionHandler { performDefaultAction ->
      val actions = latestActions
      val handler: (KeyboardActionScope.() -> Unit)? = when (latestImeAction) {
        ImeAction.Done -> actions.onDone
        ImeAction.Go -> actions.onGo
        ImeAction.Next -> actions.onNext
        ImeAction.Previous -> actions.onPrevious
        ImeAction.Search -> actions.onSearch
        ImeAction.Send -> actions.onSend
        else -> actions.onDone ?: actions.onSearch ?: actions.onSend ?: actions.onGo
      }
      if (handler != null) {
        actionScope.handler()
      } else {
        performDefaultAction()
      }
    }
  }
}

private val PasswordMaskOutputTransformation = OutputTransformation {
  for (i in 0 until length) {
    replace(i, i + 1, "\u2022")
  }
}

/**
 * Pure Jetpack Compose OutlinedTextField backed by Foundation [TextFieldState].
 * Keeps cursor position, selection, and Myanmar/English IME composing spans completely stable
 * without AndroidView focus/relayout overhead.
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
  val textFieldState = rememberSyncedTextFieldState(value = value, onValueChange = onValueChange)
  val keyboardActionHandler = rememberKeyboardActionHandler(
    keyboardActions = keyboardActions,
    imeAction = keyboardOptions.imeAction
  )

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
  val safeMax = maxLines.coerceAtLeast(safeMin)
  val lineLimits = if (singleLine) {
    TextFieldLineLimits.SingleLine
  } else {
    TextFieldLineLimits.MultiLine(minHeightInLines = safeMin, maxHeightInLines = safeMax)
  }

  val fieldModifier = modifier
    .let { if (label != null) it.padding(top = 8.dp) else it }
    .defaultMinSize(
      minWidth = OutlinedTextFieldDefaults.MinWidth,
      minHeight = OutlinedTextFieldDefaults.MinHeight
    )

  if (readOnly || !enabled) {
    // Render static Text inside DecorationBox so clickable wrappers (date/dropdown pickers) receive taps cleanly
    val displayStr = if (isPassword && value.isNotEmpty()) "•".repeat(value.length) else value
    Box(modifier = fieldModifier) {
      OutlinedTextFieldDefaults.DecorationBox(
        value = value,
        innerTextField = {
          Text(
            text = displayStr.ifEmpty { " " },
            style = mergedTextStyle,
            maxLines = if (singleLine) 1 else safeMax,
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

  BasicTextField(
    state = textFieldState,
    modifier = fieldModifier,
    enabled = enabled,
    readOnly = readOnly,
    textStyle = mergedTextStyle,
    keyboardOptions = keyboardOptions,
    onKeyboardAction = keyboardActionHandler,
    lineLimits = lineLimits,
    interactionSource = actualInteractionSource,
    cursorBrush = SolidColor(cursorColor),
    outputTransformation = if (isPassword) PasswordMaskOutputTransformation else null,
    decorator = TextFieldDecorator { innerTextField ->
      val decorationValue = if (textFieldState.text.isEmpty()) "" else " "
      OutlinedTextFieldDefaults.DecorationBox(
        value = decorationValue,
        innerTextField = innerTextField,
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
  val textFieldState = rememberSyncedTextFieldState(value = value, onValueChange = onValueChange)
  val textColor = textStyle.color.takeOrElse { Color(0xFF0F172A) }
  val mergedStyle = textStyle.merge(TextStyle(color = textColor))

  Box(modifier = modifier, contentAlignment = Alignment.CenterEnd) {
    if (textFieldState.text.isEmpty() && placeholder != null) {
      placeholder()
    }
    BasicTextField(
      state = textFieldState,
      modifier = Modifier.fillMaxWidth(),
      enabled = enabled,
      textStyle = mergedStyle,
      keyboardOptions = keyboardOptions,
      lineLimits = TextFieldLineLimits.SingleLine,
      cursorBrush = SolidColor(Color(0xFF0F766E))
    )
  }
}
