package com.sargaverse.corecontrol.presentation.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sargaverse.corecontrol.domain.model.AppUpdate
import com.sargaverse.corecontrol.presentation.theme.CyberPrimary

/**
 * Dashboard banner shown when a newer GitHub release is available.
 *
 * Download opens the release APK in the browser; installation stays manual
 * so the user always sees what is being installed.
 */
@Composable
fun UpdateBanner(
    update: AppUpdate,
    currentVersion: String,
    onDownload: () -> Unit,
    onLater: () -> Unit,
    onSkipVersion: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showChangelog by remember(update.version) { mutableStateOf(false) }
    val changelog = remember(update.releaseNotes) { cleanReleaseNotes(update.releaseNotes) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CyberPrimary.copy(alpha = 0.10f),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .border(1.dp, CyberPrimary.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.SystemUpdate,
                    contentDescription = null,
                    tint = CyberPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Update available: v${update.version}",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "You are on v$currentVersion. Download the new APK from GitHub Releases.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (changelog.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                TextButton(
                    onClick = { showChangelog = !showChangelog },
                    modifier = Modifier.align(Alignment.Start)
                ) {
                    Text(if (showChangelog) "Hide changelog" else "What's new")
                    Icon(
                        imageVector = if (showChangelog) {
                            Icons.Default.ExpandLess
                        } else {
                            Icons.Default.ExpandMore
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (showChangelog) {
                    Text(
                        text = changelog,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onSkipVersion) {
                    Text("Skip this version")
                }
                TextButton(onClick = onLater) {
                    Text("Later")
                }
                Spacer(modifier = Modifier.width(4.dp))
                Button(
                    onClick = onDownload,
                    colors = ButtonDefaults.buttonColors(containerColor = CyberPrimary)
                ) {
                    Text("Download")
                }
            }
        }
    }
}

/**
 * Turns GitHub release-notes Markdown into readable plain text for the
 * banner: heading/bold/code markers and link syntax are stripped, list
 * bullets are kept, and very long notes are truncated.
 */
internal fun cleanReleaseNotes(markdown: String): String {
    val cleaned = markdown.lineSequence()
        .map { line ->
            line.trim()
                .replace(Regex("^#{1,6}\\s+"), "")
                .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
                .replace(Regex("\\[(.+?)]\\((.+?)\\)"), "$1")
                .replace("`", "")
        }
        .joinToString("\n")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
    return if (cleaned.length > MAX_CHANGELOG_CHARS) {
        cleaned.take(MAX_CHANGELOG_CHARS).trimEnd() + "\n..."
    } else {
        cleaned
    }
}

private const val MAX_CHANGELOG_CHARS = 2000
