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
 * Plain String-backed Compose OutlinedTextField can lose cursor selection and
 * IME composition across multi-codepoint Myanmar grapheme clusters when editing
 * in the middle of existing text. Holding TextFieldValue internally preserves
 * the exact selection and composition range across recompositions.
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

  val currentTfv = if (textFieldValueState.text == value) {
    textFieldValueState
  } else {
    // External programmatic change (e.g. preset chip or reset): clamp selection safely
    val clampedStart = textFieldValueState.selection.start.coerceIn(0, value.length)
    val clampedEnd = textFieldValueState.selection.end.coerceIn(0, value.length)
    TextFieldValue(
      text = value,
      selection = if (value.isEmpty()) TextRange.Zero else TextRange(clampedStart, clampedEnd),
      composition = null
    )
  }

  SideEffect {
    if (textFieldValueState != currentTfv) {
      textFieldValueState = currentTfv
    }
  }

  OutlinedTextField(
    value = currentTfv,
    onValueChange = { newTfv ->
      val textChanged = newTfv.text != textFieldValueState.text
      textFieldValueState = newTfv
      if (textChanged) {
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
