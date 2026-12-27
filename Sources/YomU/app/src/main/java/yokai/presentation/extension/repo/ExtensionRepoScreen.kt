package yokai.presentation.extension.repo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExtensionOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.util.compose.LocalAlertDialog
import eu.kanade.tachiyomi.util.compose.LocalBackPress
import eu.kanade.tachiyomi.util.compose.currentOrThrow
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.flow.collectLatest
import yokai.domain.ComposableAlertDialog
import yokai.domain.extension.repo.model.ExtensionRepo
import yokai.i18n.*
import yokai.presentation.AppBarType
import yokai.presentation.YokaiScaffold
import yokai.presentation.component.EmptyScreen
import yokai.presentation.component.ToolTipButton
import yokai.presentation.extension.repo.component.ExtensionRepoInput
import yokai.presentation.extension.repo.component.ExtensionRepoItem
import yokai.presentation.extension.repo.component.ExtensionRepoPresetCard
import android.R as AR

private const val KEIYOUSHI_REPO_URL = "https://github.com/keiyoushi/extensions/raw/repo/index.pb"

@Composable
fun ExtensionRepoScreen(
    title: String,
    viewModel: ExtensionRepoViewModel = viewModel(),
    repoUrl: String? = null,
) {
    val onBackPress = LocalBackPress.currentOrThrow
    val context = LocalContext.current
    val repoState by viewModel.repoState.collectAsState()
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val alertDialog = LocalAlertDialog.currentOrThrow

    YokaiScaffold(
        onNavigationIconClicked = onBackPress,
        title = title,
        appBarType = AppBarType.SMALL,
        scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(
            state = rememberTopAppBarState(),
            canScroll = { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 },
        ),
        actions = {
            ToolTipButton(
                toolTipLabel = stringResource(MR.strings.refresh),
                icon = Icons.Outlined.Refresh,
                buttonClicked = {
                    context.toast(MR.strings.refreshing)
                    viewModel.refreshRepos()
                },
            )
        },
    ) { innerPadding ->
        if (repoState is ExtensionRepoState.Loading) return@YokaiScaffold

        val repos = (repoState as ExtensionRepoState.Success).repos
        val clipboard = LocalClipboardManager.current
        val hasKeiyoushi = repos.any { it.baseUrl.contains("keiyoushi", ignoreCase = true) }

        alertDialog.content?.let { it() }

        LazyColumn(
            modifier = Modifier.padding(innerPadding),
            userScrollEnabled = true,
            verticalArrangement = Arrangement.Top,
            state = listState,
        ) {
            item {
                ExtensionRepoInput(
                    title = stringResource(MR.strings.action_add_repo),
                    helperText = stringResource(MR.strings.repo_input_helper),
                    inputText = inputText,
                    inputHint = stringResource(MR.strings.label_add_repo),
                    onInputChange = { inputText = it },
                    onAddClick = { url ->
                        alertDialog.content = {
                            ExtensionRepoAddConfirmPrompt(
                                repoUrl = url,
                                onDismissRequest = { alertDialog.content = null },
                                onConfirm = { viewModel.addRepo(url) },
                            )
                        }
                    },
                )
            }

            if (!hasKeiyoushi) {
                item {
                    Text(
                        text = stringResource(MR.strings.repo_quick_add_title),
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
                    )
                }
                item {
                    ExtensionRepoPresetCard(
                        title = "Keiyoushi",
                        subtitle = stringResource(MR.strings.repo_keiyoushi_subtitle),
                        actionLabel = stringResource(MR.strings.add),
                        onAddClick = { viewModel.addRepo(KEIYOUSHI_REPO_URL) },
                    )
                }
            }

            if (repos.isEmpty()) {
                item {
                    EmptyScreen(
                        modifier = Modifier.fillParentMaxHeight(0.55f),
                        image = Icons.Filled.ExtensionOff,
                        message = stringResource(MR.strings.information_empty_repos),
                        scrollable = false,
                    )
                }
                return@LazyColumn
            }

            item {
                Text(
                    text = stringResource(MR.strings.repo_added_section),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp),
                )
            }

            repos.forEach { repo ->
                item(key = repo.baseUrl) {
                    ExtensionRepoItem(
                        extensionRepo = repo,
                        onCopyClick = { url ->
                            clipboard.setText(AnnotatedString(url))
                            context.toast(MR.strings.repo_url_copied)
                        },
                        onDeleteClick = { repoToDelete ->
                            alertDialog.content = { ExtensionRepoDeletePrompt(repoToDelete, alertDialog, viewModel) }
                        },
                    )
                }
            }
        }
    }

    LaunchedEffect(repoUrl) {
        val url = repoUrl?.trim().orEmpty()
        if (url.isNotEmpty()) {
            alertDialog.content = {
                ExtensionRepoAddConfirmPrompt(
                    repoUrl = url,
                    onDismissRequest = { alertDialog.content = null },
                    onConfirm = { viewModel.addRepo(url) },
                )
            }
        }
    }
    
    LaunchedEffect(Unit) {
        viewModel.event.collectLatest { event ->
            if (event is ExtensionRepoEvent.LocalizedMessage)
                context.toast(event.stringRes)
            if (event is ExtensionRepoEvent.Success)
                inputText = ""
            if (event is ExtensionRepoEvent.ShowDialog)
                alertDialog.content = {
                    if (event.dialog is RepoDialog.Conflict) {
                        ExtensionRepoReplacePrompt(
                            oldRepo = event.dialog.oldRepo,
                            newRepo = event.dialog.newRepo,
                            onDismissRequest = { alertDialog.content = null },
                            onMigrate = { viewModel.replaceRepo(event.dialog.newRepo) },
                        )
                    }
                }
        }
    }
}

@Composable
fun ExtensionRepoReplacePrompt(
    oldRepo: ExtensionRepo,
    newRepo: ExtensionRepo,
    onDismissRequest: () -> Unit,
    onMigrate: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(
                onClick = {
                    onMigrate()
                    onDismissRequest()
                },
            ) {
                Text(text = stringResource(MR.strings.action_replace_repo))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(AR.string.cancel))
            }
        },
        title = {
            Text(text = stringResource(MR.strings.action_replace_repo_title))
        },
        text = {
            Text(text = stringResource(MR.strings.action_replace_repo_message, newRepo.name, oldRepo.name))
        },
    )
}

@Composable
fun ExtensionRepoDeletePrompt(repoToDelete: String, alertDialog: ComposableAlertDialog, viewModel: ExtensionRepoViewModel) {
    AlertDialog(
        title = {
            Text(
                text = stringResource(MR.strings.confirm_delete_repo_title),
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Text(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                text = stringResource(MR.strings.confirm_delete_repo, repoToDelete),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        onDismissRequest = { alertDialog.content = null },
        confirmButton = {
            TextButton(
                onClick = {
                    viewModel.deleteRepo(repoToDelete)
                    alertDialog.content = null
                }
            ) {
                Text(
                    text = stringResource(MR.strings.delete),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 14.sp,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = { alertDialog.content = null }) {
                Text(
                    text = stringResource(MR.strings.cancel),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 14.sp,
                )
            }
        },
    )
}

@Composable
fun ExtensionRepoAddConfirmPrompt(
    repoUrl: String,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        title = {
            Text(
                text = stringResource(MR.strings.confirm_add_repo_title),
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Text(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                text = stringResource(MR.strings.confirm_add_repo_message, repoUrl) +
                    "\n\n" +
                    stringResource(MR.strings.confirm_add_repo_trust_warning),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm()
                    onDismissRequest()
                },
            ) {
                Text(
                    text = stringResource(MR.strings.add),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(
                    text = stringResource(MR.strings.cancel),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
    )
}
