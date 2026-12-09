package com.github.kr328.clash

import com.github.kr328.clash.common.util.intent
import com.github.kr328.clash.core.Clash
import com.github.kr328.clash.design.ProxyDesign
import com.github.kr328.clash.design.model.ProxyState
import com.github.kr328.clash.remote.Remote
import com.github.kr328.clash.util.withClash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

class ProxyActivity : BaseActivity<ProxyDesign>() {
    override suspend fun main() {
        Remote.service.bind()
        Remote.broadcasts.register()

        val mode = runCatching {
            withClash { queryOverride(Clash.OverrideSlot.Session).mode }
        }.getOrNull()
        val names = mutableListOf<String>()
        val states = mutableListOf<ProxyState>()
        val unorderedStates = mutableMapOf<String, ProxyState>()
        val reloadLock = Semaphore(10)

        val design = ProxyDesign(
            this,
            mode,
            names,
            uiStore
        )

        setContentDesign(design)

        launch {
            while (isActive) {
                val loadedNames = runCatching {
                    withClash { queryProxyGroupNames(uiStore.proxyExcludeNotSelectable) }
                }.getOrNull().orEmpty()

                if (loadedNames.isNotEmpty() && names.isEmpty()) {
                    names.addAll(loadedNames)

                    loadedNames.forEach { name ->
                        val state = ProxyState("?")
                        states.add(state)
                        unorderedStates[name] = state
                    }

                    design.requests.send(ProxyDesign.Request.ReloadAll)
                }

                delay(1000)
            }
        }

        while (isActive) {
            select<Unit> {
                events.onReceive {
                    when (it) {
                        Event.ProfileLoaded -> {
                            val newNames = runCatching {
                                withClash { queryProxyGroupNames(uiStore.proxyExcludeNotSelectable) }
                            }.getOrDefault(names.toList())

                            if (newNames.isNotEmpty() && newNames != names.toList()) {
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
                            if (it.index < 0 || it.index >= names.size) return@onReceive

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
                            launch {
                                runCatching {
                                    withClash {
                                        patchSelector(names[it.index], it.name)

                                        states[it.index].now = it.name
                                    }
                                }

                                design.requestRedrawVisible()
                            }
                        }
                        is ProxyDesign.Request.UrlTest -> {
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
                            launch {
                                withContext(Dispatchers.Main) {
                                    runCatching {
                                        design.showModeSwitchTips()
                                    }
                                }

                                runCatching {
                                    withClash {
                                        val o = queryOverride(Clash.OverrideSlot.Session)

                                        o.mode = it.mode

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
}
