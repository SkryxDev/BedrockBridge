package dev.skryx.bedrockbridge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.skryx.bedrockbridge.BuildConfig
import dev.skryx.bedrockbridge.Page
import dev.skryx.bedrockbridge.R
import dev.skryx.bedrockbridge.Stage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.bridge_ffi.BundledLibrary
import uniffi.bridge_ffi.libraries
import uniffi.bridge_ffi.libraryLicences
import uniffi.bridge_ffi.licenceText

private val Thanks = listOf(
    "Jetpack Compose" to "Apache 2.0",
    "nethernet" to "Apache 2.0",
    "tokio" to "MIT",
    "UniFFI" to "MPL 2.0",
    "JetBrains Mono" to "OFL 1.1",
)

@Composable
fun CreditsPage(onOpen: (Page) -> Unit, onCode: () -> Unit, onBack: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Night.bedrock)) {
        Box(Modifier.verticalScroll(rememberScrollState()), Alignment.TopCenter) {
            BridgeScene(Stage.Transferred, SceneFrame.Page)
            Column(
                Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                    .widthIn(max = 600.dp).padding(horizontal = 16.dp).padding(top = 258.dp, bottom = 24.dp),
            ) {
                Wordmark(Modifier.padding(horizontal = 6.dp))
                Text(
                    buildAnnotatedString {
                        appendLine(stringResource(R.string.credits_version, BuildConfig.VERSION_NAME))
                        append(stringResource(R.string.credits_author))
                        append(' ')
                        withStyle(SpanStyle(color = Night.text, fontWeight = FontWeight.Bold)) { append("SkryxDev") }
                    },
                    Modifier.padding(start = 6.dp, end = 6.dp, top = 10.dp, bottom = 16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Night.textSoft,
                )
                Group {
                    LinkRow(
                        stringResource(R.string.licence_title), stringResource(R.string.licence_detail),
                        { onOpen(Page.Licence) }, first = true,
                    )
                    LinkRow(
                        stringResource(R.string.code_title), stringResource(R.string.code_place), onCode, external = true,
                    )
                }
                SectionLabel(stringResource(R.string.credits_thanks))
                Group {
                    Column(Modifier.padding(horizontal = 16.dp).padding(top = 10.dp)) {
                        Thanks.forEach { (name, licence) -> NameAndLicence(name, licence) }
                    }
                    Text(
                        stringResource(R.string.libraries_title),
                        Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpen(Page.Libraries) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = Night.lantern,
                    )
                }
                Text(
                    stringResource(R.string.credits_unofficial),
                    Modifier.padding(horizontal = 6.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = Night.hint,
                )
            }
        }
        Spacer(
            Modifier.fillMaxWidth().height(80.dp).background(
                Brush.verticalGradient(listOf(Night.shade.copy(alpha = 0.55f), Color.Transparent)),
            ),
        )
        Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp, vertical = 10.dp)) {
            BackButton(onBack, Night.shade.copy(alpha = 0.78f))
        }
    }
}

@Composable
private fun NameAndLicence(name: String, licence: String) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 28.dp).padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = Night.text)
        Text(
            licence, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Night.textSoft, textAlign = TextAlign.End,
        )
    }
}

@Composable
fun LicencePage(onBack: () -> Unit) {
    val text by produceState(emptyList<String>()) { value = withContext(Dispatchers.Default) { licenceText() } }
    LongText("GNU GPL 3.0", emptyList(), text, onBack)
}

@Composable
fun LibrariesPage(onBack: () -> Unit) {
    val list by produceState(emptyList<BundledLibrary>()) { value = withContext(Dispatchers.Default) { libraries() } }
    val text by produceState(emptyList<String>()) { value = withContext(Dispatchers.Default) { libraryLicences() } }
    LongText(stringResource(R.string.libraries_title), list, text, onBack)
}

/** Migliaia di paragrafi: si preparano solo quelli sullo schermo. */
@Composable
private fun LongText(title: String, libraries: List<BundledLibrary>, text: List<String>, onBack: () -> Unit) {
    val safe = WindowInsets.safeDrawing.asPaddingValues()
    Box(Modifier.fillMaxSize().background(Night.bedrock), Alignment.TopCenter) {
        SelectionContainer {
            LazyColumn(
                Modifier.widthIn(max = 632.dp).fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)),
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp, top = 10.dp, bottom = safe.calculateBottomPadding() + 24.dp,
                ),
            ) {
                item { PageTitle(title, onBack) }
                items(libraries) { NameAndLicence("${it.name} ${it.version}".trim(), it.licence) }
                if (libraries.isNotEmpty()) item { Spacer(Modifier.height(24.dp)) }
                items(text) {
                    Text(it, Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.bodySmall, color = Night.textSoft)
                }
            }
        }
    }
}
