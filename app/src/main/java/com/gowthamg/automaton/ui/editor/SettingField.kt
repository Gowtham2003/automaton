package com.gowthamg.automaton.ui.editor

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.gowthamg.automaton.model.Setting
import com.gowthamg.automaton.model.SettingType
import com.gowthamg.automaton.ui.common.hint

/** The form field for one setting. [input] is what was typed; see [Setting.valueOf]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingField(
    setting: Setting,
    input: String,
    onInput: (String) -> Unit,
    problem: String?,
    hasSavedSecret: Boolean = false
) {
    val isSecret = setting.type == SettingType.SECRET
    val hint = when {
        problem != null -> problem
        isSecret && hasSavedSecret && input.isEmpty() -> "Saved. Leave empty to keep it"
        setting.type == SettingType.URL && input.trim().startsWith("http://", ignoreCase = true) ->
            "Not encrypted: others on the network can read what is sent"
        else -> null
    }
    val supportingText: @Composable (() -> Unit)? = hint?.let { { Text(it) } }

    when (setting.type) {
        SettingType.BOOLEAN -> Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(input.toBoolean(), role = Role.Switch) { onInput(it.toString()) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(setting.label, Modifier.weight(1f))
            Switch(checked = input.toBoolean(), onCheckedChange = null)
        }

        SettingType.CHOICE -> {
            var expanded by remember { mutableStateOf(false) }
            ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                OutlinedTextField(
                    value = input,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(setting.label) },
                    isError = problem != null,
                    supportingText = supportingText,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                    modifier = Modifier
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    setting.options.forEach { option ->
                        DropdownMenuItem(text = { Text(option) }, onClick = { onInput(option); expanded = false })
                    }
                }
            }
        }

        else -> OutlinedTextField(
            value = input,
            onValueChange = onInput,
            label = { Text(setting.label) },
            singleLine = setting.type != SettingType.TEXT,
            isError = problem != null,
            supportingText = supportingText,
            visualTransformation = if (isSecret) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = when (setting.type) {
                    // Not Number: that keyboard often has no minus or decimal point
                    SettingType.URL -> KeyboardType.Uri
                    SettingType.SECRET -> KeyboardType.Password
                    else -> KeyboardType.Text
                }
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
