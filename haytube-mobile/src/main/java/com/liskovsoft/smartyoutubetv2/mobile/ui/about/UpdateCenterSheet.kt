package com.liskovsoft.smartyoutubetv2.mobile.ui.about
import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.liskovsoft.smartyoutubetv2.mobile.BuildConfig
import com.liskovsoft.smartyoutubetv2.mobile.R
import com.liskovsoft.smartyoutubetv2.mobile.update.UpdateChecker
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateCenterSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf(context.getString(R.string.mobile_update_center_ready)) }
    var checking by remember { mutableStateOf(false) }
    var releaseNotes by remember { mutableStateOf("") }
    var installAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Icon(Icons.Outlined.SystemUpdate, null, Modifier.padding(16.dp).size(34.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Column {
                    Text(stringResource(R.string.update_center_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.mobile_update_center_desc), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.update_center_current_version), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("HayTube ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                        Text(status, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Text(stringResource(R.string.update_center_details), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = {
                val activity = context as? Activity ?: return@Button
                checking = true
                status = context.getString(R.string.mobile_update_checking)
                installAction = null
                releaseNotes = ""
                UpdateChecker.check(activity, manual = true) { result, notes, install ->
                    status = result
                    releaseNotes = notes
                    installAction = install
                    checking = false
                }
            }, enabled = !checking, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.SystemUpdate, null)
                Text(stringResource(R.string.update_center_check_now), Modifier.padding(start = 8.dp))
            }
            if (releaseNotes.isNotBlank()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.update_center_last_changes), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(releaseNotes, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            installAction?.let { install ->
                Button(onClick = { install() }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.mobile_update_install))
                }
            }
            OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.mobile_close)) }
        }
    }
}
