package com.materialapps.keyboard

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Opens [url] in the phone's browser or mail app; when nothing can open it, says so instead of failing silently. */
private fun openLink(context: Context, url: String) {
    val opened = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }.isSuccess
    if (!opened) Toast.makeText(context, R.string.about_link_unavailable, Toast.LENGTH_SHORT).show()
}

/**
 * Settings › About: a compact single-page hub using stock Material 3 layout and cards.
 * External links open through an implicit ACTION_VIEW intent; when no app can open a link, a toast says so.
 */
@Composable
internal fun AboutPage(
    onOpenPrivacyPolicy: () -> Unit,
    onOpenLicences: () -> Unit,
) {
    val context = LocalContext.current
    val sourceUrl = stringResource(R.string.about_url_source)
    val orgUrl = stringResource(R.string.about_url_org)
    val coffeeUrl = stringResource(R.string.about_url_bmc)
    val sponsorsUrl = stringResource(R.string.about_url_sponsors)
    val xUrl = stringResource(R.string.about_url_x)
    val discordUrl = stringResource(R.string.about_url_discord)
    val mailUrl = stringResource(R.string.about_url_mail)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(MaterialTheme.shapes.full)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_keyboard),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(40.dp),
                )
            }
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMediumEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp),
            )
            Text(
                text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        AboutCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.about_card_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.about_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        AboutCard {
            AboutHeader(
                title = stringResource(R.string.settings_privacy),
                supporting = stringResource(R.string.about_privacy_hint),
            )
            AboutLinkRow(
                iconRes = R.drawable.ic_lock,
                title = stringResource(R.string.settings_privacy_policy),
                supporting = stringResource(R.string.privacy_policy_desc),
                external = false,
                onClick = onOpenPrivacyPolicy,
            )
            HorizontalDivider(Modifier.padding(start = 16.dp))
            AboutLinkRow(
                iconRes = R.drawable.ic_code,
                title = stringResource(R.string.source_code),
                supporting = stringResource(R.string.source_code_desc),
                external = true,
                onClick = { openLink(context, sourceUrl) },
            )
            HorizontalDivider(Modifier.padding(start = 16.dp))
            AboutLinkRow(
                iconRes = R.drawable.ic_menu_book,
                title = stringResource(R.string.about_licences),
                supporting = stringResource(R.string.about_licences_desc),
                external = false,
                onClick = onOpenLicences,
            )
        }

        AboutCard {
            AboutHeader(
                title = stringResource(R.string.support_section),
                supporting = stringResource(R.string.support_donate_intro),
            )
            AboutLinkRow(
                iconRes = R.drawable.ic_bmc,
                title = stringResource(R.string.support_coffee),
                supporting = stringResource(R.string.support_coffee_desc),
                external = true,
                onClick = { openLink(context, coffeeUrl) },
            )
            HorizontalDivider(Modifier.padding(start = 16.dp))
            AboutLinkRow(
                iconRes = R.drawable.ic_github,
                title = stringResource(R.string.support_sponsor),
                supporting = stringResource(R.string.support_sponsor_desc),
                external = true,
                onClick = { openLink(context, sponsorsUrl) },
            )
            HorizontalDivider(Modifier.padding(start = 16.dp))
            AboutLinkRow(
                iconRes = R.drawable.ic_star,
                title = stringResource(R.string.support_more_ways),
                supporting = stringResource(R.string.support_more_ways_desc),
                external = true,
                onClick = { openLink(context, sourceUrl) },
            )
        }

        val moreShape = MaterialTheme.shapes.extraLarge
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(moreShape)
                .clickable(role = Role.Button) { openLink(context, orgUrl) },
            shape = moreShape,
            color = keyboardCardColor(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.more_apps_section),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.ic_material_apps),
                        contentDescription = null,
                        modifier = Modifier.size(48.dp).clip(MaterialTheme.shapes.medium),
                    )
                    Column(
                        modifier = Modifier.weight(1f).padding(start = 12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.more_apps_org),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.more_apps_row_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        painter = painterResource(R.drawable.ic_open_in_new),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        AboutCard {
            AboutHeader(title = stringResource(R.string.contact_section))
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ContactItem(R.drawable.ic_github, stringResource(R.string.contact_github)) {
                    openLink(context, sourceUrl)
                }
                ContactItem(R.drawable.ic_x, stringResource(R.string.contact_x)) {
                    openLink(context, xUrl)
                }
                ContactItem(R.drawable.ic_discord, stringResource(R.string.contact_discord)) {
                    openLink(context, discordUrl)
                }
                ContactItem(R.drawable.ic_mail, stringResource(R.string.contact_mail)) {
                    openLink(context, mailUrl)
                }
            }
        }

        Text(
            text = stringResource(R.string.license_copyright),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )
    }
}

@Composable
private fun AboutCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = keyboardCardColor(),
    ) {
        Column(Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun AboutHeader(title: String, supporting: String? = null) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (supporting != null) {
            Text(
                text = supporting,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AboutLinkRow(
    @DrawableRes iconRes: Int,
    title: String,
    supporting: String,
    external: Boolean,
    onClick: () -> Unit,
) {
    ListItem(
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
        leadingContent = {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        headlineContent = { Text(title) },
        supportingContent = { Text(supporting) },
        trailingContent = {
            Icon(
                painter = painterResource(
                    if (external) R.drawable.ic_open_in_new else R.drawable.ic_chevron_right,
                ),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = if (external) Modifier.size(20.dp) else Modifier,
            )
        },
    )
}

@Composable
private fun RowScope.ContactItem(
    @DrawableRes iconRes: Int,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(MaterialTheme.shapes.full)
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp).clearAndSetSemantics {},
        )
    }
}
