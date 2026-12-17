package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CountryCatalog
import com.example.model.CountryNode

@Composable
fun CountryConfigureDialog(
    country: CountryNode,
    onDismiss: () -> Unit,
    onImportConfFile: (CountryNode) -> Unit,
    onPasteConf: (CountryNode) -> Unit,
    onManualEntry: (CountryNode) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("${country.flagEmoji} ${country.name}")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Attach a WireGuard (.conf) server located in ${country.name} (${country.city}) to switch your real device IP to ${country.code}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = { onImportConfFile(country) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_file_open),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Import .conf for ${country.code}")
                }
                OutlinedButton(
                    onClick = { onPasteConf(country) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_paste),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Paste WireGuard Config")
                }
                OutlinedButton(
                    onClick = { onManualEntry(country) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_key),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Enter Server Keys Manually")
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasteConfigDialog(
    initialCountry: CountryNode? = null,
    onDismiss: () -> Unit,
    onConfirm: (rawText: String, name: String, countryCode: String, countryName: String) -> Unit
) {
    var selectedCountry by remember(initialCountry) {
        mutableStateOf(initialCountry?.takeIf { !it.isAutoWarp })
    }
    var countryMenuExpanded by remember { mutableStateOf(false) }
    var name by remember(initialCountry) {
        mutableStateOf(
            if (initialCountry != null && !initialCountry.isAutoWarp) {
                "${initialCountry.name} (${initialCountry.city})"
            } else ""
        )
    }
    var rawText by remember { mutableStateOf("") }

    val selectableCountries = remember {
        CountryCatalog.ALL_COUNTRIES.filterNot { it.isAutoWarp }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Paste WireGuard Config") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ExposedDropdownMenuBox(
                    expanded = countryMenuExpanded,
                    onExpandedChange = { countryMenuExpanded = !countryMenuExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedCountry?.let { "${it.flagEmoji} ${it.name}" } ?: "Auto-detect country",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Country Route") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = countryMenuExpanded)
                        },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = countryMenuExpanded,
                        onDismissRequest = { countryMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Auto-detect from name / endpoint") },
                            onClick = {
                                selectedCountry = null
                                countryMenuExpanded = false
                            }
                        )
                        selectableCountries.forEach { country ->
                            DropdownMenuItem(
                                text = { Text("${country.flagEmoji} ${country.name}") },
                                onClick = {
                                    selectedCountry = country
                                    if (name.isBlank()) {
                                        name = "${country.name} (${country.city})"
                                    }
                                    countryMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Profile Name") },
                    placeholder = { Text("e.g. Germany Frankfurt") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    label = { Text("[Interface] / [Peer] .conf text") },
                    placeholder = { Text("[Interface]\nPrivateKey = ...\nAddress = ...\n\n[Peer]\nPublicKey = ...\nEndpoint = ...") },
                    minLines = 5,
                    maxLines = 9,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        rawText,
                        name,
                        selectedCountry?.code.orEmpty(),
                        selectedCountry?.name.orEmpty()
                    )
                },
                enabled = rawText.isNotBlank()
            ) {
                Text("Import")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualProfileDialog(
    initialCountry: CountryNode? = null,
    onGenerateKeyPair: () -> Pair<String, String>,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        privateKey: String,
        addresses: String,
        dns: String,
        mtu: Int,
        peerPublicKey: String,
        presharedKey: String,
        endpoint: String,
        allowedIps: String,
        keepalive: Int,
        countryCode: String,
        countryName: String
    ) -> Unit
) {
    var selectedCountry by remember(initialCountry) {
        mutableStateOf(initialCountry?.takeIf { !it.isAutoWarp })
    }
    var countryMenuExpanded by remember { mutableStateOf(false) }
    var name by remember(initialCountry) {
        mutableStateOf(
            if (initialCountry != null && !initialCountry.isAutoWarp) {
                "${initialCountry.name} (${initialCountry.city})"
            } else ""
        )
    }
    var privateKey by remember { mutableStateOf("") }
    var publicKeyPreview by remember { mutableStateOf("") }
    var addresses by remember { mutableStateOf("10.0.0.2/32") }
    var dns by remember { mutableStateOf("1.1.1.1, 1.0.0.1") }
    var mtu by remember { mutableStateOf("1280") }
    var peerPublicKey by remember { mutableStateOf("") }
    var presharedKey by remember { mutableStateOf("") }
    var endpoint by remember { mutableStateOf("") }
    var allowedIps by remember { mutableStateOf("0.0.0.0/0, ::/0") }
    var keepalive by remember { mutableStateOf("25") }

    val selectableCountries = remember {
        CountryCatalog.ALL_COUNTRIES.filterNot { it.isAutoWarp }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add WireGuard Server") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = countryMenuExpanded,
                    onExpandedChange = { countryMenuExpanded = !countryMenuExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedCountry?.let { "${it.flagEmoji} ${it.name}" } ?: "Auto-detect country",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Country") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = countryMenuExpanded)
                        },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = countryMenuExpanded,
                        onDismissRequest = { countryMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Auto-detect from name / endpoint") },
                            onClick = {
                                selectedCountry = null
                                countryMenuExpanded = false
                            }
                        )
                        selectableCountries.forEach { country ->
                            DropdownMenuItem(
                                text = { Text("${country.flagEmoji} ${country.name}") },
                                onClick = {
                                    selectedCountry = country
                                    if (name.isBlank()) {
                                        name = "${country.name} (${country.city})"
                                    }
                                    countryMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Server Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = privateKey,
                    onValueChange = { privateKey = it },
                    label = { Text("Interface PrivateKey (Base64)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        val (priv, pub) = onGenerateKeyPair()
                        privateKey = priv
                        publicKeyPreview = pub
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Generate New KeyPair")
                }
                if (publicKeyPreview.isNotBlank()) {
                    Text(
                        text = "PublicKey: $publicKeyPreview",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedTextField(
                    value = addresses,
                    onValueChange = { addresses = it },
                    label = { Text("Interface Address (CIDR)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = peerPublicKey,
                    onValueChange = { peerPublicKey = it },
                    label = { Text("Peer PublicKey (Base64)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = endpoint,
                    onValueChange = { endpoint = it },
                    label = { Text("Peer Endpoint (host:port)") },
                    placeholder = { Text("203.0.113.10:51820") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = allowedIps,
                    onValueChange = { allowedIps = it },
                    label = { Text("AllowedIPs") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dns,
                    onValueChange = { dns = it },
                    label = { Text("DNS Servers") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = mtu,
                        onValueChange = { mtu = it.filter { ch -> ch.isDigit() } },
                        label = { Text("MTU") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = keepalive,
                        onValueChange = { keepalive = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Keepalive") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = presharedKey,
                    onValueChange = { presharedKey = it },
                    label = { Text("PresharedKey (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        name,
                        privateKey,
                        addresses,
                        dns,
                        mtu.toIntOrNull() ?: 1280,
                        peerPublicKey,
                        presharedKey,
                        endpoint,
                        allowedIps,
                        keepalive.toIntOrNull() ?: 25,
                        selectedCountry?.code.orEmpty(),
                        selectedCountry?.name.orEmpty()
                    )
                },
                enabled = privateKey.isNotBlank() && peerPublicKey.isNotBlank() && endpoint.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
