package com.aiverse.feature.plugins.presentation

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.aiverse.core.ui.AppIcon as Icon
import compose.icons.FeatherIcons
import compose.icons.feathericons.XCircle

/**
 * 插件导入页：支持 `aiverse://plugin?url=` 协议直链，以及外部「打开方式」传入的 zip。
 * 下载/导入完成后自动弹出与插件商店一致的安装预览底部弹层；取消后留在本页显示「已取消安装」，
 * 可重新安装或从左上角返回。安装成功后由外层跳转到设置 → 插件已安装列表。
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
    var cancelled by remember(url, uri, requestVersion) { mutableStateOf(false) }

    fun startImport() {
        if (uri != null) {
            viewModel.import(uri)
        } else {
            viewModel.submitImportInput(url.orEmpty())
        }
    }

    LaunchedEffect(url, uri, requestVersion) {
        // 已在同一路由收到新链接 / 新文件时清掉上一次预览，再开始新的校验。
        cancelled = false
        viewModel.dismissImport()
        viewModel.resetRepositoryResolve()
        startImport()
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
    val preview = state as? PluginImportState.Preview
    val importingFile = uri != null
    val activeStatus = !cancelled && (
        resolvingRepository ||
            (choose == null && resolveFailed == null &&
                (state is PluginImportState.Idle || state is PluginImportState.Reading))
        )
    val progressText = stringResource(
        if (importingFile) R.string.plugin_import_status_importing
        else R.string.plugin_import_status_downloading
    )

    Box(modifier = Modifier.fillMaxSize().systemBarsPadding()) {
        Column(modifier = Modifier.fillMaxSize()) {
            PluginBackBar(
                onBack = onBack,
                title = stringResource(R.string.plugin_import_title),
                trailing = {
                    if (activeStatus) {
                        Text(
                            text = stringResource(
                                if (resolvingRepository) R.string.plugin_import_resolving else
                                    if (importingFile) R.string.plugin_import_status_importing
                                    else R.string.plugin_import_status_downloading
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                    cancelled -> {
                        PluginImportCancelledState(
                            onRetry = {
                                cancelled = false
                                startImport()
                            }
                        )
                    }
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
                                text = progressText,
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
        if (preview != null && !cancelled) {
            PluginPreviewSheet(
                state = preview,
                onInstall = viewModel::confirmInstall,
                onDismiss = {
                    if (!preview.installing) {
                        viewModel.dismissImport()
                        cancelled = true
                    }
                }
            )
        }
    }
}

@Composable
private fun PluginImportCancelledState(onRetry: () -> Unit) {
    Box(
        modifier = Modifier
            .size(64.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = FeatherIcons.XCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(30.dp)
        )
    }
    Spacer(modifier = Modifier.height(Spacing.md))
    Text(
        text = stringResource(R.string.plugin_import_cancelled),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface
    )
    Spacer(modifier = Modifier.height(Spacing.xs))
    Text(
        text = stringResource(R.string.plugin_import_cancelled_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(Spacing.lg))
    Button(onClick = onRetry) {
        Text(text = stringResource(R.string.plugin_import_retry))
    }
}
