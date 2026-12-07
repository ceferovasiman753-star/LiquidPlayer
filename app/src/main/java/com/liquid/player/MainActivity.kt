package com.liquid.player

import android.Manifest
import android.content.pm.PackageManager
import android.content.Intent
import android.widget.Toast
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.liquid.player.ui.AppRoot
import com.liquid.player.ui.LiquidTheme

class MainActivity : ComponentActivity() {

    private var shortcutTarget by mutableStateOf<String?>(null)
    private val vm: PlayerViewModel by viewModels()

    private val permissions: Array<String>
        get() = if (Build.VERSION.SDK_INT >= 33) {
            arrayOf(Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

    private val launcher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { vm.onPermissionResult(audioGranted()) }

    private fun audioGranted(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        vm.onPermissionResult(audioGranted())
        shortcutTarget = intent?.getStringExtra("shortcut_target")
        if (!audioGranted()) launcher.launch(permissions)

        setContent {
            LiquidTheme {
                AppRoot(
                    vm,
                    onRequestPermission = { launcher.launch(permissions) },
                    onCreateShortcuts = { createHomeShortcuts() },
                    shortcutTarget = shortcutTarget,
                    onShortcutHandled = { shortcutTarget = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        shortcutTarget = intent.getStringExtra("shortcut_target")
    }

    private fun createHomeShortcuts() {
        val icon = IconCompat.createWithResource(this, R.mipmap.ic_launcher)
        val targets = listOf(
            Triple("player", "Плеер", "Открыть LiquidPlayer"),
            Triple("equalizer", "Эквалайзер", "Настроить звук"),
            Triple("siren", "СГУ", "Открыть звуковую панель"),
        )
        val dynamic = targets.map { (id, label, longLabel) ->
            ShortcutInfoCompat.Builder(this, "liquid_$id")
                .setShortLabel(label)
                .setLongLabel(longLabel)
                .setIcon(icon)
                .setIntent(shortcutIntent(id))
                .build()
        }
        runCatching { ShortcutManagerCompat.addDynamicShortcuts(this, dynamic) }

        if (ShortcutManagerCompat.isRequestPinShortcutSupported(this)) {
            val pin = ShortcutInfoCompat.Builder(this, "liquid_player_home")
                .setShortLabel("LiquidPlayer")
                .setLongLabel("LiquidPlayer — музыка и звук")
                .setIcon(icon)
                .setIntent(shortcutIntent("player"))
                .build()
            val accepted = ShortcutManagerCompat.requestPinShortcut(this, pin, null)
            Toast.makeText(this, if (accepted) "Запрос ярлыка отправлен на рабочий стол" else "Не удалось создать ярлык", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "На этом лаунчере закрепление ярлыков не поддерживается. Ярлыки добавлены в меню приложения, если оно поддерживает быстрые действия.", Toast.LENGTH_LONG).show()
        }
    }

    private fun shortcutIntent(target: String) =
        Intent(this, MainActivity::class.java)
            .setAction("com.liquid.player.SHORTCUT")
            .putExtra("shortcut_target", target)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    override fun onResume() {
        super.onResume()
        if (audioGranted() != vm.state.value.hasPermission) vm.onPermissionResult(audioGranted())
    }
}
