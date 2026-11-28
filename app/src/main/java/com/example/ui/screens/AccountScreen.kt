package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.BrokerProfile
import com.example.data.model.BrokerType
import com.example.ui.theme.MonoStyles
import com.example.ui.theme.TitanTheme
import com.example.ui.viewmodel.EngineRuntimeState
import com.example.ui.viewmodel.UiState

@Composable
fun AccountScreen(
    userEmail: String,
    engine: EngineRuntimeState,
    profilesUiState: UiState<List<BrokerProfile>>,
    onSaveAndTestBroker: (
        existingId: String,
        label: String,
        brokerType: BrokerType,
        endpointOrRegion: String,
        accountIdentifier: String,
        serverName: String,
        currency: String,
        paperMode: Boolean,
        apiToken: String,
        apiSecret: String,
        activateNow: Boolean
    ) -> Unit,
    onActivateBroker: (BrokerProfile) -> Unit,
    onDeleteBroker: (BrokerProfile) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TitanTheme.colors
    var editingProfile by remember { mutableStateOf<BrokerProfile?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Trader Identity & Sign Out Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(18.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AUTHENTICATED TRADER",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.goldSoft
                        )
                        Text(
                            text = userEmail.ifBlank { "Google Account" },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Sign out",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Sign Out")
                    }
                }
            }

            // Hardware API Vault Security Banner
            Surface(
                color = colors.profitContainer.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, colors.profit.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Encrypted Keystore Vault",
                        tint = colors.profit
                    )
                    Column {
                        Text(
                            text = "Secure Broker & MT5 API Vault",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.profit
                        )
                        Text(
                            text = "API keys and tokens are encrypted on-device with Android Keystore AES-256-GCM and never stored in cloud documents.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Connect Broker CTA
            Button(
                onClick = {
                    editingProfile = null
                    showAddDialog = true
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.gold,
                    contentColor = colors.surfaceDeep
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("add_broker_button")
            ) {
                Icon(imageVector = Icons.Filled.Add, contentDescription = null)
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = "Connect MT5 / Broker API Key",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (engine.testingConnection) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = colors.gold, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.size(10.dp))
                    Text("Verifying broker API connection…", style = MaterialTheme.typography.bodySmall)
                }
            }

            // Saved Broker Profiles
            Text(
                text = "CONNECTED INTERFACES",
                style = MaterialTheme.typography.labelMedium,
                color = colors.textMuted
            )

            when (profilesUiState) {
                UiState.Loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colors.gold)
                }
                is UiState.Error -> Text(
                    text = profilesUiState.message,
                    color = colors.loss,
                    style = MaterialTheme.typography.bodyMedium
                )
                is UiState.Success -> {
                    profilesUiState.data.forEach { profile ->
                        BrokerProfileCard(
                            profile = profile,
                            maskedToken = engine.maskedTokenByProfile[profile.id] ?: "Not configured",
                            onActivate = { onActivateBroker(profile) },
                            onEdit = {
                                editingProfile = profile
                                showAddDialog = true
                            },
                            onDelete = { onDeleteBroker(profile) }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        BrokerApiDialog(
            initial = editingProfile,
            onDismiss = { showAddDialog = false },
            onSaveAndVerify = { label, type, endpoint, accountId, server, currency, paper, token, secret, activate ->
                onSaveAndTestBroker(
                    editingProfile?.id.orEmpty(),
                    label,
                    type,
                    endpoint,
                    accountId,
                    server,
                    currency,
                    paper,
                    token,
                    secret,
                    activate
                )
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun BrokerProfileCard(
    profile: BrokerProfile,
    maskedToken: String,
    onActivate: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = TitanTheme.colors
    val borderColor = if (profile.active) colors.gold else colors.cardBorder

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .clickable { onActivate() }
            .testTag("broker_card_${profile.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (profile.active) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Active",
                                tint = colors.profit,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = profile.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = profile.parsedBrokerType.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.goldSoft
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (profile.paperMode) colors.goldContainer else colors.profitContainer
                ) {
                    Text(
                        text = if (profile.paperMode) "DEMO / PAPER" else "LIVE",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (profile.paperMode) colors.gold else colors.profit,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Account: ${profile.accountIdentifier}",
                        style = MonoStyles.TicketValue,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Key,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Key: $maskedToken",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                }
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.testTag("edit_broker_${profile.id}")) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit API Key",
                            tint = colors.goldSoft
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_broker_${profile.id}")) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Delete Broker",
                            tint = colors.loss
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BrokerApiDialog(
    initial: BrokerProfile?,
    onDismiss: () -> Unit,
    onSaveAndVerify: (
        label: String,
        type: BrokerType,
        endpoint: String,
        accountId: String,
        server: String,
        currency: String,
        paper: Boolean,
        token: String,
        secret: String,
        activate: Boolean
    ) -> Unit
) {
    var selectedType by remember { mutableStateOf(initial?.parsedBrokerType ?: BrokerType.MT5_METAAPI) }
    var label by remember { mutableStateOf(initial?.label ?: "MT5 Live Account") }
    var endpoint by remember { mutableStateOf(initial?.endpointOrRegion ?: selectedType.defaultEndpoint) }
    var accountId by remember { mutableStateOf(initial?.accountIdentifier ?: "") }
    var server by remember { mutableStateOf(initial?.serverName ?: "ICMarketsSC-Live02") }
    var currency by remember { mutableStateOf(initial?.currency ?: "USD") }
    var paperMode by remember { mutableStateOf(initial?.paperMode ?: false) }
    var apiToken by remember { mutableStateOf("") }
    var apiSecret by remember { mutableStateOf("") }
    var showToken by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = if (initial == null) "Connect Broker / MT5 API" else "Update Broker API Keys",
                color = TitanTheme.colors.gold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Select Interface",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BrokerType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = {
                                selectedType = type
                                if (initial == null) {
                                    endpoint = type.defaultEndpoint
                                    paperMode = type == BrokerType.PAPER_SANDBOX
                                    label = when (type) {
                                        BrokerType.MT5_METAAPI -> "MT5 Live Account"
                                        BrokerType.OANDA -> "OANDA v20 Forex"
                                        BrokerType.BINANCE -> "Binance Spot API"
                                        BrokerType.CUSTOM_REST -> "Custom MT5 Bridge"
                                        BrokerType.PAPER_SANDBOX -> "Titan Paper Sandbox"
                                    }
                                    if (type == BrokerType.PAPER_SANDBOX && accountId.isBlank()) {
                                        accountId = "PAPER-001"
                                    }
                                }
                            },
                            label = { Text(type.name) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TitanTheme.colors.goldContainer,
                                selectedLabelColor = TitanTheme.colors.gold
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Account Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = endpoint,
                    onValueChange = { endpoint = it },
                    label = {
                        Text(
                            if (selectedType == BrokerType.MT5_METAAPI) "MetaApi Region (e.g. new-york, london)"
                            else "API Base URL"
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = accountId,
                    onValueChange = { accountId = it },
                    label = { Text("Account ID / MetaApi UUID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (selectedType != BrokerType.PAPER_SANDBOX) {
                    OutlinedTextField(
                        value = apiToken,
                        onValueChange = { apiToken = it },
                        label = { Text(if (initial == null) "API Token / Key" else "New API Token (leave blank to keep)") },
                        singleLine = true,
                        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showToken = !showToken }) {
                                Icon(
                                    imageVector = if (showToken) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = "Toggle token visibility"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (selectedType.requiresSecret) {
                    OutlinedTextField(
                        value = apiSecret,
                        onValueChange = { apiSecret = it },
                        label = { Text("API Secret (AES-256 Encrypted)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = server,
                    onValueChange = { server = it },
                    label = { Text("Broker Server Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Demo / Paper Mode", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = paperMode, onCheckedChange = { paperMode = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveAndVerify(
                        label.ifBlank { selectedType.label },
                        selectedType,
                        endpoint.ifBlank { selectedType.defaultEndpoint },
                        accountId.ifBlank { "ACCOUNT-01" },
                        server,
                        currency,
                        paperMode,
                        apiToken,
                        apiSecret,
                        true
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = TitanTheme.colors.gold,
                    contentColor = TitanTheme.colors.surfaceDeep
                ),
                modifier = Modifier.testTag("confirm_save_broker_button")
            ) {
                Text("Save & Verify")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
