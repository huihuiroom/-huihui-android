package com.github.kr328.clash

import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.github.kr328.clash.common.constants.Intents
import com.github.kr328.clash.common.util.intent
import com.github.kr328.clash.common.util.ticker
import com.github.kr328.clash.core.Clash
import com.github.kr328.clash.core.model.TunnelState
import com.github.kr328.clash.design.MainDesign
import com.github.kr328.clash.design.ui.ToastDuration
import com.github.kr328.clash.remote.Remote
import com.github.kr328.clash.util.startClashService
import com.github.kr328.clash.util.stopClashService
import com.github.kr328.clash.util.withClash
import com.github.kr328.clash.util.withProfile
import com.github.kr328.clash.core.bridge.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import com.github.kr328.clash.design.R as DesignR

class MainActivity : BaseActivity<MainDesign>() {
    override suspend fun main() {
        showDisclaimer()

        val design = MainDesign(this)

        setContentDesign(design)

        Remote.service.bind()
        Remote.broadcasts.register()
        design.fetch()

        val ticker = ticker(TimeUnit.SECONDS.toMillis(1))

        while (isActive) {
            select<Unit> {
                events.onReceive {
                    when (it) {
                        Event.ActivityStart,
                        Event.ServiceRecreated,
                        Event.ClashStop, Event.ClashStart,
                        Event.ProfileLoaded, Event.ProfileChanged -> design.fetch()
                        else -> Unit
                    }
                }
                design.requests.onReceive {
                    when (it) {
                        MainDesign.Request.ToggleStatus -> {
                            if (clashRunning)
                                stopClashService()
                            else
                                design.startClash()
                        }
                        MainDesign.Request.OpenProxy -> {
                            if (!clashRunning) {
                                launch {
                                    design?.showToast("请先启动服务", ToastDuration.Short)
                                }
                                return@onReceive
                            }

                            Remote.service.bind()
                            Remote.broadcasts.register()
                            startActivity(ProxyActivity::class.intent)
                        }
                        MainDesign.Request.OpenProfiles ->
                            startActivity(ProfilesActivity::class.intent)
                        MainDesign.Request.OpenProviders ->
                            startActivity(ProvidersActivity::class.intent)
                        MainDesign.Request.OpenLogs -> {
                            if (LogcatService.running) {
                                startActivity(LogcatActivity::class.intent)
                            } else {
                                startActivity(LogsActivity::class.intent)
                            }
                        }
                        MainDesign.Request.OpenSettings ->
                            startActivity(SettingsActivity::class.intent)
                        MainDesign.Request.OpenHelp ->
                            startActivity(HelpActivity::class.intent)
                        MainDesign.Request.OpenAbout ->
                            design.showAbout(queryAppVersionName())
                        MainDesign.Request.OpenHome -> Unit
                        MainDesign.Request.SwitchMode -> showModeSwitchDialog()
                        else -> Unit
                    }
                }
                if (clashRunning) {
                    ticker.onReceive {
                        design.fetchTraffic()
                    }
                }
            }
        }
    }

    private fun showModeSwitchDialog() {
        if (!clashRunning) {
            launch {
                design?.showToast("请先启动服务", ToastDuration.Short)
            }
            return
        }

        val modes = arrayOf(
            TunnelState.Mode.Rule,
            TunnelState.Mode.Global,
            TunnelState.Mode.Direct
        )
        val labels = arrayOf(
            getString(DesignR.string.rule_mode),
            getString(DesignR.string.global_mode),
            getString(DesignR.string.direct_mode)
        )

        AlertDialog.Builder(this)
            .setTitle("切换模式")
            .setItems(labels) { _, which ->
                launch {
                    val result = runCatching {
                        withClash {
                            val override = queryOverride(Clash.OverrideSlot.Session)
                            override.mode = modes[which]
                            patchOverride(Clash.OverrideSlot.Session, override)
                        }
                    }

                    withContext(Dispatchers.Main) {
                        if (result.isSuccess) {
                            design?.setMode(modes[which])
                            design?.showToast("模式已切换", ToastDuration.Short)
                        } else {
                            design?.showToast("模式切换失败", ToastDuration.Short)
                        }
                    }
                }
            }
            .show()
    }

    private fun showDisclaimer() {
        val view = LayoutInflater.from(this).inflate(DesignR.layout.dialog_disclaimer, null)
        val agreeButton = view.findViewById<android.widget.TextView>(DesignR.id.agree_button)

        val dialog = AlertDialog.Builder(this)
            .setView(view)
            .setCancelable(false)
            .create()

        dialog.setCanceledOnTouchOutside(false)
        agreeButton.setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }

    private suspend fun MainDesign.fetch() {
        setClashRunning(clashRunning)

        val state = runCatching {
            withClash { queryTunnelState() }
        }.getOrNull()
        val providers = runCatching {
            withClash { queryProviders() }
        }.getOrDefault(emptyList())

        setMode(state?.mode ?: TunnelState.Mode.Rule)
        setHasProviders(providers.isNotEmpty())

        runCatching {
            withProfile { queryActive()?.name }
        }.getOrNull()?.let { setProfileName(it) }
    }

    private suspend fun MainDesign.fetchTraffic() {
        runCatching {
            withClash {
                setForwarded(queryTrafficTotal())

                val trafficNow = queryTrafficNow()
                val upload = (trafficNow ushr 32) and 0xFFFFFFFF
                val download = trafficNow and 0xFFFFFFFF
                design?.setTrafficNow(upload, download)
            }
        }
    }

    private suspend fun MainDesign.startClash() {
        val active = runCatching { withProfile { queryActive() } }.getOrNull()

        if (active == null || !active.imported) {
            showToast(DesignR.string.no_profile_selected, ToastDuration.Long) {
                setAction(DesignR.string.profiles) {
                    startActivity(ProfilesActivity::class.intent)
                }
            }

            return
        }

        val vpnRequest = startClashService()

        try {
            if (vpnRequest != null) {
                val result = startActivityForResult(
                    ActivityResultContracts.StartActivityForResult(),
                    vpnRequest
                )

                if (result.resultCode == RESULT_OK)
                    startClashService()
            }
        } catch (e: Exception) {
            design?.showToast(DesignR.string.unable_to_start_vpn, ToastDuration.Long)
        }
    }

    private suspend fun queryAppVersionName(): String {
        return withContext(kotlinx.coroutines.Dispatchers.IO) {
            packageManager.getPackageInfo(packageName, 0).versionName + "\n" + Bridge.nativeCoreVersion().replace("_", "-")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val requestPermissionLauncher =
                registerForActivityResult(RequestPermission()
                ) { isGranted: Boolean ->
                }
            if (ContextCompat.checkSelfPermission(
                    this,
                    android.Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED) {
                requestPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        setupShortcuts()
    }

    private fun setupShortcuts() {
        // Skip dynamic shortcut setup when the app icon is hidden.
        if (uiStore.hideAppIcon) return

        val flags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
            Intent.FLAG_ACTIVITY_NO_ANIMATION

        val toggle = ShortcutInfoCompat.Builder(this, "toggle_clash")
            .setShortLabel(getString(DesignR.string.shortcut_toggle_short))
            .setLongLabel(getString(DesignR.string.shortcut_toggle_long))
            .setIcon(IconCompat.createWithResource(this, R.drawable.ic_toggle_all))
            .setIntent(
                Intent(Intents.ACTION_TOGGLE_CLASH)
                    .setClassName(this, ExternalControlActivity::class.java.name)
                    .addFlags(flags)
            )
            .setRank(0)
            .build()

        val start = ShortcutInfoCompat.Builder(this, "start_clash")
            .setShortLabel(getString(DesignR.string.shortcut_start_short))
            .setLongLabel(getString(DesignR.string.shortcut_start_long))
            .setIcon(IconCompat.createWithResource(this, R.drawable.ic_toggle_on))
            .setIntent(
                Intent(Intents.ACTION_START_CLASH)
                    .setClassName(this, ExternalControlActivity::class.java.name)
                    .addFlags(flags)
            )
            .setRank(1)
            .build()

        val stop = ShortcutInfoCompat.Builder(this, "stop_clash")
            .setShortLabel(getString(DesignR.string.shortcut_stop_short))
            .setLongLabel(getString(DesignR.string.shortcut_stop_long))
            .setIcon(IconCompat.createWithResource(this, R.drawable.ic_toggle_off))
            .setIntent(
                Intent(Intents.ACTION_CLASH_REQUEST_STOP)
                    .setClassName(this, ExternalControlActivity::class.java.name)
                    .addFlags(flags)
            )
            .setRank(2)
            .build()

        ShortcutManagerCompat.setDynamicShortcuts(this, listOf(toggle, start, stop))
    }
}
