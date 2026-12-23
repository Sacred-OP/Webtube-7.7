package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AccountCenterState
import com.example.model.AccountProfile

@Composable
fun AccountCenterDialog(
    accountCenterState: AccountCenterState,
    onAddAccountAndSignIn: (String) -> Unit,
    onSwitchAccount: (String) -> Unit,
    onRenameAccount: (String, String) -> Unit,
    onRemoveAccount: (String) -> Unit,
    onEnterGuestMode: () -> Unit,
    onExitGuestMode: () -> Unit,
    onOpenGoogleSignIn: () -> Unit,
    onOpenGoogleAccountChooser: () -> Unit,
    onDismiss: () -> Unit
) {
    var showAddInput by remember { mutableStateOf(false) }
    var newAccountLabel by remember { mutableStateOf("") }
    var renamingAccountId by remember { mutableStateOf<String?>(null) }
    var renameInput by remember { mutableStateOf("") }

    val submitNewAccount = {
        onAddAccountAndSignIn(newAccountLabel)
        newAccountLabel = ""
        showAddInput = false
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .widthIn(max = 420.dp)
            .testTag("account_center_dialog"),
        title = {
            Text(
                text = stringResource(R.string.account_center_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // Saved Accounts (minimal single-line rows)
                if (accountCenterState.accounts.isEmpty()) {
                    Text(
                        text = "No saved accounts",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                    )
                } else {
                    accountCenterState.accounts.forEach { account ->
                        val isActive = !accountCenterState.isGuestMode &&
                            account.id == accountCenterState.activeAccountId
                        val isRenaming = renamingAccountId == account.id

                        MinimalAccountRow(
                            account = account,
                            isActive = isActive,
                            isRenaming = isRenaming,
                            renameValue = renameInput,
                            onRenameValueChange = { renameInput = it },
                            onStartRename = {
                                renamingAccountId = account.id
                                renameInput = account.label
                            },
                            onConfirmRename = {
                                onRenameAccount(account.id, renameInput)
                                renamingAccountId = null
                            },
                            onCancelRename = { renamingAccountId = null },
                            onSwitch = { onSwitchAccount(account.id) },
                            onRemove = {
                                if (renamingAccountId == account.id) renamingAccountId = null
                                onRemoveAccount(account.id)
                            },
                            onSignIn = {
                                onDismiss()
                                onOpenGoogleSignIn()
                            },
                            onOpenChooser = {
                                onDismiss()
                                onOpenGoogleAccountChooser()
                            }
                        )
                    }
                }

                // Minimal Guest Mode Row (ephemeral, never saved to app data)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (accountCenterState.isGuestMode) {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            if (accountCenterState.isGuestMode) onExitGuestMode() else onEnterGuestMode()
                        }
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("account_center_guest_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(32.dp)
                                .background(
                                    color = if (accountCenterState.isGuestMode) {
                                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    shape = CircleShape
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PersonOff,
                                contentDescription = stringResource(R.string.account_center_guest_mode),
                                tint = if (accountCenterState.isGuestMode) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.account_center_guest_mode),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (accountCenterState.isGuestMode) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (accountCenterState.isGuestMode) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = if (accountCenterState.isGuestMode) {
                                    "Not saved • Tap to exit"
                                } else {
                                    "Not saved"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (accountCenterState.isGuestMode) {
                                    MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        if (accountCenterState.isGuestMode) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "Guest Mode active",
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 6.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                )

                // Collapsible Add Account Row
                if (!showAddInput) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showAddInput = true }
                            .defaultMinSize(minHeight = 48.dp)
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("account_center_add_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(32.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                    shape = CircleShape
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = stringResource(R.string.account_center_add_account),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.account_center_add_account),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                AnimatedVisibility(visible = showAddInput) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                    ) {
                        OutlinedTextField(
                            value = newAccountLabel,
                            onValueChange = { newAccountLabel = it.take(32) },
                            placeholder = { Text("Account name (optional)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submitNewAccount() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("account_center_name_input")
                        )
                        Row(
                            horizontalArrangement = Arrangement.End,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            TextButton(
                                onClick = {
                                    showAddInput = false
                                    newAccountLabel = ""
                                },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text("Cancel")
                            }
                            TextButton(
                                onClick = submitNewAccount,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("account_center_add_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.account_center_sign_in),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("account_center_close_button")
            ) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun MinimalAccountRow(
    account: AccountProfile,
    isActive: Boolean,
    isRenaming: Boolean,
    renameValue: String,
    onRenameValueChange: (String) -> Unit,
    onStartRename: () -> Unit,
    onConfirmRename: () -> Unit,
    onCancelRename: () -> Unit,
    onSwitch: () -> Unit,
    onRemove: () -> Unit,
    onSignIn: () -> Unit,
    onOpenChooser: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("account_item_${account.id}")
    ) {
        if (isRenaming) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                OutlinedTextField(
                    value = renameValue,
                    onValueChange = { onRenameValueChange(it.take(32)) },
                    singleLine = true,
                    placeholder = { Text("Account name") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onConfirmRename() }),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(
                        onClick = onCancelRename,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Cancel")
                    }
                    TextButton(
                        onClick = onConfirmRename,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Save", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isActive) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surface
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = !isActive) { onSwitch() }
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("account_switch_${account.id}")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(32.dp)
                            .background(
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                shape = CircleShape
                            )
                    ) {
                        Text(
                            text = account.label.firstOrNull()?.uppercaseChar()?.toString() ?: "A",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isActive) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = account.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isActive && !account.hasSavedSession) {
                            Text(
                                text = "Not signed in",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (isActive) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Active account",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                    }

                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.testTag("account_menu_${account.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "Options for ${account.label}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            if (isActive) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.account_center_sign_in)) },
                                    leadingIcon = {
                                        Icon(Icons.Filled.Login, contentDescription = null)
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onSignIn()
                                    },
                                    modifier = Modifier.testTag("account_center_sign_in_button")
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.account_center_switch_google)) },
                                    leadingIcon = {
                                        Icon(Icons.Filled.SwapHoriz, contentDescription = null)
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenChooser()
                                    },
                                    modifier = Modifier.testTag("account_center_switch_google_button")
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Rename") },
                                leadingIcon = {
                                    Icon(Icons.Filled.Edit, contentDescription = null)
                                },
                                onClick = {
                                    menuExpanded = false
                                    onStartRename()
                                },
                                modifier = Modifier.testTag("account_rename_${account.id}")
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Remove",
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onRemove()
                                },
                                modifier = Modifier.testTag("account_delete_${account.id}")
                            )
                        }
                    }
                }
            }
        }
    }
}
