package com.example.model

/**
 * Represents a locally stored WEBTUBE browser account profile (excluding Guest Mode).
 * Cookie snapshots for saved profiles live in private app user data (`MODE_PRIVATE`).
 */
data class AccountProfile(
    val id: String,
    val label: String,
    val createdAtMs: Long,
    val lastUsedAtMs: Long,
    val hasSavedSession: Boolean = false
)

/**
 * Current state of the Account Center displayed on the Home screen and inside the dialog.
 */
data class AccountCenterState(
    val accounts: List<AccountProfile> = emptyList(),
    val activeAccountId: String? = null,
    val isGuestMode: Boolean = false
) {
    val activeAccount: AccountProfile?
        get() = if (isGuestMode) null else accounts.firstOrNull { it.id == activeAccountId }

    val activeBadgeLabel: String
        get() = when {
            isGuestMode -> "Guest"
            activeAccount != null -> activeAccount!!.label
            accounts.isEmpty() -> "No account"
            else -> "Select"
        }
}
