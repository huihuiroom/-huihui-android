package com.github.kr328.clash.design

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.github.kr328.clash.core.model.TunnelState
import com.github.kr328.clash.core.util.trafficDownload
import com.github.kr328.clash.core.util.trafficTotal
import com.github.kr328.clash.core.util.trafficUpload
import com.github.kr328.clash.design.databinding.DesignAboutBinding
import com.github.kr328.clash.design.databinding.DesignMainBinding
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
        val textColor = Color.rgb(47, 36, 64)
        val mutedColor = Color.rgb(138, 125, 163)
        val softPurple = Color.rgb(108, 92, 231)

        fun dp(value: Int): Int =
            (value * context.resources.displayMetrics.density + 0.5f).toInt()

        fun roundedBackground(color: Int, radius: Int = 14): GradientDrawable =
            GradientDrawable().apply {
                setColor(color)
                cornerRadius = dp(radius).toFloat()
            }

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(20))
            background = roundedBackground(Color.rgb(247, 244, 255), 20)
        }

        val titleView: TextView
        val introView: TextView
        val noteView: TextView
        val thanksView: TextView
        val tipView: TextView

        titleView = TextView(context)
        titleView.text = "喜欢灰灰，可以请开发者喝杯咖啡"
        titleView.setTextColor(textColor)
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
        titleView.typeface = Typeface.DEFAULT_BOLD
        titleView.gravity = Gravity.CENTER
        titleView.lineSpacingExtra = dp(4).toFloat()
        content.addView(titleView, LinearLayout.LayoutParams(-1, -2))

        introView = TextView(context)
        introView.text = "灰灰是一款开源软件，如果你觉得灰灰还不错，也愿意支持它继续改进，可以自愿请开发者喝杯咖啡。"
        introView.setTextColor(mutedColor)
        introView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        introView.setPadding(0, dp(10), 0, dp(12))
        introView.lineSpacingExtra = dp(4).toFloat()
        content.addView(introView)

        val qrImage = ImageView(context).apply {
            setImageResource(R.drawable.wechat_donate)
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            background = roundedBackground(Color.WHITE, 14)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            isClickable = true
            isFocusable = true
            setOnClickListener { showDonationQrPreview() }
        }
        content.addView(
            qrImage,
            LinearLayout.LayoutParams(-1, dp(300)).apply {
                topMargin = dp(4)
                bottomMargin = dp(14)
            }
        )

        noteView = TextView(context)
        noteView.text = "不捐赠也完全不影响正常使用，感谢每一份支持！"
        noteView.setTextColor(mutedColor)
        noteView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        noteView.gravity = Gravity.CENTER
        noteView.lineSpacingExtra = dp(4).toFloat()
        content.addView(noteView)

        thanksView = TextView(context)
        thanksView.text = "感谢有你，愿我们一起让灰灰变得更好。"
        thanksView.setTextColor(softPurple)
        thanksView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        thanksView.typeface = Typeface.DEFAULT_BOLD
        thanksView.gravity = Gravity.CENTER
        thanksView.setPadding(0, dp(8), 0, 0)
        thanksView.lineSpacingExtra = dp(4).toFloat()
        content.addView(thanksView)

        tipView = TextView(context)
        tipView.text = "点击收款码可放大查看。付款由微信完成，本软件不会读取或确认付款状态。"
        tipView.setTextColor(mutedColor)
        tipView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        tipView.setPadding(0, dp(12), 0, 0)
        tipView.gravity = Gravity.CENTER
        tipView.lineSpacingExtra = dp(4).toFloat()
        content.addView(tipView)

        val scroll = ScrollView(context).apply {
            isFillViewport = true
            addView(content)
        }

        AlertDialog.Builder(context)
            .setView(scroll)
            .setPositiveButton("知道了", null)
            .create()
            .show()
    }

    private fun showDonationQrPreview() {
        val image = ImageView(context).apply {
            setImageResource(R.drawable.wechat_donate)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.WHITE)
            setPadding(16, 16, 16, 16)
        }
        AlertDialog.Builder(context)
            .setView(image)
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
