package dev.oneuiproject.oneuiexample.ui.main.fragments.qrcode

import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.core.view.MenuProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.sec.sesl.tester.R
import com.sec.sesl.tester.databinding.FragmentQrCodeBinding
import dev.oneuiproject.oneui.ktx.autoCleared
import dev.oneuiproject.oneui.qr.app.QrScanConfig
import dev.oneuiproject.oneui.qr.app.QrScanResultContract
import dev.oneuiproject.oneuiexample.ui.main.MainActivity
import dev.oneuiproject.oneuiexample.ui.main.core.base.OneUiAppBaseFragment
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class QRCodeFragment : OneUiAppBaseFragment(R.layout.fragment_qr_code) {

    private val binding by autoCleared { FragmentQrCodeBinding.bind(requireView()) }

    private var qrScanLauncher  = registerForActivityResult(QrScanResultContract()) { result ->
        if (result != null) {
            val wifi = parseWifiQrContent(result.content) ?: return@registerForActivityResult
            lifecycleScope.launch {
                delay(500.milliseconds)
                AlertDialog.Builder(requireContext())
                    .setTitle(result.suggestedTitle ?: "Scanned Wi-Fi")
                    .setMessage(
                        "SSID: ${wifi.ssid}" +
                                "\nPassword: ${wifi.password}" +
                                "\nAuthType: ${wifi.authType}"
                    )
                    .setPositiveButton("OK", null)
                    .show()
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.qrImage4.setContent("Actual content")
        binding.qrImage4.invalidate()
        (requireActivity() as MainActivity).addMenuProvider(menuProvider, viewLifecycleOwner, Lifecycle.State.RESUMED)
    }

    private val menuProvider = object : MenuProvider {
        override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
            menuInflater.inflate(R.menu.menu_qr_code, menu)
        }

        override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
            when(menuItem.itemId){
                R.id.menu_qr_scan -> {
                    val config = QrScanConfig(
                        title = "Scan a Wi-Fi QR",
                        requiredPrefix = "WIFI:",
                        regex = "^WIFI:.*$"
                    )
                    qrScanLauncher.launch(config)
                    return true
                }
            }
            return false
        }
    }

    override fun getScrollingView() = binding.nsv

    override fun autoApplyBottomPadding() = true
}