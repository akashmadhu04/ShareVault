package com.sharevault.app.data.backup

import com.sharevault.app.data.model.VaultBackupPayload
import kotlinx.serialization.json.Json

object BackupSerializer {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(payload: VaultBackupPayload): String = json.encodeToString(VaultBackupPayload.serializer(), payload)

    fun decode(raw: String): VaultBackupPayload = json.decodeFromString(VaultBackupPayload.serializer(), raw)
}
