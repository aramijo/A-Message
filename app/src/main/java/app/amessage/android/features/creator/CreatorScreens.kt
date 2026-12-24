package app.amessage.android.features.creator

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.amessage.android.AppConfig
import app.amessage.android.R
import app.amessage.android.core.design.AMessageSpacing
import app.amessage.android.core.design.AMessageTheme
import app.amessage.android.core.design.EditorialCard
import app.amessage.android.core.design.InitialsAvatar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutCreatorScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                title = { Text(stringResource(R.string.settings_about_creator)) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(AMessageSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AMessageSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            InitialsAvatar(label = AppConfig.CREATOR_DISPLAY_NAME, size = 76.dp, accent = true)
            Text(
                text = stringResource(R.string.creator_attributed, AppConfig.CREATOR_DISPLAY_NAME),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center
            )
            Text(
                text = "${AppConfig.APP_NAME} · ${stringResource(R.string.about_version, AppConfig.VERSION_NAME, AppConfig.VERSION_CODE)}",
                style = MaterialTheme.typography.bodySmall,
                color = AMessageTheme.semantic.mutedText
            )

            EditorialCard {
                Column(modifier = Modifier.padding(AMessageSpacing.lg), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val localizedBio = AppConfig.CREATOR_BIO.ifBlank { stringResource(R.string.creator_bio_text) }
                    Text(
                        localizedBio,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            textDirection = androidx.compose.ui.text.style.TextDirection.ContentOrLtr,
                            lineHeight = androidx.compose.ui.unit.TextUnit(25f, androidx.compose.ui.unit.TextUnitType.Sp)
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            EditorialCard {
                Column(modifier = Modifier.padding(AMessageSpacing.lg), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (AppConfig.isSupportUrlConfigured) {
                        Button(
                            onClick = { safeOpenExternal(context, AppConfig.SUPPORT_URL) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(AMessageSpacing.minTouch)
                        ) {
                            Icon(Icons.Outlined.Coffee, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(stringResource(R.string.settings_buy_coffee))
                        }
                    }
                    val hasWebsite = AppConfig.isValidExternalHttpsUrl(AppConfig.CREATOR_WEBSITE_URL)
                    val validSocials = AppConfig.CREATOR_SOCIAL_URLS.filterValues { AppConfig.isValidExternalHttpsUrl(it) }
                    if (!hasWebsite && validSocials.isEmpty() && !AppConfig.isSupportUrlConfigured) {
                        Text(
                            stringResource(R.string.creator_links_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = AMessageTheme.semantic.mutedText
                        )
                    } else {
                        if (hasWebsite) {
                            OutlinedButton(
                                onClick = { safeOpenExternal(context, AppConfig.CREATOR_WEBSITE_URL) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(AMessageSpacing.minTouch)
                            ) {
                                Text(stringResource(R.string.creator_website))
                                Spacer(modifier = Modifier.size(6.dp))
                                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                        validSocials.forEach { (label, url) ->
                            OutlinedButton(
                                onClick = { safeOpenExternal(context, url) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(AMessageSpacing.minTouch)
                            ) {
                                Text(label)
                                Spacer(modifier = Modifier.size(6.dp))
                                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BuyMeACoffeeDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val hasValidUrl = AppConfig.isSupportUrlConfigured

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Coffee,
                contentDescription = null,
                tint = AMessageTheme.semantic.cherryAccent,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                stringResource(
                    if (hasValidUrl) R.string.settings_buy_coffee
                    else R.string.support_coming_soon_title
                )
            )
        },
        text = {
            Text(
                stringResource(
                    if (hasValidUrl) R.string.settings_buy_coffee_subtitle
                    else R.string.support_coming_soon_body
                ),
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            if (hasValidUrl) {
                Button(onClick = {
                    safeOpenExternal(context, AppConfig.SUPPORT_URL)
                    onDismiss()
                }) {
                    Text(stringResource(R.string.support_open_external))
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_close))
                }
            }
        },
        dismissButton = {
            if (hasValidUrl) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutAppScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                title = { Text(stringResource(R.string.settings_about_app)) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(AMessageSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AMessageSpacing.lg)
        ) {
            EditorialCard {
                Column(modifier = Modifier.padding(AMessageSpacing.lg), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Info, contentDescription = null, tint = AMessageTheme.semantic.cherryAccent)
                    Text(AppConfig.APP_NAME, style = MaterialTheme.typography.headlineMedium)
                    Text(
                        stringResource(R.string.about_version, AppConfig.VERSION_NAME, AppConfig.VERSION_CODE),
                        style = MaterialTheme.typography.labelLarge,
                        color = AMessageTheme.semantic.mutedText
                    )
                    Text(stringResource(R.string.app_tagline), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.about_local_first),
                        style = MaterialTheme.typography.bodySmall,
                        color = AMessageTheme.semantic.mutedText
                    )
                }
            }

            EditorialCard {
                Column(modifier = Modifier.padding(AMessageSpacing.lg), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (AppConfig.isValidExternalHttpsUrl(AppConfig.PRIVACY_POLICY_URL)) {
                        OutlinedButton(onClick = { safeOpenExternal(context, AppConfig.PRIVACY_POLICY_URL) }) {
                            Text("Privacy Policy")
                        }
                    } else {
                        Text(
                            stringResource(R.string.about_privacy_unconfigured),
                            style = MaterialTheme.typography.bodySmall,
                            color = AMessageTheme.semantic.mutedText
                        )
                    }
                    Text(
                        "Key open-source libraries: AndroidX Jetpack Compose, Room, DataStore, Hilt, WorkManager, SQLCipher for Android, Kotlin Coroutines & Serialization.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AMessageTheme.semantic.mutedText
                    )
                }
            }
        }
    }
}

private fun safeOpenExternal(context: Context, url: String) {
    if (!AppConfig.isValidExternalHttpsUrl(url)) return
    runCatching {
        CustomTabsIntent.Builder().build().launchUrl(context, Uri.parse(url))
    }.onFailure {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
