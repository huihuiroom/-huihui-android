package com.github.kr328.clash

import com.github.kr328.clash.core.model.ConfigurationOverride
import com.github.kr328.clash.design.OverrideSettingsDesign
import com.github.kr328.clash.util.withClash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext

class OverrideSettingsActivity : BaseActivity<OverrideSettingsDesign>() {
    override suspend fun main() {
        val configuration = runCatching {
            withClash { queryOverride(com.github.kr328.clash.core.Clash.OverrideSlot.Persist) }
        }.getOrDefault(ConfigurationOverride())

        defer {
            runCatching {
                withClash {
                    patchOverride(com.github.kr328.clash.core.Clash.OverrideSlot.Persist, configuration)
                }
            }
        }

        val design = OverrideSettingsDesign(
            this,
            configuration
        )

        setContentDesign(design)

        while (isActive) {
            select<Unit> {
                events.onReceive {

                }
                design.requests.onReceive {
                    when (it) {
                        OverrideSettingsDesign.Request.ResetOverride -> {
                            if (design.requestResetConfirm()) {
                                defer {
                                    runCatching {
                                        withClash {
                                            clearOverride(com.github.kr328.clash.core.Clash.OverrideSlot.Persist)
                                        }
                                    }
                                }

                                finish()
                            }
                        }
                    }
                }
            }
        }
    }
}
