package com.aiverse.feature.plugins.presentation

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aiverse.R
import com.aiverse.core.theme.Radius
import com.aiverse.core.theme.Spacing

/**
 * 插件导入页：支持 `aiverse://plugin?url=` 协议直链、外部「打开方式」传入的插件链接，
 * 以及文件管理器「打开方式」/ 其它应用分享的 zip 或链接文本。
 * 作为应用内真实路由挂在主 NavHost 下，不再是独立临时 Activity。下载或读取校验完成后右上角提供
 * 「安装」，成功后由外层跳转到设置 → 插件已安装列表，返回栈保持 设置 → 对话页。
 */
@Composable
internal fun PluginImportRoute(
    url: String?,
    uri: Uri? = null,
    requestVersion: Int = 0,
    onBack: () -> Unit,
    onInstalled: () -> Unit,
    viewModel: PluginsViewModel = hiltViewModel()
) {
    val state by viewModel.importState.collectAsStateWithLifecycle()
    val resolveState by viewModel.repositoryResolve.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(url, uri, requestVersion) {
        // 已在同一路由收到新链接 / 新文件时清掉上一次预览，再开始新的校验。
        viewModel.dismissImport()
        viewModel.resetRepositoryResolve()
        if (uri != null) {
            viewModel.import(uri)
        } else {
            viewModel.submitImportInput(url.orEmpty())
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.pluginInstalledEvents.collect {
            Toast.makeText(context, context.getString(R.string.plugin_import_success), Toast.LENGTH_LONG).show()
            onInstalled()
        }
    }
    DisposableEffect(viewModel) {
        onDispose {
            viewModel.dismissImport()
            viewModel.resetRepositoryResolve()
        }
    }

    val resolvingRepository = resolveState is PluginRepositoryResolveState.Resolving
    val choose = resolveState as? PluginRepositoryResolveState.Choose
    val resolveFailed = resolveState as? PluginRepositoryResolveState.Failed

    Column(modifier = Modifier.fillMaxSize().systemBarsPadding()) {
        PluginBackBar(
            onBack = onBack,
            title = stringResource(R.string.plugin_import_title),
            trailing = {
                val preview = state as? PluginImportState.Preview
                if (preview != null) {
                    Button(
                        onClick = viewModel::confirmInstall,
                        enabled = !preview.installing
                    ) {
                        if (preview.installing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(text = stringResource(R.string.plugin_import_confirm))
                        }
                    }
                }
            }
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = stringResource(R.string.plugin_import_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(Spacing.md))
            when {
                resolvingRepository -> {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(Spacing.md))
                    Text(
                        text = stringResource(R.string.plugin_import_resolving),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                choose != null -> {
                    Text(
                        text = stringResource(R.string.plugins_add_repository_choose),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        choose.assets.forEach { asset ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.installFromRepository(choose.repository, asset)
                                    },
                                shape = RoundedCornerShape(Radius.mdLarge),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md)) {
                                    Text(
                                        text = asset.pluginId,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "v${asset.version}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                resolveFailed != null -> {
                    Text(
                        text = stringResource(resolveFailed.messageRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }
                else -> when (val current = state) {
                    PluginImportState.Idle, PluginImportState.Reading -> {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(Spacing.md))
                        Text(
                            text = stringResource(
                                if (uri != null) R.string.plugin_import_reading_file else R.string.plugin_import_downloading
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    is PluginImportState.Preview -> {
                        val manifest = current.preview.manifest
                        Text(
                            text = "${manifest.id} ${manifest.version}",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        current.error?.let { error ->
                            Spacer(modifier = Modifier.height(Spacing.sm))
                            Text(
                                text = pluginErrorMessage(error),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    is PluginImportState.Failed -> {
                        val message = current.messageRes?.let { stringResource(it) }
                            ?: current.errors.firstOrNull()?.let { pluginErrorMessage(it) }
                            ?: stringResource(R.string.plugin_import_failed)
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}
