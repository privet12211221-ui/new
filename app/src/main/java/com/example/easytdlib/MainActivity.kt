package com.example.easytdlib

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import org.drinkless.tdlib.TdApi
import com.example.easytdlib.engine.TelegramManager
import com.example.easytdlib.service.CallListenerService
import com.example.easytdlib.ui.screens.MainScreen

class MainActivity : ComponentActivity() {

    private lateinit var telegramManager: TelegramManager
    var folderUriState = mutableStateOf<String?>(null)

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { 
        if (hasPhonePermission()) {
            try {
                startForegroundService(Intent(this, CallListenerService::class.java))
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    val roleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            android.widget.Toast.makeText(this, "Роль перехвата звонков выдана", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    val folderPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let {
            contentResolver.takePersistableUriPermission(
                it,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            com.example.easytdlib.engine.CacheScheduler.setFolderUri(this, it.toString())
            folderUriState.value = it.toString()
            android.widget.Toast.makeText(this, "Папка сохранена", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        telegramManager = TelegramManager.getInstance(applicationContext)
        folderUriState.value = com.example.easytdlib.engine.CacheScheduler.getFolderUri(this)

        val perms = mutableListOf(
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CALL_LOG
        )
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permLauncher.launch(perms.toTypedArray())

        if (hasPhonePermission()) {
            try {
                startForegroundService(Intent(this, CallListenerService::class.java))
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background) {

                    val authState by telegramManager.authState.collectAsState()

                    Crossfade(targetState = authState?.constructor, label = "auth") { state ->
                        when (state) {
                            TdApi.AuthorizationStateWaitPhoneNumber.CONSTRUCTOR ->
                                AuthPhoneScreen(telegramManager)
                            TdApi.AuthorizationStateWaitCode.CONSTRUCTOR ->
                                AuthCodeScreen(telegramManager)
                            TdApi.AuthorizationStateWaitPassword.CONSTRUCTOR ->
                                AuthPasswordScreen(telegramManager)
                            TdApi.AuthorizationStateReady.CONSTRUCTOR ->
                                MainScreen(telegramManager, this)
                            else -> LoadingScreen()
                        }
                    }
                }
            }
        }
    }

    fun requestOverlayPermission() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")))
        }
    }

    fun hasOverlayPermission() = Settings.canDrawOverlays(this)
    fun hasPhonePermission() = ContextCompat.checkSelfPermission(
        this, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

    fun hasCallRedirectionRole(): Boolean {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(android.app.role.RoleManager::class.java)
            return roleManager?.isRoleHeld(android.app.role.RoleManager.ROLE_CALL_REDIRECTION) ?: true
        }
        return true
    }

    fun requestCallRedirectionRole() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(android.app.role.RoleManager::class.java)
            if (roleManager?.isRoleAvailable(android.app.role.RoleManager.ROLE_CALL_REDIRECTION) == true) {
                val intent = roleManager.createRequestRoleIntent(android.app.role.RoleManager.ROLE_CALL_REDIRECTION)
                roleLauncher.launch(intent)
            } else {
                android.widget.Toast.makeText(this, "Роль не поддерживается на этом устройстве", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@Composable
fun LoadingScreen() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(Modifier.height(16.dp))
            Text("Запуск TDLib…", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun AuthPhoneScreen(manager: TelegramManager) {
    var phone by remember { mutableStateOf("") }
    AuthScaffold("Войти в Telegram", "Введите номер телефона для поиска контактов") {
        OutlinedTextField(value = phone, onValueChange = { phone = it },
            label = { Text("Номер (+998…)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        Button(onClick = { manager.sendPhoneNumber(phone) },
            modifier = Modifier.fillMaxWidth(), enabled = phone.isNotBlank()) {
            Text("Отправить код")
        }
    }
}

@Composable
fun AuthCodeScreen(manager: TelegramManager) {
    var code by remember { mutableStateOf("") }
    AuthScaffold("Введите код", "Мы отправили код в ваш Telegram") {
        OutlinedTextField(value = code, onValueChange = { code = it },
            label = { Text("Код подтверждения") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        Button(onClick = { manager.sendVerificationCode(code) },
            modifier = Modifier.fillMaxWidth(), enabled = code.isNotBlank()) {
            Text("Подтвердить")
        }
    }
}

@Composable
fun AuthPasswordScreen(manager: TelegramManager) {
    var pass by remember { mutableStateOf("") }
    AuthScaffold("Двухфакторная аутентификация", "Введите пароль") {
        OutlinedTextField(value = pass, onValueChange = { pass = it },
            label = { Text("Пароль") }, singleLine = true,
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        Button(onClick = { manager.sendPassword(pass) },
            modifier = Modifier.fillMaxWidth(), enabled = pass.isNotBlank()) {
            Text("Войти")
        }
    }
}

@Composable
fun AuthScaffold(title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(32.dp))
        content()
    }
}