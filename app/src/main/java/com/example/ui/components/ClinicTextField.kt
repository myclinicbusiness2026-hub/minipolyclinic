package com.example.ui.components

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.text.method.PasswordTransformationMethod
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActionScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.viewinterop.AndroidView

private class EditTextBridge(
  var lastEmittedText: String,
  var onValueChange: (String) -> Unit,
  var keyboardActions: KeyboardActions,
  var imeAction: ImeAction,
  var singleLine: Boolean,
  var isPassword: Boolean
) {
  var isProgrammaticUpdate: Boolean = false
  val recentEmittedTexts: ArrayDeque<String> = ArrayDeque()
  var activeFocusInteraction: FocusInteraction.Focus? = null
}

private fun resolveAndroidInputType(
  keyboardOptions: KeyboardOptions,
  singleLine: Boolean,
  isPassword: Boolean
): Int {
  var inputType = when (keyboardOptions.keyboardType) {
    KeyboardType.Number -> InputType.TYPE_CLASS_NUMBER
    KeyboardType.Decimal -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
    KeyboardType.Phone -> InputType.TYPE_CLASS_PHONE
    KeyboardType.Email -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
    KeyboardType.Uri -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
    KeyboardType.Password -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
    KeyboardType.NumberPassword -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
    else -> InputType.TYPE_CLASS_TEXT
  }
  if (isPassword && (inputType and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT) {
    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
  } else if (isPassword && (inputType and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_NUMBER) {
    inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
  }
  if ((inputType and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT && !isPassword) {
    if (!singleLine) {
      inputType = inputType or InputType.TYPE_TEXT_FLAG_MULTI_LINE
    }
    inputType = when (keyboardOptions.capitalization) {
      KeyboardCapitalization.Characters -> inputType or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
      KeyboardCapitalization.Words -> inputType or InputType.TYPE_TEXT_FLAG_CAP_WORDS
      KeyboardCapitalization.Sentences -> inputType or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
      else -> inputType
    }
  }
  return inputType
}

private fun resolveAndroidImeOptions(imeAction: ImeAction, singleLine: Boolean): Int {
  val actionFlag = when (imeAction) {
    ImeAction.Done -> EditorInfo.IME_ACTION_DONE
    ImeAction.Go -> EditorInfo.IME_ACTION_GO
    ImeAction.Next -> EditorInfo.IME_ACTION_NEXT
    ImeAction.Previous -> EditorInfo.IME_ACTION_PREVIOUS
    ImeAction.Search -> EditorInfo.IME_ACTION_SEARCH
    ImeAction.Send -> EditorInfo.IME_ACTION_SEND
    ImeAction.None -> EditorInfo.IME_ACTION_NONE
    else -> if (singleLine) EditorInfo.IME_ACTION_DONE else EditorInfo.IME_ACTION_NONE
  }
  return actionFlag or EditorInfo.IME_FLAG_NO_EXTRACT_UI
}

private fun applyEditTextStyleAndConfig(
  editText: EditText,
  textStyle: TextStyle,
  textColor: Color,
  cursorColor: Color,
  enabled: Boolean,
  singleLine: Boolean,
  minLines: Int,
  maxLines: Int,
  keyboardOptions: KeyboardOptions,
  isPassword: Boolean,
  previousConfigTag: Pair<Boolean, Boolean>?
) {
  val needSingleLineReset = previousConfigTag == null || previousConfigTag.first != singleLine
  if (needSingleLineReset) {
    editText.setSingleLine(singleLine)
  }

  val targetInputType = resolveAndroidInputType(keyboardOptions, singleLine, isPassword)
  if (editText.inputType != targetInputType) {
    editText.inputType = targetInputType
  }
  val targetImeOptions = resolveAndroidImeOptions(keyboardOptions.imeAction, singleLine)
  if (editText.imeOptions != targetImeOptions) {
    editText.imeOptions = targetImeOptions
  }

  if (previousConfigTag == null || previousConfigTag.second != isPassword) {
    editText.transformationMethod = if (isPassword) PasswordTransformationMethod.getInstance() else null
  }
  editText.tag = singleLine to isPassword

  editText.setHorizontallyScrolling(singleLine)
  if (singleLine) {
    editText.minLines = 1
    editText.maxLines = 1
    editText.isVerticalScrollBarEnabled = false
  } else {
    val safeMin = minLines.coerceAtLeast(1)
    val safeMax = maxLines.coerceAtLeast(safeMin)
    editText.minLines = safeMin
    editText.maxLines = safeMax
    editText.isVerticalScrollBarEnabled = safeMax < Int.MAX_VALUE
  }

  val fontSizeSp = if (textStyle.fontSize.isSpecified) textStyle.fontSize.value else 14f
  editText.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp)

  val isBold = (textStyle.fontWeight?.weight ?: FontWeight.Normal.weight) >= FontWeight.SemiBold.weight
  val desiredStyle = if (isBold) Typeface.BOLD else Typeface.NORMAL
  if (editText.typeface == null || editText.typeface.style != desiredStyle) {
    editText.setTypeface(Typeface.DEFAULT, desiredStyle)
  }

  editText.setTextColor(textColor.toArgb())
  editText.highlightColor = cursorColor.copy(alpha = 0.25f).toArgb()
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
    val cursorDrawable = GradientDrawable().apply {
      setSize(4, 1)
      setColor(cursorColor.toArgb())
    }
    editText.textCursorDrawable = cursorDrawable
  }

  val horizGravity = when (textStyle.textAlign) {
    TextAlign.End, TextAlign.Right -> Gravity.END
    TextAlign.Center -> Gravity.CENTER_HORIZONTAL
    else -> Gravity.START
  }
  val vertGravity = if (singleLine) Gravity.CENTER_VERTICAL else Gravity.TOP
  editText.gravity = horizGravity or vertGravity

  editText.isEnabled = enabled
  editText.isFocusable = enabled
  editText.isFocusableInTouchMode = enabled
  editText.isCursorVisible = enabled
}

private fun syncExternalValueToEditText(
  editText: EditText,
  value: String,
  bridge: EditTextBridge,
  onLocalTextUpdated: (String) -> Unit
) {
  val currentBuffer = editText.text?.toString() ?: ""
  if (value == currentBuffer) {
    bridge.lastEmittedText = value
    onLocalTextUpdated(value)
    return
  }
  val echoIndex = bridge.recentEmittedTexts.lastIndexOf(value)
  if (editText.hasFocus() && echoIndex >= 0 && value.isNotEmpty()) {
    repeat(echoIndex + 1) {
      if (bridge.recentEmittedTexts.isNotEmpty()) bridge.recentEmittedTexts.removeFirst()
    }
    return
  }

  bridge.isProgrammaticUpdate = true
  try {
    val oldSel = editText.selectionStart.coerceAtLeast(0)
    val lenDiff = value.length - currentBuffer.length
    val targetSel = when {
      value.isEmpty() -> 0
      editText.hasFocus() -> (oldSel + lenDiff).coerceIn(0, value.length)
      else -> value.length
    }
    editText.setText(value)
    editText.setSelection(targetSel.coerceIn(0, editText.text?.length ?: 0))
    bridge.recentEmittedTexts.clear()
    bridge.lastEmittedText = value
    onLocalTextUpdated(value)
  } finally {
    bridge.isProgrammaticUpdate = false
  }
}

/**
 * Native Android EditText inside Compose Material3 OutlinedTextFieldDefaults.DecorationBox.
 *
 * Uses android.widget.EditText directly for Android InputConnection + Editable handling so
 * cursor position and composition stay completely stable for both English and Myanmar Unicode
 * typing/deletion anywhere in a string (including mid-string edits with text behind the cursor).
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
  var localText by remember { mutableStateOf(value) }
  val latestOnValueChange by rememberUpdatedState(onValueChange)
  val latestKeyboardActions by rememberUpdatedState(keyboardActions)
  val latestImeAction by rememberUpdatedState(keyboardOptions.imeAction)
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current

  val bridge = remember {
    EditTextBridge(
      lastEmittedText = value,
      onValueChange = latestOnValueChange,
      keyboardActions = latestKeyboardActions,
      imeAction = latestImeAction,
      singleLine = singleLine,
      isPassword = isPassword
    )
  }
  bridge.onValueChange = latestOnValueChange
  bridge.keyboardActions = latestKeyboardActions
  bridge.imeAction = latestImeAction
  bridge.singleLine = singleLine
  bridge.isPassword = isPassword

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

  val fieldModifier = modifier
    .let { if (label != null) it.padding(top = 8.dp) else it }
    .defaultMinSize(
      minWidth = OutlinedTextFieldDefaults.MinWidth,
      minHeight = OutlinedTextFieldDefaults.MinHeight
    )

  var editTextRef by remember { mutableStateOf<EditText?>(null) }

  val decorationDisplayValue = if (readOnly || !enabled) value else localText

  Box(
    modifier = fieldModifier.then(
      if (!readOnly && enabled) {
        Modifier.clickable(
          interactionSource = actualInteractionSource,
          indication = null
        ) {
          editTextRef?.let { et ->
            et.requestFocus()
            val imm = et.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(et, InputMethodManager.SHOW_IMPLICIT)
          }
        }
      } else Modifier
    )
  ) {
    OutlinedTextFieldDefaults.DecorationBox(
      value = decorationDisplayValue,
      innerTextField = {
        if (readOnly || !enabled) {
          val safeMin = minLines.coerceAtLeast(1)
          val safeMax = if (singleLine) 1 else maxLines.coerceAtLeast(safeMin)
          val displayStr = if (isPassword && value.isNotEmpty()) "•".repeat(value.length) else value
          Text(
            text = displayStr.ifEmpty { " " },
            style = mergedTextStyle,
            maxLines = safeMax,
            minLines = if (singleLine) 1 else safeMin,
            overflow = if (singleLine) TextOverflow.Ellipsis else TextOverflow.Clip,
            modifier = Modifier.fillMaxWidth()
          )
        } else {
          AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { ctx ->
              EditText(ctx).apply {
                editTextRef = this
                layoutParams = ViewGroup.LayoutParams(
                  ViewGroup.LayoutParams.MATCH_PARENT,
                  ViewGroup.LayoutParams.WRAP_CONTENT
                )
                background = null
                setPadding(0, 0, 0, 0)
                includeFontPadding = false
                minHeight = 0
                minimumHeight = 0
                minWidth = 0
                minimumWidth = 0

                applyEditTextStyleAndConfig(
                  editText = this,
                  textStyle = mergedTextStyle,
                  textColor = resolvedTextColor,
                  cursorColor = cursorColor,
                  enabled = enabled,
                  singleLine = singleLine,
                  minLines = minLines,
                  maxLines = maxLines,
                  keyboardOptions = keyboardOptions,
                  isPassword = isPassword,
                  previousConfigTag = null
                )

                bridge.isProgrammaticUpdate = true
                setText(value)
                setSelection(value.length)
                bridge.isProgrammaticUpdate = false

                addTextChangedListener(object : TextWatcher {
                  override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                  override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                  override fun afterTextChanged(s: Editable?) {
                    if (bridge.isProgrammaticUpdate) return
                    val currentText = s?.toString() ?: ""
                    if (currentText != bridge.lastEmittedText) {
                      bridge.lastEmittedText = currentText
                      bridge.recentEmittedTexts.addLast(currentText)
                      while (bridge.recentEmittedTexts.size > 24) {
                        bridge.recentEmittedTexts.removeFirst()
                      }
                      localText = currentText
                      bridge.onValueChange(currentText)
                    }
                  }
                })

                setOnFocusChangeListener { _, hasFocus ->
                  if (hasFocus) {
                    val focus = FocusInteraction.Focus()
                    bridge.activeFocusInteraction = focus
                    actualInteractionSource.tryEmit(focus)
                  } else {
                    bridge.activeFocusInteraction?.let { prev ->
                      actualInteractionSource.tryEmit(FocusInteraction.Unfocus(prev))
                    }
                    bridge.activeFocusInteraction = null
                  }
                }

                setOnTouchListener { v, event ->
                  if (!bridge.singleLine && (v.canScrollVertically(1) || v.canScrollVertically(-1))) {
                    when (event.actionMasked) {
                      MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                      MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                    }
                  }
                  false
                }

                setOnEditorActionListener { _, actionId, event ->
                  val isHardwareEnter = bridge.singleLine &&
                    event?.keyCode == KeyEvent.KEYCODE_ENTER &&
                    event.action == KeyEvent.ACTION_DOWN
                  val isImeSubmit = actionId == EditorInfo.IME_ACTION_DONE ||
                    actionId == EditorInfo.IME_ACTION_GO ||
                    actionId == EditorInfo.IME_ACTION_NEXT ||
                    actionId == EditorInfo.IME_ACTION_PREVIOUS ||
                    actionId == EditorInfo.IME_ACTION_SEARCH ||
                    actionId == EditorInfo.IME_ACTION_SEND
                  if (!isImeSubmit && !isHardwareEnter) {
                    return@setOnEditorActionListener false
                  }
                  val actions = bridge.keyboardActions
                  val handler = when {
                    actionId == EditorInfo.IME_ACTION_DONE -> actions.onDone
                    actionId == EditorInfo.IME_ACTION_GO -> actions.onGo
                    actionId == EditorInfo.IME_ACTION_NEXT -> actions.onNext
                    actionId == EditorInfo.IME_ACTION_PREVIOUS -> actions.onPrevious
                    actionId == EditorInfo.IME_ACTION_SEARCH -> actions.onSearch
                    actionId == EditorInfo.IME_ACTION_SEND -> actions.onSend
                    else -> when (bridge.imeAction) {
                      ImeAction.Done -> actions.onDone
                      ImeAction.Search -> actions.onSearch
                      ImeAction.Go -> actions.onGo
                      ImeAction.Send -> actions.onSend
                      ImeAction.Next -> actions.onNext
                      ImeAction.Previous -> actions.onPrevious
                      else -> actions.onDone ?: actions.onSearch ?: actions.onSend ?: actions.onGo
                    }
                  }
                  if (handler != null) {
                    val scope = object : KeyboardActionScope {
                      override fun defaultKeyboardAction(imeAction: ImeAction) {
                        if (imeAction == ImeAction.Done) {
                          keyboardController?.hide()
                          clearFocus()
                        }
                      }
                    }
                    handler.invoke(scope)
                    true
                  } else if (actionId == EditorInfo.IME_ACTION_DONE || isHardwareEnter) {
                    keyboardController?.hide()
                    clearFocus()
                    focusManager.clearFocus()
                    true
                  } else {
                    false
                  }
                }
              }
            },
            update = { editText ->
              editTextRef = editText
              @Suppress("UNCHECKED_CAST")
              val prevTag = editText.tag as? Pair<Boolean, Boolean>
              applyEditTextStyleAndConfig(
                editText = editText,
                textStyle = mergedTextStyle,
                textColor = resolvedTextColor,
                cursorColor = cursorColor,
                enabled = enabled,
                singleLine = singleLine,
                minLines = minLines,
                maxLines = maxLines,
                keyboardOptions = keyboardOptions,
                isPassword = isPassword,
                previousConfigTag = prevTag
              )
              syncExternalValueToEditText(
                editText = editText,
                value = value,
                bridge = bridge,
                onLocalTextUpdated = { localText = it }
              )
            }
          )
        }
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
}

/**
 * Compact borderless native EditText for custom inline input boxes (e.g. Cashier discount boxes).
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
  val latestOnValueChange by rememberUpdatedState(onValueChange)
  val bridge = remember {
    EditTextBridge(
      lastEmittedText = value,
      onValueChange = latestOnValueChange,
      keyboardActions = KeyboardActions.Default,
      imeAction = keyboardOptions.imeAction,
      singleLine = true,
      isPassword = false
    )
  }
  bridge.onValueChange = latestOnValueChange

  val textColor = textStyle.color.takeOrElse { Color(0xFF0F172A) }
  Box(modifier = modifier, contentAlignment = Alignment.CenterEnd) {
    if (value.isEmpty() && placeholder != null) {
      placeholder()
    }
    if (!enabled) {
      Text(
        text = value,
        style = textStyle.merge(TextStyle(color = textColor)),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    } else {
      AndroidView(
        modifier = Modifier.fillMaxWidth(),
        factory = { ctx ->
          EditText(ctx).apply {
            layoutParams = ViewGroup.LayoutParams(
              ViewGroup.LayoutParams.MATCH_PARENT,
              ViewGroup.LayoutParams.WRAP_CONTENT
            )
            background = null
            setPadding(0, 0, 0, 0)
            includeFontPadding = false
            minHeight = 0
            minimumHeight = 0
            minWidth = 0
            minimumWidth = 0
            applyEditTextStyleAndConfig(
              editText = this,
              textStyle = textStyle,
              textColor = textColor,
              cursorColor = Color(0xFF0F766E),
              enabled = true,
              singleLine = true,
              minLines = 1,
              maxLines = 1,
              keyboardOptions = keyboardOptions,
              isPassword = false,
              previousConfigTag = null
            )
            bridge.isProgrammaticUpdate = true
            setText(value)
            setSelection(value.length)
            bridge.isProgrammaticUpdate = false

            addTextChangedListener(object : TextWatcher {
              override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
              override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
              override fun afterTextChanged(s: Editable?) {
                if (bridge.isProgrammaticUpdate) return
                val currentText = s?.toString() ?: ""
                if (currentText != bridge.lastEmittedText) {
                  bridge.lastEmittedText = currentText
                  bridge.recentEmittedTexts.addLast(currentText)
                  while (bridge.recentEmittedTexts.size > 24) {
                    bridge.recentEmittedTexts.removeFirst()
                  }
                  bridge.onValueChange(currentText)
                }
              }
            })
          }
        },
        update = { editText ->
          @Suppress("UNCHECKED_CAST")
          val prevTag = editText.tag as? Pair<Boolean, Boolean>
          applyEditTextStyleAndConfig(
            editText = editText,
            textStyle = textStyle,
            textColor = textColor,
            cursorColor = Color(0xFF0F766E),
            enabled = true,
            singleLine = true,
            minLines = 1,
            maxLines = 1,
            keyboardOptions = keyboardOptions,
            isPassword = false,
            previousConfigTag = prevTag
          )
          syncExternalValueToEditText(
            editText = editText,
            value = value,
            bridge = bridge,
            onLocalTextUpdated = {}
          )
        }
      )
    }
  }
}
