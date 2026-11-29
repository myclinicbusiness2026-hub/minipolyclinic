package com.example.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation

/**
 * Myanmar Unicode-safe OutlinedTextField wrapper.
 *
 * Preserves TextFieldValue selection and IME composition across recompositions,
 * and avoids resetting cursor position when parent StateFlow/state updates lag
 * by a frame behind fast typing or backspace in multi-codepoint Myanmar text.
 */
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
  var textFieldValueState by remember {
    mutableStateOf(TextFieldValue(text = value, selection = TextRange(value.length)))
  }
  var lastEmittedText by remember { mutableStateOf(value) }

  // Only sync external programmatic changes (e.g., preset chip, clear button, initial load),
  // NEVER overwrite local IME state with a stale parent value while typing.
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
}
