package com.yuy.ssh.ui.connections

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yuy.ssh.data.crypto.SecretsStore
import com.yuy.ssh.data.entity.AuthIdentityEntity
import com.yuy.ssh.data.entity.AuthType
import com.yuy.ssh.data.entity.GroupEntity
import com.yuy.ssh.data.entity.ProxyEntity
import com.yuy.ssh.data.entity.ProxyType
import com.yuy.ssh.data.model.ConnectionWithTags
import com.yuy.ssh.data.repo.ConnectionInput
import com.yuy.ssh.data.repo.ConnectionRepository
import com.yuy.ssh.data.dao.AuthDao
import com.yuy.ssh.data.dao.KnownHostDao
import com.yuy.ssh.ssh.ConnectionConfigFactory
import com.yuy.ssh.ssh.ConnectionTester
import com.yuy.ssh.ssh.KeyGen
import com.yuy.ssh.ssh.SshAuth
import com.yuy.ssh.ssh.SshConnectConfig
import com.yuy.ssh.ssh.TestReport
import com.yuy.ssh.ssh.TestStepResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class ConnectionEditUiState(
    val id: Long = 0,
    val name: String = "",
    val host: String = "",
    val port: String = "22",
    val username: String = "",
    val authType: AuthType = AuthType.PASSWORD,
    val secret: String = "",
    val hasExistingSecret: Boolean = false,
    val groupName: String = "",
    val tagNames: String = "",
    val proxyId: Long? = null,
    val authIdentityId: Long? = null,
    val authIdentities: List<AuthIdentityEntity> = emptyList(),
    val jumpIds: Set<Long> = emptySet(),
    val postLoginCommand: String = "",
    val vendor: String = "",
    val region: String = "",
    val expireDate: String = "",
    val notes: String = "",
    val isFavorite: Boolean = false,
    val autoRunSnippets: Boolean = false,
    val agentForwarding: Boolean = false,
    // option lists
    val groups: List<GroupEntity> = emptyList(),
    val proxies: List<ProxyEntity> = emptyList(),
    val otherConnections: List<ConnectionWithTags> = emptyList(),
    // status
    val generatedPublicKey: String? = null,
    val isEditing: Boolean = false,
    val saved: Boolean = false,
    val deleted: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class ConnectionEditViewModel @Inject constructor(
    private val repo: ConnectionRepository,
    private val secretsStore: SecretsStore,
    private val configFactory: ConnectionConfigFactory,
    private val knownHostDao: KnownHostDao,
    private val authDao: AuthDao,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val editId: Long = savedStateHandle.get<Long>("connectionId") ?: 0L
    private val _state = MutableStateFlow(
        ConnectionEditUiState(id = editId, isEditing = editId != 0L)
    )
    val state: StateFlow<ConnectionEditUiState> = _state.asStateFlow()

    // ---- connection test (phased diagnostics) ----
    private val _testing = MutableStateFlow(false)
    val testing: StateFlow<Boolean> = _testing.asStateFlow()
    private val _testReport = MutableStateFlow<TestReport?>(null)
    val testReport: StateFlow<TestReport?> = _testReport.asStateFlow()

    fun clearTestReport() {
        _testReport.value = null
        _testing.value = false
    }

    fun testConnection() {
        val s = _state.value
        val port = s.port.toIntOrNull()
        if (s.host.isBlank() || port == null || port !in 1..65535) {
            _state.update { it.copy(error = "主机或端口无效，无法测试") }
            return
        }
        _testing.value = true
        _testReport.value = TestReport(emptyList(), false)
        viewModelScope.launch {
            val config: SshConnectConfig = if (s.id != 0L && (s.secret.isEmpty() || s.authIdentityId != null)) {
                val saved = repo.getConnection(s.id)?.connection
                if (saved != null) {
                    // 6A：用表单里的 host/port/身份（未保存的编辑也能测）
                    configFactory.build(
                        saved.copy(host = s.host.trim(), port = port, authIdentityId = s.authIdentityId),
                        cols = 80, rows = 24,
                    )
                } else {
                    formConfig(s, port)
                }
            } else {
                formConfig(s, port)
            }
            val known = runCatching { knownHostDao.findAny(config.host, config.port)?.sha256Fingerprint }.getOrNull()
            val report = ConnectionTester.test(
                config = config,
                knownFingerprint = known,
                onStep = { step -> _testReport.update { r -> TestReport((r?.steps ?: emptyList()) + step, false) } },
            )
            _testReport.value = report
            _testing.value = false
        }
    }

    private fun formConfig(s: ConnectionEditUiState, port: Int): SshConnectConfig = SshConnectConfig(
        host = s.host.trim(),
        port = port,
        username = s.username.trim(),
        auth = when (s.authType) {
            AuthType.PASSWORD -> SshAuth.Password(s.secret)
            AuthType.PRIVATE_KEY -> SshAuth.PrivateKey(s.secret)
            AuthType.KEYBOARD_INTERACTIVE -> SshAuth.KeyboardInteractive(s.secret)
            AuthType.NONE -> SshAuth.None
        },
        connectTimeoutMs = 8_000,
    )

    init {
        viewModelScope.launch {
            repo.observeGroups().collect { g -> _state.update { it.copy(groups = g) } }
        }
        viewModelScope.launch {
            repo.observeProxies().collect { p -> _state.update { it.copy(proxies = p) } }
        }
        viewModelScope.launch {
            authDao.observeIdentities().collect { list -> _state.update { it.copy(authIdentities = list) } }
        }
        viewModelScope.launch {
            repo.observeConnections().collect { conns ->
                _state.update { s ->
                    s.copy(otherConnections = conns.filter { it.connection.id != editId })
                }
            }
        }
        if (editId != 0L) viewModelScope.launch { load(editId) }
    }

    private suspend fun load(id: Long) {
        val existing = repo.getConnection(id) ?: return
        val c = existing.connection
        val jumps = repo.getJumpIds(id)
        val groupName = c.groupId?.let { gid ->
            repo.observeGroups().first().firstOrNull { it.id == gid }?.name
        } ?: ""
        _state.update {
            it.copy(
                id = c.id,
                name = c.name,
                host = c.host,
                port = c.port.toString(),
                username = c.username,
                authType = c.authType,
                hasExistingSecret = c.credentialAlias != null,
                groupName = groupName,
                tagNames = existing.tags.joinToString(", ") { t -> t.name },
                proxyId = c.proxyId,
                authIdentityId = c.authIdentityId,
                jumpIds = jumps.toSet(),
                postLoginCommand = c.postLoginCommand,
                vendor = c.vendor,
                region = c.region,
                expireDate = c.expireAt?.let { formatDate(it) } ?: "",
                notes = c.notes,
                isFavorite = c.isFavorite,
                autoRunSnippets = c.autoRunSnippets,
                agentForwarding = c.agentForwarding,
            )
        }
    }

    fun update(transform: (ConnectionEditUiState) -> ConnectionEditUiState) = _state.update(transform)

    fun toggleJump(connectionId: Long) = _state.update { s ->
        val next = s.jumpIds.toMutableSet()
        if (!next.add(connectionId)) next.remove(connectionId)
        s.copy(jumpIds = next)
    }

    fun save() {
        val s = _state.value
        if (s.name.isBlank() || s.host.isBlank()) {
            _state.update { it.copy(error = "名称和主机不能为空") }
            return
        }
        val port = s.port.toIntOrNull()
        if (port == null || port !in 1..65535) {
            _state.update { it.copy(error = "端口需为 1-65535") }
            return
        }
        viewModelScope.launch {
            repo.saveConnection(
                ConnectionInput(
                    id = s.id,
                    name = s.name,
                    host = s.host,
                    port = port,
                    username = s.username,
                    authType = s.authType,
                    secret = s.secret,
                    proxyId = s.proxyId,
                    authIdentityId = s.authIdentityId,
                    jumpIds = s.jumpIds.toList(),
                    postLoginCommand = s.postLoginCommand,
                    vendor = s.vendor,
                    region = s.region,
                    expireAt = parseDate(s.expireDate),
                    notes = s.notes,
                    groupName = s.groupName,
                    tagNames = s.tagNames.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                    isFavorite = s.isFavorite,
                    autoRunSnippets = s.autoRunSnippets,
                    agentForwarding = s.agentForwarding,
                )
            )
            _state.update { it.copy(saved = true, error = null) }
        }
    }

    fun delete() {
        val id = _state.value.id
        if (id == 0L) return
        viewModelScope.launch {
            repo.deleteConnection(id)
            _state.update { it.copy(deleted = true) }
        }
    }

    /** Generate a new key pair, put the private key in the secret field and show the public key. */
    fun generateKey(type: KeyGen.KeyType) {
        viewModelScope.launch {
            val generated = KeyGen.generate(type)
            _state.update {
                it.copy(
                    authType = AuthType.PRIVATE_KEY,
                    secret = generated.privateKeyPem,
                    generatedPublicKey = generated.publicKeyAuthorized,
                    error = null,
                )
            }
        }
    }

    fun dismissGeneratedKey() = _state.update { it.copy(generatedPublicKey = null) }

    /** Create a reusable proxy. Password (if any) is encrypted via SecretsStore. */
    fun addProxy(name: String, type: ProxyType, host: String, port: Int, username: String, password: String) {
        if (name.isBlank() || host.isBlank()) {
            _state.update { it.copy(error = "代理名称和主机不能为空") }
            return
        }
        viewModelScope.launch {
            val alias = if (password.isNotEmpty()) {
                secretsStore.newAlias().also { secretsStore.put(it, password) }
            } else null
            repo.addProxy(
                ProxyEntity(
                    name = name,
                    type = type,
                    host = host,
                    port = port,
                    username = username,
                    passwordAlias = alias,
                )
            )
        }
    }

    private companion object {
        val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

        fun formatDate(epochMs: Long): String =
            Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate().format(DATE_FMT)

        fun parseDate(text: String): Long? {
            val t = text.trim()
            if (t.isEmpty()) return null
            return try {
                LocalDate.parse(t, DATE_FMT).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            } catch (e: Exception) {
                null
            }
        }
    }
}
