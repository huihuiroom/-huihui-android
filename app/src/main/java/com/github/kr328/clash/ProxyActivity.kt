package com.github.kr328.clash

import com.github.kr328.clash.common.util.intent
import com.github.kr328.clash.core.Clash
import com.github.kr328.clash.design.ProxyDesign
import com.github.kr328.clash.design.model.ProxyState
import com.github.kr328.clash.design.ui.ToastDuration
import com.github.kr328.clash.util.remoteReady
import com.github.kr328.clash.util.withClash
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

class ProxyActivity : BaseActivity<ProxyDesign>() {
    private fun serviceReady(): Boolean = clashRunning && remoteReady

    override suspend fun main() {
        var ready = serviceReady()

        if (clashRunning && !ready) {
            repeat(10) {
                delay(150)

                ready = serviceReady()

                if (ready) return@repeat
            }
        }

        val mode = if (ready) {
            runCatching {
                withClash { queryOverride(Clash.OverrideSlot.Session).mode }
            }.getOrNull()
        } else {
            null
        }
        val names = if (ready) {
            runCatching {
                withClash { queryProxyGroupNames(uiStore.proxyExcludeNotSelectable) }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val states = List(names.size) { ProxyState("?") }
        val unorderedStates = names.indices.map { names[it] to states[it] }.toMap()
        val reloadLock = Semaphore(10)

        val design = ProxyDesign(
            this,
            mode,
            names,
            uiStore
        )

        setContentDesign(design)

        if (ready) {
            design.requests.send(ProxyDesign.Request.ReloadAll)
        }

        while (isActive) {
            select<Unit> {
                events.onReceive {
                    when (it) {
                        Event.ProfileLoaded -> {
                            if (!serviceReady()) return@onReceive

                            val newNames = runCatching {
                                withClash { queryProxyGroupNames(uiStore.proxyExcludeNotSelectable) }
                            }.getOrDefault(names)

                            if (newNames != names) {
                                startActivity(ProxyActivity::class.intent)

                                finish()
                            }
                        }
                        else -> Unit
                    }
                }
                design.requests.onReceive {
                    when (it) {
                        ProxyDesign.Request.ReLaunch -> {
                            startActivity(ProxyActivity::class.intent)

                            finish()
                        }
                        ProxyDesign.Request.ReloadAll -> {
                            names.indices.forEach { idx ->
                                design.requests.trySend(ProxyDesign.Request.Reload(idx))
                            }
                        }
                        is ProxyDesign.Request.Reload -> {
                            if (!serviceReady() || it.index < 0 || it.index >= names.size) return@onReceive

                            launch {
                                val group = runCatching {
                                    reloadLock.withPermit {
                                        withClash {
                                            queryProxyGroup(names[it.index], uiStore.proxySort)
                                        }
                                    }
                                }.getOrNull()

                                if (group != null) {
                                    val state = states[it.index]

                                    state.now = group.now

                                    design.updateGroup(
                                        it.index,
                                        group.proxies,
                                        group.type == "Selector",
                                        state,
                                        unorderedStates
                                    )
                                }
                            }
                        }
                        is ProxyDesign.Request.Select -> {
                            if (!clashRunning) {
                                launch {
                                    design.showToast("请先启动服务", ToastDuration.Short)
                                }
                                return@onReceive
                            }
                            if (!remoteReady || it.index < 0 || it.index >= names.size) return@onReceive

                            runCatching {
                                withClash {
                                    patchSelector(names[it.index], it.name)

                                    states[it.index].now = it.name
                                }
                            }

                            design.requestRedrawVisible()
                        }
                        is ProxyDesign.Request.UrlTest -> {
                            if (!clashRunning) {
                                launch {
                                    design.showToast("请先启动服务", ToastDuration.Short)
                                }
                                return@onReceive
                            }
                            if (!remoteReady || it.index < 0 || it.index >= names.size) return@onReceive

                            launch {
                                runCatching {
                                    withClash {
                                        healthCheck(names[it.index])
                                    }
                                }

                                design.requests.send(ProxyDesign.Request.Reload(it.index))
                            }
                        }
                        is ProxyDesign.Request.PatchMode -> {
                            if (!clashRunning) {
                                launch {
                                    design.showToast("请先启动服务", ToastDuration.Short)
                                }
                                return@onReceive
                            }
                            if (!remoteReady) return@onReceive

                            val selectedMode = it.mode ?: return@onReceive

                            design.showModeSwitchTips()

                            runCatching {
                                withClash {
                                    val o = queryOverride(Clash.OverrideSlot.Session)

                                    o.mode = selectedMode

                                    patchOverride(Clash.OverrideSlot.Session, o)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
