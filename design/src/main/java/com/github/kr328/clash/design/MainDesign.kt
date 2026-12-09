package com.github.kr328.clash.design

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import com.github.kr328.clash.core.model.TunnelState
import com.github.kr328.clash.core.util.trafficDownload
import com.github.kr328.clash.core.util.trafficTotal
import com.github.kr328.clash.core.util.trafficUpload
import com.github.kr328.clash.design.databinding.DesignAboutBinding
import com.github.kr328.clash.design.databinding.DesignMainBinding
import com.github.kr328.clash.design.databinding.DialogDonationBinding
import com.github.kr328.clash.design.databinding.DialogProfileQrCodeBinding
import com.github.kr328.clash.design.util.layoutInflater
import com.github.kr328.clash.design.util.root
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainDesign(context: Context) : Design<MainDesign.Request>(context) {
    enum class Request {
        ToggleStatus,
        OpenProxy,
        OpenProfiles,
        OpenProviders,
        OpenLogs,
        OpenSettings,
        OpenHelp,
        OpenAbout,
        OpenHome,
    }

    private val binding = DesignMainBinding
        .inflate(context.layoutInflater, context.root, false)

    override val root: View
        get() = binding.root

    suspend fun setProfileName(name: String?) {
        withContext(Dispatchers.Main) {
            binding.profileName = name
        }
    }

    suspend fun setClashRunning(running: Boolean) {
        withContext(Dispatchers.Main) {
            binding.clashRunning = running
        }
    }

    suspend fun setForwarded(value: Long) {
        withContext(Dispatchers.Main) {
            binding.forwarded = value.trafficTotal()
        }
    }

    suspend fun setTrafficNow(upload: Long, download: Long) {
        withContext(Dispatchers.Main) {
            binding.uploadText = upload.trafficUpload()
            binding.downloadText = download.trafficDownload()
        }
    }

    suspend fun setMode(mode: TunnelState.Mode) {
        withContext(Dispatchers.Main) {
            binding.mode = when (mode) {
                TunnelState.Mode.Direct -> context.getString(R.string.direct_mode)
                TunnelState.Mode.Global -> context.getString(R.string.global_mode)
                TunnelState.Mode.Rule -> context.getString(R.string.rule_mode)
                else -> context.getString(R.string.rule_mode)
            }
        }
    }

    suspend fun setHasProviders(has: Boolean) {
        withContext(Dispatchers.Main) {
            binding.hasProviders = has
        }
    }

    suspend fun showAbout(versionName: String) {
        withContext(Dispatchers.Main) {
            val aboutBinding = DesignAboutBinding.inflate(context.layoutInflater).apply {
                this.versionName = versionName

                openSourceLicenseView.setOnClickListener { openOpenSourceLicense() }
                projectAddressView.setOnClickListener { openProjectAddress() }
                helpDocumentView.setOnClickListener { openHelpDocument() }
                feedbackView.setOnClickListener { openFeedbackDialog() }
                donationView.setOnClickListener { openDonationDialog() }
            }

            AlertDialog.Builder(context)
                .setView(aboutBinding.root)
                .show()
        }
    }

    private fun openDonationDialog() {
        val donationBinding = DialogDonationBinding.inflate(context.layoutInflater).apply {
            donationQrImage.setImageResource(R.drawable.wechat_donate)
            donationQrImage.setOnClickListener { showDonationQrPreview() }
        }

        AlertDialog.Builder(context)
            .setView(donationBinding.root)
            .setPositiveButton("知道了", null)
            .show()
    }

    private fun showDonationQrPreview() {
        val previewBinding = DialogProfileQrCodeBinding.inflate(context.layoutInflater).apply {
            qrCode.setImageResource(R.drawable.wechat_donate)
        }

        AlertDialog.Builder(context)
            .setView(previewBinding.root)
            .setPositiveButton("关闭", null)
            .show()
    }

    private fun openOpenSourceLicense() {
        openBrowser(Uri.parse("https://github.com/MetaCubeX/ClashMetaForAndroid"))
    }

    private fun openProjectAddress() {
        openBrowser(Uri.parse("https://github.com/huihuiroom/-huihui-android"))
    }

    private fun openHelpDocument() {
        requests.trySend(Request.OpenHelp)
    }

    private fun openFeedbackDialog() {
        val input = EditText(context).apply {
            hint = "请输入反馈内容"
            setHintTextColor(0xFF8A7DA3.toInt())
            setTextColor(0xFF2F2440.toInt())
            setPadding(48, 32, 48, 32)
            minLines = 4
        }

        AlertDialog.Builder(context)
            .setTitle("反馈建议")
            .setView(input)
            .setPositiveButton(R.string.ok, null)
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun openBrowser(uri: Uri) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        }
    }

    init {
        binding.self = this
        binding.uploadText = "0 B"
        binding.downloadText = "0 B"
    }

    fun request(request: Request) {
        requests.trySend(request)
    }
}
