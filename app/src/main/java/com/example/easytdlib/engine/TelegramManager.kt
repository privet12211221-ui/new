@file:Suppress("SpellCheckingInspection")

package com.example.easytdlib.engine

import android.content.Context
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi

/**
 * TelegramManager — TDLib engine.
 * Handles auth + phone lookup (contacts.importContacts / contacts.resolvePhone).
 */
class TelegramManager(private val context: Context) : Client.ResultHandler {

    companion object {
        private const val TAG = "TelegramManager"
        init { System.loadLibrary("tdjni") }

        @Volatile
        private var instance: TelegramManager? = null

        fun getInstance(context: Context): TelegramManager {
            return instance ?: synchronized(this) {
                instance ?: TelegramManager(context.applicationContext).also {
                    it.initClient()
                    instance = it
                }
            }
        }
    }

    private var client: Client? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val _authState = MutableStateFlow<TdApi.AuthorizationState?>(null)
    val authState: StateFlow<TdApi.AuthorizationState?> = _authState.asStateFlow()

    private val _chatIds = MutableStateFlow<List<Long>>(emptyList())
    val chatIds: StateFlow<List<Long>> = _chatIds.asStateFlow()

    private val _chats = MutableStateFlow<Map<Long, TdApi.Chat>>(emptyMap())
    val chats: StateFlow<Map<Long, TdApi.Chat>> = _chats.asStateFlow()

    private val _downloadedFiles = MutableStateFlow<Map<Int, String>>(emptyMap())
    val downloadedFiles: StateFlow<Map<Int, String>> = _downloadedFiles.asStateFlow()

    /** Result of last phone lookup (null = no lookup yet) */
    private val _lookupResult = MutableStateFlow<LookupResult?>(null)
    val lookupResult: StateFlow<LookupResult?> = _lookupResult.asStateFlow()

    private val _lookupLoading = MutableStateFlow(false)
    val lookupLoading: StateFlow<Boolean> = _lookupLoading.asStateFlow()

    // TODO: REPLACE WITH YOUR ACTUAL API ID AND HASH BEFORE RUNNING
    // Get them at https://my.telegram.org → API Development Tools
    private val apiId   = 12345678 // ЗАМЕНИТЕ НА ВАШ API ID
    private val apiHash = "ВАШ_API_HASH" // ЗАМЕНИТЕ НА ВАШ API HASH

    data class LookupResult(
        val phone: String,
        val userId: Long = 0L,
        val firstName: String = "",
        val lastName: String = "",
        val username: String = "",
        val bio: String = "",
        val photoPath: String = "",
        val photoFileId: Int = 0,
        val found: Boolean = false
    ) {
        val displayName: String get() = "$firstName $lastName".trim().ifEmpty { phone }
    }

    fun initClient() {
        Client.execute(TdApi.SetLogVerbosityLevel(0))
        client = Client.create(this, null, null)
    }

    override fun onResult(result: org.drinkless.tdlib.TdApi.Object) {
        when (result.constructor) {
            TdApi.UpdateAuthorizationState.CONSTRUCTOR -> {
                val update = result as TdApi.UpdateAuthorizationState
                onAuthorizationStateUpdated(update.authorizationState)
            }
            TdApi.UpdateNewChat.CONSTRUCTOR -> {
                val chat = (result as TdApi.UpdateNewChat).chat
                _chats.value = _chats.value + (chat.id to chat)
            }
            TdApi.UpdateFile.CONSTRUCTOR -> {
                val file = (result as TdApi.UpdateFile).file
                if (file.local.isDownloadingCompleted) {
                    _downloadedFiles.value = _downloadedFiles.value + (file.id to file.local.path)
                    // If this is the profile photo we requested
                    _lookupResult.value?.let { lr ->
                        if (lr.photoFileId == file.id) {
                            _lookupResult.value = lr.copy(photoPath = file.local.path)
                        }
                    }
                }
            }
            else -> {}
        }
    }

    private fun onAuthorizationStateUpdated(state: TdApi.AuthorizationState) {
        _authState.value = state
        when (state.constructor) {
            TdApi.AuthorizationStateWaitTdlibParameters.CONSTRUCTOR -> {
                client?.send(
                    TdApi.SetTdlibParameters(
                        false,
                        context.filesDir.absolutePath + "/tdlib",
                        null, null,
                        true, true, true, true,
                        apiId, apiHash,
                        "en", "Android", "Unknown", "1.0"
                    ), this
                )
            }
            TdApi.AuthorizationStateReady.CONSTRUCTOR -> {
                Log.d(TAG, "TDLib ready!")
                loadChats()
            }
            TdApi.AuthorizationStateClosed.CONSTRUCTOR -> {
                Log.d(TAG, "TDLib closed — rebooting...")
                client = null
                initClient()
            }
            else -> {}
        }
    }

    fun sendPhoneNumber(phoneNumber: String) {
        client?.send(TdApi.SetAuthenticationPhoneNumber(phoneNumber, null), this)
    }

    fun sendVerificationCode(code: String) {
        client?.send(TdApi.CheckAuthenticationCode(code), this)
    }

    fun sendPassword(password: String) {
        client?.send(TdApi.CheckAuthenticationPassword(password), this)
    }

    fun logout() {
        client?.send(TdApi.LogOut()) {}
    }

    fun downloadFile(fileId: Int) {
        client?.send(TdApi.DownloadFile(fileId, 1, 0, 0, true)) {}
    }

    /**
     * Look up a phone number in Telegram.
     * Strategy:
     *   1. contacts.importContacts with the number
     *   2. If found → get user info (bio via getChat, username, photo)
     *   3. Download profile photo
     */
    fun lookupPhoneNumber(phone: String, onResult: (LookupResult) -> Unit) {
        if (_authState.value?.constructor != TdApi.AuthorizationStateReady.CONSTRUCTOR) {
            onResult(LookupResult(phone = phone, found = false))
            return
        }
        _lookupLoading.value = true
        _lookupResult.value = null

        // Step 1: Import as contact to resolve phone → userId
        val contact = TdApi.ImportedContact(phone, "VoyWho", "Lookup", null)
        client?.send(TdApi.ImportContacts(arrayOf(contact))) { result ->
            when (result.constructor) {
                TdApi.ImportedContacts.CONSTRUCTOR -> {
                    val imported = result as TdApi.ImportedContacts
                    val userId = imported.userIds.firstOrNull() ?: 0L
                    if (userId != 0L) {
                        fetchUserInfo(phone, userId, onResult)
                    } else {
                        // Not found — try resolvePhone as fallback
                        resolvePhone(phone, onResult)
                    }
                }
                else -> {
                    _lookupLoading.value = false
                    val r = LookupResult(phone = phone, found = false)
                    _lookupResult.value = r
                    onResult(r)
                }
            }
        }
    }

    private fun resolvePhone(phone: String, onResult: (LookupResult) -> Unit) {
        // contacts.resolvePhone — available since TDLib 1.8.6
        client?.send(TdApi.SearchUserByPhoneNumber(phone, false)) { result ->
            when (result.constructor) {
                TdApi.User.CONSTRUCTOR -> {
                    val user = result as TdApi.User
                    fetchUserInfo(phone, user.id, onResult)
                }
                else -> {
                    _lookupLoading.value = false
                    val r = LookupResult(phone = phone, found = false)
                    _lookupResult.value = r
                    onResult(r)
                }
            }
        }
    }

    private fun fetchUserInfo(phone: String, userId: Long, onResult: (LookupResult) -> Unit) {
        client?.send(TdApi.GetUser(userId)) { userResult ->
            if (userResult.constructor != TdApi.User.CONSTRUCTOR) {
                _lookupLoading.value = false
                val r = LookupResult(phone = phone, found = false)
                _lookupResult.value = r
                onResult(r)
                return@send
            }
            val user = userResult as TdApi.User
            val username  = user.usernames?.activeUsernames?.firstOrNull() ?: ""
            var photoFileId = 0
            var photoPath   = ""

            // Download profile photo small thumbnail
            user.profilePhoto?.small?.let { file ->
                photoFileId = file.id
                if (file.local.isDownloadingCompleted) {
                    photoPath = file.local.path
                } else {
                    client?.send(TdApi.DownloadFile(file.id, 1, 0, 0, true)) {}
                }
            }

            // Fetch bio via getUserFullInfo
            client?.send(TdApi.GetUserFullInfo(userId)) { fullResult ->
                val bio = if (fullResult.constructor == TdApi.UserFullInfo.CONSTRUCTOR) {
                    (fullResult as TdApi.UserFullInfo).bio?.text ?: ""
                } else ""

                // Remove the contact to get the real name from the user profile
                client?.send(TdApi.RemoveContacts(longArrayOf(userId))) {
                    // Fetch User again to get the real name
                    client?.send(TdApi.GetUser(userId)) { realUserResult ->
                        var realFirstName = ""
                        var realLastName = ""
                        if (realUserResult.constructor == TdApi.User.CONSTRUCTOR) {
                            val realUser = realUserResult as TdApi.User
                            realFirstName = realUser.firstName ?: ""
                            realLastName  = realUser.lastName ?: ""
                        }

                        _lookupLoading.value = false
                        val r = LookupResult(
                            phone       = phone,
                            userId      = userId,
                            firstName   = realFirstName,
                            lastName    = realLastName,
                            username    = username,
                            bio         = bio,
                            photoPath   = photoPath,
                            photoFileId = photoFileId,
                            found       = true
                        )
                        _lookupResult.value = r
                        onResult(r)
                    }
                }
            }
        }
    }

    private fun loadChats() {
        client?.send(TdApi.LoadChats(TdApi.ChatListMain(), 50)) { result ->
            if (result.constructor == TdApi.Ok.CONSTRUCTOR) getChatIds()
        }
    }

    private fun getChatIds() {
        client?.send(TdApi.GetChats(TdApi.ChatListMain(), 50)) { result ->
            if (result.constructor == TdApi.Chats.CONSTRUCTOR) {
                _chatIds.value = (result as TdApi.Chats).chatIds.toList()
            }
        }
    }

    fun clearCache() {
        Log.d(TAG, "Clearing TDLib cache...")
        client?.send(
            TdApi.OptimizeStorage(
                0L, 0, 0, 0,
                arrayOf(
                    TdApi.FileTypeProfilePhoto(),
                    TdApi.FileTypeThumbnail(),
                    TdApi.FileTypePhoto(),
                    TdApi.FileTypeUnknown()
                ),
                longArrayOf(), longArrayOf(),
                false, 0
            )
        ) { result ->
            Log.d(TAG, "Cache cleared: ${result.constructor}")
        }
    }

    fun destroy() {
        scope.cancel()
        client?.send(TdApi.Close(), null)
    }
}