package com.campushangout.android.designsystem.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.campushangout.android.designsystem.theme.CauBlue
import com.campushangout.android.designsystem.theme.Background
import com.campushangout.android.designsystem.theme.Gray300
import com.campushangout.android.designsystem.theme.Gray500
import com.campushangout.android.designsystem.theme.Gray700
import com.campushangout.android.designsystem.theme.Red
import com.campushangout.android.designsystem.theme.White

/**
 * Figma text field: label above, white rounded field, helper or error text and an optional counter below.
 * Pass [onClick] for picker fields (date, time, country): the field becomes read-only and opens the picker.
 */
@Composable
fun ChTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    helper: String? = null,
    error: String? = null,
    counter: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    Column(modifier = modifier) {
        if (label != null) {
            Text(text = label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(6.dp))
        }
        Box {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled,
                readOnly = onClick != null,
                textStyle = MaterialTheme.typography.bodyLarge,
                placeholder = if (placeholder != null) {
                    { Text(text = placeholder, style = MaterialTheme.typography.bodyLarge, color = Gray500) }
                } else {
                    null
                },
                trailingIcon = trailing,
                isError = error != null,
                visualTransformation = visualTransformation,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                singleLine = singleLine,
                minLines = minLines,
                maxLines = if (singleLine) 1 else Int.MAX_VALUE,
                shape = MaterialTheme.shapes.large,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = White,
                    unfocusedContainerColor = White,
                    errorContainerColor = White,
                    disabledContainerColor = Background,
                    focusedBorderColor = CauBlue,
                    unfocusedBorderColor = Gray500,
                    errorBorderColor = Red,
                    disabledBorderColor = Gray300,
                    cursorColor = CauBlue,
                ),
            )
            if (onClick != null && enabled) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(MaterialTheme.shapes.large)
                        .clickable(onClick = onClick),
                )
            }
        }
        val note = error ?: helper
        if (note != null || counter != null) {
            Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(
                    text = note.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (error != null) MaterialTheme.colorScheme.error else Gray700,
                    modifier = Modifier.weight(1f),
                )
                if (counter != null) {
                    Text(text = counter, style = MaterialTheme.typography.bodySmall, color = Gray700)
                }
            }
        }
    }
}
