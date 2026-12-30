package com.aesoltec.afrowebserv.ui.scanner

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.aesoltec.afrowebserv.data.network.DhcpStatus
import com.aesoltec.afrowebserv.data.network.NetworkDeviceType
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroPurple
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg

data class DeviceVisualSpec(
    val primaryColor: Color,
    val containerColor: Color,
    val icon: ImageVector,
    val shortBadge: String
)

object DeviceVisuals {
    private val TealAp = Color(0xFF00796B)
    private val TealApBg = Color(0xFFE0F2F1)
    private val IndigoSwitch = Color(0xFF3949AB)
    private val IndigoSwitchBg = Color(0xFFE8EAF6)
    private val CyanCam = Color(0xFF00838F)
    private val CyanCamBg = Color(0xFFE0F7FA)
    private val BrownPrinter = Color(0xFF5D4037)
    private val BrownPrinterBg = Color(0xFFEFEBE9)
    private val OliveVoip = Color(0xFF558B2F)
    private val OliveVoipBg = Color(0xFFF1F8E9)
    private val SlatePc = Color(0xFF37474F)
    private val SlatePcBg = Color(0xFFECEFF1)
    private val MutedUnknown = Color(0xFF607D8B)
    private val MutedUnknownBg = Color(0xFFF0F4F6)
    private val PurpleBg = Color(0xFFF3E5F5)

    fun forDevice(type: NetworkDeviceType, dhcpStatus: DhcpStatus): DeviceVisualSpec {
        // Explicit requirement: Unauthorized/Rogue DHCP -> RED, DHCP-capable -> ORANGE
        if (dhcpStatus == DhcpStatus.ROGUE_UNAUTHORIZED || type == NetworkDeviceType.ROGUE_DHCP) {
            return DeviceVisualSpec(
                primaryColor = AfroError,
                containerColor = AfroErrorContainer,
                icon = Icons.Default.GppBad,
                shortBadge = "ROGUE"
            )
        }
        if (dhcpStatus == DhcpStatus.CAPABLE_IDLE || type == NetworkDeviceType.DHCP_CAPABLE) {
            return DeviceVisualSpec(
                primaryColor = AfroOrange,
                containerColor = AfroWarningBg,
                icon = Icons.Default.Router,
                shortBadge = "DHCP?"
            )
        }
        return when (type) {
            NetworkDeviceType.ROUTER_GATEWAY -> DeviceVisualSpec(
                primaryColor = AfroGreenPrimary,
                containerColor = AfroGreenContainer,
                icon = Icons.Default.Router,
                shortBadge = if (dhcpStatus == DhcpStatus.AUTHORIZED) "DHCP OK" else "GW"
            )
            NetworkDeviceType.ACCESS_POINT -> DeviceVisualSpec(
                primaryColor = TealAp,
                containerColor = TealApBg,
                icon = Icons.Default.WifiTethering,
                shortBadge = "AP"
            )
            NetworkDeviceType.SWITCH -> DeviceVisualSpec(
                primaryColor = IndigoSwitch,
                containerColor = IndigoSwitchBg,
                icon = Icons.Default.Hub,
                shortBadge = "SW"
            )
            NetworkDeviceType.SERVER_NAS -> DeviceVisualSpec(
                primaryColor = AfroPurple,
                containerColor = PurpleBg,
                icon = Icons.Default.Dns,
                shortBadge = "SRV"
            )
            NetworkDeviceType.CAMERA_IOT -> DeviceVisualSpec(
                primaryColor = CyanCam,
                containerColor = CyanCamBg,
                icon = Icons.Default.Videocam,
                shortBadge = "CAM"
            )
            NetworkDeviceType.PRINTER -> DeviceVisualSpec(
                primaryColor = BrownPrinter,
                containerColor = BrownPrinterBg,
                icon = Icons.Default.Print,
                shortBadge = "IMP"
            )
            NetworkDeviceType.VOIP_PHONE -> DeviceVisualSpec(
                primaryColor = OliveVoip,
                containerColor = OliveVoipBg,
                icon = Icons.Default.Call,
                shortBadge = "SIP"
            )
            NetworkDeviceType.COMPUTER_PC -> DeviceVisualSpec(
                primaryColor = SlatePc,
                containerColor = SlatePcBg,
                icon = Icons.Default.Computer,
                shortBadge = "PC"
            )
            NetworkDeviceType.PHONE_TABLET -> DeviceVisualSpec(
                primaryColor = AfroInfo,
                containerColor = AfroInfoContainer,
                icon = Icons.Default.Smartphone,
                shortBadge = "MOB"
            )
            NetworkDeviceType.ROGUE_DHCP -> DeviceVisualSpec(
                primaryColor = AfroError,
                containerColor = AfroErrorContainer,
                icon = Icons.Default.GppBad,
                shortBadge = "ROGUE"
            )
            NetworkDeviceType.DHCP_CAPABLE -> DeviceVisualSpec(
                primaryColor = AfroOrange,
                containerColor = AfroWarningBg,
                icon = Icons.Default.Router,
                shortBadge = "DHCP?"
            )
            NetworkDeviceType.UNKNOWN -> DeviceVisualSpec(
                primaryColor = MutedUnknown,
                containerColor = MutedUnknownBg,
                icon = Icons.Default.DevicesOther,
                shortBadge = "LAN"
            )
        }
    }

    @Composable
    fun signalColor(rssiDbm: Int): Color = when {
        rssiDbm >= -55 -> AfroGreenPrimary
        rssiDbm >= -67 -> Color(0xFF2E7D32)
        rssiDbm >= -77 -> AfroOrange
        else -> AfroError
    }
}
