package com.example.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActionScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

/**
 * Myanmar Unicode-safe OutlinedTextField wrapper.
 *
 * Uses Compose Foundation's BasicTextField(TextFieldState) (BTF2) for standard text
 * so Android IME edits/deletions mid-string with multi-codepoint Myanmar clusters never
 * desync UTF-16 cursor offsets or jump across lines. Falls back to Material3
 * OutlinedTextField only when a custom VisualTransformation (e.g. password masking) is used.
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
  if (visualTransformation != VisualTransformation.None) {
    var textFieldValueState by remember {
      mutableStateOf(TextFieldValue(text = value, selection = TextRange(value.length)))
    }
    var lastEmittedText by remember { mutableStateOf(value) }
    if (value != lastEmittedText && value != textFieldValueState.text) {
      val clampedStart = textFieldValueState.selection.start.coerceIn(0, value.length)
      val clampedEnd = textFieldValueState.selection.end.coerceIn(0, value.length)
      textFieldValueState = TextFieldValue(
        text = value,
        selection = if (value.isEmpty()) TextRange.Zero else TextRange(clampedStart, clampedEnd),
        composition = null
      )
      lastEmittedText = value
    }
    OutlinedTextField(
      value = textFieldValueState,
      onValueChange = { newTfv ->
        val textChanged = newTfv.text != textFieldValueState.text
        textFieldValueState = newTfv
        if (textChanged) {
          lastEmittedText = newTfv.text
          onValueChange(newTfv.text)
        }
      },
      modifier = modifier,
      enabled = enabled,
      readOnly = readOnly,
      textStyle = textStyle,
      label = label,
      placeholder = placeholder,
      leadingIcon = leadingIcon,
      trailingIcon = trailingIcon,
      prefix = prefix,
      suffix = suffix,
      supportingText = supportingText,
      isError = isError,
      visualTransformation = visualTransformation,
      keyboardOptions = keyboardOptions,
      keyboardActions = keyboardActions,
      singleLine = singleLine,
      maxLines = maxLines,
      minLines = minLines,
      interactionSource = interactionSource,
      shape = shape,
      colors = colors
    )
    return
  }

  val actualInteractionSource = interactionSource ?: remember { MutableInteractionSource() }
  val isFocused by actualInteractionSource.collectIsFocusedAsState()
  val textFieldState = rememberTextFieldState(initialText = value)
  val latestOnValueChange by rememberUpdatedState(onValueChange)
  var lastSyncedText by remember { mutableStateOf(value) }
  // Track recently emitted strings from this field so stale 1-frame-late parent recompositions
  // during fast Myanmar IME composition/deletion NEVER overwrite TextFieldState or jump cursor.
  val recentEmittedTexts = remember { ArrayDeque<String>() }
  var lastLocalEditMs by remember { mutableLongStateOf(0L) }

  LaunchedEffect(textFieldState) {
    snapshotFlow { textFieldState.text.toString() }
      .collect { currentText ->
        if (currentText != lastSyncedText) {
          lastSyncedText = currentText
          lastLocalEditMs = System.currentTimeMillis()
          recentEmittedTexts.addLast(currentText)
          while (recentEmittedTexts.size > 24) {
            recentEmittedTexts.removeFirst()
          }
          latestOnValueChange(currentText)
        }
      }
  }

  LaunchedEffect(value) {
    val currentBuffer = textFieldState.text.toString()
    if (value == currentBuffer) {
      lastSyncedText = value
      return@LaunchedEffect
    }
    // Ignore stale parent echo of an earlier local edit while IME is ahead
    val echoIndex = recentEmittedTexts.lastIndexOf(value)
    if (echoIndex >= 0 && value.isNotEmpty()) {
      repeat(echoIndex + 1) {
        if (recentEmittedTexts.isNotEmpty()) recentEmittedTexts.removeFirst()
      }
      return@LaunchedEffect
    }
    // Wait briefly if focused and user typed within last 350ms (unless external clear to "")
    if (isFocused && value.isNotEmpty() && (System.currentTimeMillis() - lastLocalEditMs) < 350L) {
      return@LaunchedEffect
    }
    recentEmittedTexts.clear()
    lastSyncedText = value
    if (value.isEmpty()) {
      textFieldState.setTextAndPlaceCursorAtEnd("")
    } else {
      val prevSel = textFieldState.selection
      textFieldState.edit {
        replace(0, length, value)
        val targetStart = prevSel.start.coerceIn(0, length)
        val targetEnd = prevSel.end.coerceIn(0, length)
        selection = TextRange(targetStart, targetEnd)
      }
    }
  }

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

  val lineLimits = if (singleLine) {
    TextFieldLineLimits.SingleLine
  } else {
    val safeMin = minLines.coerceAtLeast(1)
    val safeMax = maxLines.coerceAtLeast(safeMin)
    TextFieldLineLimits.MultiLine(minHeightInLines = safeMin, maxHeightInLines = safeMax)
  }

  val latestKeyboardActions by rememberUpdatedState(keyboardActions)
  val latestImeAction by rememberUpdatedState(keyboardOptions.imeAction)
  val actionHandler = remember {
    KeyboardActionHandler { performDefaultAction ->
      val scope = object : KeyboardActionScope {
        override fun defaultKeyboardAction(imeAction: ImeAction) {
          performDefaultAction()
        }
      }
      val actions = latestKeyboardActions
      val handler = when (latestImeAction) {
        ImeAction.Done -> actions.onDone
        ImeAction.Go -> actions.onGo
        ImeAction.Next -> actions.onNext
        ImeAction.Previous -> actions.onPrevious
        ImeAction.Search -> actions.onSearch
        ImeAction.Send -> actions.onSend
        else -> actions.onDone ?: actions.onSearch ?: actions.onSend ?: actions.onGo
      }
      if (handler != null) {
        handler.invoke(scope)
      } else {
        performDefaultAction()
      }
    }
  }

  val fieldModifier = modifier
    .let { if (label != null) it.padding(top = 8.dp) else it }
    .defaultMinSize(
      minWidth = OutlinedTextFieldDefaults.MinWidth,
      minHeight = OutlinedTextFieldDefaults.MinHeight
    )

  BasicTextField(
    state = textFieldState,
    modifier = fieldModifier,
    enabled = enabled,
    readOnly = readOnly,
    textStyle = mergedTextStyle,
    keyboardOptions = keyboardOptions,
    onKeyboardAction = actionHandler,
    lineLimits = lineLimits,
    interactionSource = actualInteractionSource,
    cursorBrush = SolidColor(cursorColor),
    decorator = TextFieldDecorator { innerTextField ->
      OutlinedTextFieldDefaults.DecorationBox(
        value = textFieldState.text.toString(),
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
