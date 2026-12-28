package com.aiverse.feature.settings.presentation.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import com.aiverse.core.ui.AppAlertDialog as AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.aiverse.R
import com.aiverse.core.theme.Spacing
import com.aiverse.core.ui.AppTextField
import com.aiverse.core.ui.dialogTextFieldColors
import com.aiverse.feature.settings.domain.model.MAX_KEY_WEIGHT
import com.aiverse.feature.settings.domain.model.ProviderKey
import com.aiverse.feature.settings.domain.model.ProviderKeyImportError
import com.aiverse.feature.settings.domain.model.ProviderKeyImportResult
import com.aiverse.feature.settings.domain.model.ProviderKeyImporter

/**
 * 批量粘贴导入多个 Key：一行一条，可带名称与权重，权重留空按行序自动编号。
 * 解析失败时保留输入并在下方给出「第 N 行：原因」，整批不生效。
 */
@Composable
internal fun ProviderKeyImportDialog(
    existingKeys: List<ProviderKey>,
    onDismiss: () -> Unit,
    onImport: (List<ProviderKey>) -> Unit
) {
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = stringResource(R.string.provider_multi_key_import_title))
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(Spacing.xs))
                AppTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                    },
                    placeholder = stringResource(R.string.provider_multi_key_import_hint),
                    singleLine = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 280.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    colors = dialogTextFieldColors()
                )
                error?.let { message ->
                    Spacer(modifier = Modifier.height(Spacing.xs))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    when (val result = ProviderKeyImporter.parse(text, existingKeys)) {
                        is ProviderKeyImportResult.Success -> {
                            if (result.keys.isEmpty()) {
                                error = context.getString(R.string.provider_multi_key_import_empty)
                            } else {
                                onImport(result.keys)
                            }
                        }

                        is ProviderKeyImportResult.Failure -> {
                            val reason = when (result.reason) {
                                ProviderKeyImportError.EMPTY_KEY ->
                                    context.getString(R.string.provider_multi_key_import_error_empty_key)

                                ProviderKeyImportError.INVALID_KEY ->
                                    context.getString(R.string.provider_multi_key_import_error_invalid_key)

                                ProviderKeyImportError.INVALID_WEIGHT ->
                                    context.getString(R.string.provider_multi_key_import_error_invalid_weight, MAX_KEY_WEIGHT)

                                ProviderKeyImportError.TOO_MANY_COLUMNS ->
                                    context.getString(R.string.provider_multi_key_import_error_too_many_columns)
                            }
                            error = context.getString(R.string.provider_multi_key_import_error_line, result.lineNumber, reason)
                        }
                    }
                },
                enabled = text.isNotBlank()
            ) {
                Text(stringResource(R.string.provider_multi_key_import_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}
