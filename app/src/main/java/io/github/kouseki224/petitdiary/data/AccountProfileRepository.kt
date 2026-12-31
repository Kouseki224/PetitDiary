package io.github.kouseki224.petitdiary.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class AccountDisplay(
    val hash: String,
    val name: String,
    val initial: String,
    val uid: String,
    val aliasOrNick: String,
    val isDefault: Boolean,
)

// 本机账号档案：salt / UID 哈希只存本机不上传；哈希作为 sessions/events 的分档键，
// 完整 UID 与昵称仅保存在应用私有 SharedPreferences 中，用于界面展示。
class AccountProfileRepository private constructor(context: Context) {
    private val sp = context.getSharedPreferences("petitdiary-accounts", Context.MODE_PRIVATE)

    private val initialKnown: List<String> = loadKnown()
    private val _activeAccount = MutableStateFlow(
        run {
            val stored = AccountUidReader.sanitizeAccountHash(sp.getString(KEY_ACTIVE, AccountUidReader.DEFAULT_ACCOUNT))
            if (stored == AccountUidReader.DEFAULT_ACCOUNT && initialKnown.isNotEmpty()) initialKnown.first() else stored
        },
    )
    val activeAccount: String get() = _activeAccount.value
    val activeAccountFlow: StateFlow<String> = _activeAccount

    private val _knownAccounts = MutableStateFlow(initialKnown)
    val knownAccountsFlow: StateFlow<List<String>> = _knownAccounts

    private val _profileVersion = MutableStateFlow(0)
    val profileVersionFlow: StateFlow<Int> = _profileVersion

    private val salt: String
        get() {
            val existing = sp.getString(KEY_SALT, "") ?: ""
            if (existing.isNotEmpty()) return existing
            val generated = AccountUidReader.generateSalt()
            sp.edit().putString(KEY_SALT, generated).apply()
            return generated
        }

    private fun bumpProfile() {
        _profileVersion.value = _profileVersion.value + 1
    }

    private fun loadKnown(): List<String> =
        (sp.getStringSet(KEY_KNOWN, emptySet()) ?: emptySet())
            .map { AccountUidReader.sanitizeAccountHash(it) }
            .filter { it != AccountUidReader.DEFAULT_ACCOUNT }
            .distinct()
            .sorted()

    fun hashOf(uid: String): String = AccountUidReader.hashUid(uid, salt)

    fun profileHashForUid(uid: String): String? {
        val clean = uid.trim()
        if (!AccountUidReader.isValidUid(clean)) return null
        val hash = hashOf(clean)
        return hash.takeIf { _knownAccounts.value.contains(it) }
    }

    fun setActive(accountHash: String) {
        val safe = AccountUidReader.sanitizeAccountHash(accountHash)
        if (safe != AccountUidReader.DEFAULT_ACCOUNT) remember(safe)
        sp.edit().putString(KEY_ACTIVE, safe).apply()
        _activeAccount.value = safe
    }

    fun remember(accountHash: String): String {
        val safe = AccountUidReader.sanitizeAccountHash(accountHash)
        if (safe == AccountUidReader.DEFAULT_ACCOUNT) return safe
        val set = (sp.getStringSet(KEY_KNOWN, emptySet()) ?: emptySet()).toMutableSet()
        if (set.add(safe)) {
            sp.edit().putStringSet(KEY_KNOWN, set).apply()
            _knownAccounts.value = loadKnown()
        }
        return safe
    }

    fun aliasOf(accountHash: String): String =
        sp.getString(KEY_ALIAS_PREFIX + AccountUidReader.sanitizeAccountHash(accountHash), "") ?: ""

    fun setAlias(accountHash: String, alias: String) {
        val safe = AccountUidReader.sanitizeAccountHash(accountHash)
        sp.edit().putString(KEY_ALIAS_PREFIX + safe, alias.trim().take(16)).apply()
        _knownAccounts.value = loadKnown()
        bumpProfile()
    }

    fun uidOf(accountHash: String): String =
        sp.getString(KEY_UID_PREFIX + AccountUidReader.sanitizeAccountHash(accountHash), "") ?: ""

    fun knownUids(): Set<String> =
        _knownAccounts.value.mapNotNull { hash ->
            uidOf(hash).takeIf { AccountUidReader.isValidUid(it) }
        }.toSet()

    fun setUid(accountHash: String, uid: String) {
        val safe = AccountUidReader.sanitizeAccountHash(accountHash)
        val clean = uid.trim()
        if (safe == AccountUidReader.DEFAULT_ACCOUNT || !AccountUidReader.isValidUid(clean)) return
        if (uidOf(safe) == clean) return
        sp.edit().putString(KEY_UID_PREFIX + safe, clean).apply()
        bumpProfile()
    }

    fun autoNicknameOf(accountHash: String): String =
        sp.getString(KEY_AUTO_NICK_PREFIX + AccountUidReader.sanitizeAccountHash(accountHash), "") ?: ""

    fun removeProfile(accountHash: String): String? {
        val safe = AccountUidReader.sanitizeAccountHash(accountHash)
        if (safe == AccountUidReader.DEFAULT_ACCOUNT) return null
        val set = (sp.getStringSet(KEY_KNOWN, emptySet()) ?: emptySet()).toMutableSet()
        set.remove(safe)
        val remaining = set.map { AccountUidReader.sanitizeAccountHash(it) }
            .filter { it != AccountUidReader.DEFAULT_ACCOUNT }
            .distinct()
            .sorted()
        val nextActive = if (_activeAccount.value == safe) {
            remaining.firstOrNull() ?: AccountUidReader.DEFAULT_ACCOUNT
        } else {
            _activeAccount.value
        }
        sp.edit()
            .putStringSet(KEY_KNOWN, remaining.toSet())
            .remove(KEY_ALIAS_PREFIX + safe)
            .remove(KEY_UID_PREFIX + safe)
            .remove(KEY_AUTO_NICK_PREFIX + safe)
            .putString(KEY_ACTIVE, nextActive)
            .apply()
        _knownAccounts.value = remaining
        _activeAccount.value = nextActive
        bumpProfile()
        return nextActive
    }

    fun migrateProfile(
        oldHashRaw: String,
        newHashRaw: String,
        newUid: String,
        newAlias: String,
    ): Boolean {
        val old = AccountUidReader.sanitizeAccountHash(oldHashRaw)
        val new = AccountUidReader.sanitizeAccountHash(newHashRaw)
        if (old == AccountUidReader.DEFAULT_ACCOUNT || new == AccountUidReader.DEFAULT_ACCOUNT) return false
        if (new != old && _knownAccounts.value.contains(new)) return false
        val set = (sp.getStringSet(KEY_KNOWN, emptySet()) ?: emptySet()).toMutableSet()
        val auto = autoNicknameOf(old)
        val editor = sp.edit()
        if (new != old) {
            set.remove(old)
            editor.remove(KEY_ALIAS_PREFIX + old)
                .remove(KEY_UID_PREFIX + old)
                .remove(KEY_AUTO_NICK_PREFIX + old)
        }
        set.add(new)
        editor.putStringSet(KEY_KNOWN, set)
        if (auto.isNotBlank()) editor.putString(KEY_AUTO_NICK_PREFIX + new, auto)
        editor.putString(KEY_ALIAS_PREFIX + new, newAlias.trim().take(16))
        editor.putString(KEY_UID_PREFIX + new, newUid.trim())
        if (_activeAccount.value == old) editor.putString(KEY_ACTIVE, new)
        editor.apply()
        _knownAccounts.value = loadKnown()
        _activeAccount.value = AccountUidReader.sanitizeAccountHash(
            sp.getString(KEY_ACTIVE, AccountUidReader.DEFAULT_ACCOUNT) ?: AccountUidReader.DEFAULT_ACCOUNT,
        )
        bumpProfile()
        return true
    }

    // 玩家手动填写过档案名时不覆盖；否则记录自动读取到的昵称
    fun setAutoNicknameIfAbsent(accountHash: String, nickname: String) {
        val safe = AccountUidReader.sanitizeAccountHash(accountHash)
        val clean = nickname.trim().take(16)
        if (clean.isEmpty()) return
        if (aliasOf(safe).isNotBlank()) return
        if (autoNicknameOf(safe) == clean) return
        sp.edit().putString(KEY_AUTO_NICK_PREFIX + safe, clean).apply()
        bumpProfile()
    }

    fun clearAutoNickname(accountHash: String) {
        val safe = AccountUidReader.sanitizeAccountHash(accountHash)
        if (autoNicknameOf(safe).isEmpty()) return
        sp.edit().remove(KEY_AUTO_NICK_PREFIX + safe).apply()
        bumpProfile()
    }

    fun editableNameOf(accountHash: String): String {
        val safe = AccountUidReader.sanitizeAccountHash(accountHash)
        return aliasOf(safe).ifBlank { autoNicknameOf(safe) }
    }

    fun accountDisplay(accountHash: String): AccountDisplay {
        val safe = AccountUidReader.sanitizeAccountHash(accountHash)
        val alias = aliasOf(safe)
        val nick = alias.ifBlank { autoNicknameOf(safe) }
        val uid = uidOf(safe)
        val isDefault = safe == AccountUidReader.DEFAULT_ACCOUNT
        val name = when {
            nick.isNotBlank() -> nick
            uid.isNotBlank() -> "UID $uid"
            isDefault -> "默认档案"
            else -> "UID 待识别"
        }
        val initial = when {
            nick.isNotBlank() -> nick.trim().take(1)
            uid.isNotBlank() -> uid.takeLast(2)
            isDefault -> "默"
            else -> "档"
        }
        return AccountDisplay(safe, name, initial, uid, nick, isDefault)
    }

    fun accountDisplays(): List<AccountDisplay> {
        val known = _knownAccounts.value
        val hashes = if (known.isEmpty()) listOf(AccountUidReader.DEFAULT_ACCOUNT) else known
        return hashes.map { accountDisplay(it) }
    }

    // 首次识别到 UID 时接管默认档案：迁移玩家手动填写的名称与自动昵称，清空默认占位资料
    fun claimDefaultProfile(newHash: String, uid: String) {
        val safe = AccountUidReader.sanitizeAccountHash(newHash)
        if (safe == AccountUidReader.DEFAULT_ACCOUNT) return
        val def = AccountUidReader.DEFAULT_ACCOUNT
        val defAlias = aliasOf(def)
        val defAuto = autoNicknameOf(def)
        remember(safe)
        val editor = sp.edit()
        val cleanUid = uid.trim()
        if (AccountUidReader.isValidUid(cleanUid) && uidOf(safe).isBlank()) {
            editor.putString(KEY_UID_PREFIX + safe, cleanUid)
        }
        if (defAlias.isNotBlank() && aliasOf(safe).isBlank()) {
            editor.putString(KEY_ALIAS_PREFIX + safe, defAlias)
        }
        if (defAuto.isNotBlank() && autoNicknameOf(safe).isBlank()) {
            editor.putString(KEY_AUTO_NICK_PREFIX + safe, defAuto)
        }
        editor.remove(KEY_ALIAS_PREFIX + def)
            .remove(KEY_AUTO_NICK_PREFIX + def)
            .remove(KEY_UID_PREFIX + def)
        editor.apply()
        bumpProfile()
    }

    companion object {
        private const val KEY_SALT = "account_salt"
        private const val KEY_ACTIVE = "active_account"
        private const val KEY_KNOWN = "known_accounts"
        private const val KEY_ALIAS_PREFIX = "alias_"
        private const val KEY_UID_PREFIX = "uid_"
        private const val KEY_AUTO_NICK_PREFIX = "auto_nick_"
        @Volatile private var instance: AccountProfileRepository? = null
        fun get(context: Context): AccountProfileRepository = instance ?: synchronized(this) {
            instance ?: AccountProfileRepository(context).also { instance = it }
        }
    }
}
