package com.aesoltec.afrowebserv.ui.network

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.network.SplitSubnetItem
import com.aesoltec.afrowebserv.data.network.SubnetCalculation
import com.aesoltec.afrowebserv.data.network.SubnetVlanEngine
import com.aesoltec.afrowebserv.data.network.VendorCliTarget
import com.aesoltec.afrowebserv.data.network.VlanPlanEntry
import com.aesoltec.afrowebserv.data.network.VlanPlanStore
import com.aesoltec.afrowebserv.data.network.VlsmRequirement
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGoldSecondary
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubnetVlanScreen(
    onNavigateBack: () -> Unit,
    onExportScript: (content: String, filename: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("CIDR Lookup", "Découpage / VLSM", "Plan VLAN")

    Scaffold(
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Calculateur VLAN & Sous-réseaux", color = Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("CIDR · VLSM · Cisco / MikroTik / Linux / EdgeOS", color = Color.White.copy(alpha = 0.82f), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("btn_subnet_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AfroGreenPrimary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        },
        modifier = modifier.testTag("subnet_vlan_screen")
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.White,
                contentColor = AfroGreenPrimary
            ) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(title, fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium, maxLines = 1) },
                        modifier = Modifier.testTag("subnet_tab_$idx")
                    )
                }
            }

            when (selectedTab) {
                0 -> CidrLookupTab()
                1 -> SubnetSplitterTab(onExportScript = onExportScript)
                else -> VlanPlannerTab(onExportScript = onExportScript)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CidrLookupTab() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var ipInput by remember { mutableStateOf("10.10.10.0") }
    var prefix by remember { mutableIntStateOf(24) }
    var maskInput by remember { mutableStateOf("255.255.255.0") }
    var selectedVendor by remember { mutableStateOf(VendorCliTarget.MIKROTIK) }

    val calc = remember(ipInput, prefix) {
        val parsed = SubnetVlanEngine.parseCidrInput(ipInput, prefix)
        if (parsed != null) SubnetVlanEngine.calculate(parsed.first, parsed.second) else null
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = ipInput,
                            onValueChange = { raw ->
                                ipInput = raw
                                if (raw.contains("/")) {
                                    SubnetVlanEngine.parseCidrInput(raw)?.let { (_, p) ->
                                        prefix = p
                                        maskInput = SubnetVlanEngine.longToIp(SubnetVlanEngine.prefixToMaskLong(p))
                                    }
                                }
                            },
                            label = { Text("IP ou CIDR", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            placeholder = { Text("10.10.10.0/24", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            modifier = Modifier.weight(1.4f).testTag("input_cidr_ip")
                        )
                        OutlinedTextField(
                            value = maskInput,
                            onValueChange = { raw ->
                                maskInput = raw
                                SubnetVlanEngine.maskIpToPrefix(raw)?.let { p ->
                                    prefix = p
                                    if (ipInput.contains("/")) {
                                        ipInput = ipInput.substringBefore("/")
                                    }
                                }
                            },
                            label = { Text("Masque", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("input_cidr_mask")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Préfixe CIDR", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AfroTextInk)
                        Text("/$prefix (${calc?.usableHosts ?: 0} hôtes)", fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AfroGreenPrimary)
                    }
                    Slider(
                        value = prefix.toFloat(),
                        onValueChange = { v ->
                            val newP = v.roundToInt().coerceIn(8, 32)
                            prefix = newP
                            maskInput = SubnetVlanEngine.longToIp(SubnetVlanEngine.prefixToMaskLong(newP))
                            if (ipInput.contains("/")) ipInput = ipInput.substringBefore("/")
                        },
                        valueRange = 8f..32f,
                        colors = SliderDefaults.colors(
                            thumbColor = AfroGreenPrimary,
                            activeTrackColor = AfroGreenPrimary
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(20, 22, 23, 24, 25, 26, 27, 28, 29, 30, 32).forEach { p ->
                            FilterChip(
                                selected = prefix == p,
                                onClick = {
                                    prefix = p
                                    maskInput = SubnetVlanEngine.longToIp(SubnetVlanEngine.prefixToMaskLong(p))
                                    if (ipInput.contains("/")) ipInput = ipInput.substringBefore("/")
                                },
                                label = { Text("/$p", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AfroGreenContainer,
                                    selectedLabelColor = AfroGreenDark
                                )
                            )
                        }
                    }
                }
            }
        }

        if (calc != null) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(calc.cidr, fontFamily = JetBrainsMonoFontFamily, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = AfroGreenPrimary)
                            Surface(color = AfroInfoContainer, shape = RoundedCornerShape(8.dp)) {
                                Text("Classe ${calc.ipClass} · ${calc.scope}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = AfroInfo, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                            }
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            maxItemsInEachRow = 2
                        ) {
                            MetricBox("Adresse réseau", calc.networkAddress, Modifier.weight(1f))
                            MetricBox("Broadcast", calc.broadcastAddress, Modifier.weight(1f))
                            MetricBox("1er hôte utilisable", calc.firstUsable, Modifier.weight(1f))
                            MetricBox("Dernier hôte", calc.lastUsable, Modifier.weight(1f))
                            MetricBox("Masque sous-réseau", calc.subnetMask, Modifier.weight(1f))
                            MetricBox("Masque générique", calc.wildcardMask, Modifier.weight(1f))
                            MetricBox("Total adresses", formatCount(calc.totalAddresses), Modifier.weight(1f))
                            MetricBox("Hôtes utilisables", formatCount(calc.usableHosts), Modifier.weight(1f), accent = AfroSuccess)
                        }
                    }
                }
            }

            item {
                BinaryBreakdownCard(calc)
            }

            item {
                val snippet = calc.toVendorSnippet(selectedVendor)
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Extrait Configuration (${selectedVendor.label})", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AfroTextInk)
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(snippet))
                                    Toast.makeText(context, "Commandes ${selectedVendor.label} copiées", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copier")
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            VendorCliTarget.entries.forEach { v ->
                                FilterChip(
                                    selected = selectedVendor == v,
                                    onClick = { selectedVendor = v },
                                    label = { Text(v.label, fontSize = 11.sp) }
                                )
                            }
                        }
                        Surface(color = AfroBackground, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = snippet,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                lineHeight = 15.sp,
                                color = AfroTextInk,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        } else {
            item {
                Surface(color = AfroErrorContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Adresse IP ou masque invalide. Exemple : 192.168.10.0/24 ou 10.0.0.0 avec masque 255.255.0.0.",
                        color = AfroError,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BinaryBreakdownCard(calc: SubnetCalculation) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Masque binaire (Bits Réseau vs Hôte)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AfroTextInk)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BitLegendDot(AfroGreenPrimary, "Réseau (${calc.prefix} bits)")
                BitLegendDot(AfroGoldSecondary, "Hôte (${32 - calc.prefix} bits)")
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (octetIdx in 0 until 4) {
                    val start = octetIdx * 8
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(1.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            for (b in 0 until 8) {
                                val bitIdx = start + b
                                val isNet = bitIdx < calc.prefix
                                val bitChar = calc.binaryIpBits[bitIdx]
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(22.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(
                                            if (isNet) AfroGreenPrimary.copy(alpha = 0.85f)
                                            else AfroGoldContainer
                                        )
                                ) {
                                    Text(
                                        text = bitChar.toString(),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isNet) Color.White else AfroGoldDark
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = calc.inputIp.split(".").getOrNull(octetIdx) ?: "",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = AfroTextMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubnetSplitterTab(
    onExportScript: (String, String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var parentCidr by remember { mutableStateOf("10.10.0.0/22") }
    var vlsmMode by remember { mutableStateOf(false) }
    var targetPrefix by remember { mutableIntStateOf(24) }
    var showAddReq by remember { mutableStateOf(false) }
    var selectedVendor by remember { mutableStateOf(VendorCliTarget.MIKROTIK) }

    val vlsmReqs = remember {
        mutableStateListOf(
            VlsmRequirement("r1", "Hotspot WiFi", 200, 20),
            VlsmRequirement("r2", "Staff Admin", 50, 10),
            VlsmRequirement("r3", "Caméras IP", 25, 30),
            VlsmRequirement("r4", "Lien P2P Routeurs", 2, 99)
        )
    }

    val parentParsed = SubnetVlanEngine.parseCidrInput(parentCidr)
    val parentPrefix = parentParsed?.second ?: 22
    val safeTargetPrefix = targetPrefix.coerceIn(parentPrefix, 30)

    val equalSplits = remember(parentCidr, safeTargetPrefix) {
        SubnetVlanEngine.splitEqual(parentCidr, safeTargetPrefix, maxOutput = 64)
    }
    val vlsmResult = remember(parentCidr, vlsmReqs.toList()) {
        SubnetVlanEngine.allocateVlsm(parentCidr, vlsmReqs.toList())
    }
    val activeItems = if (vlsmMode) vlsmResult.allocations else equalSplits

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = parentCidr,
                        onValueChange = { parentCidr = it },
                        label = { Text("Bloc parent (CIDR)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        placeholder = { Text("10.10.0.0/22", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("input_split_parent_cidr")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !vlsmMode,
                            onClick = { vlsmMode = false },
                            label = { Text("Découpage égal") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AfroGreenContainer, selectedLabelColor = AfroGreenDark)
                        )
                        FilterChip(
                            selected = vlsmMode,
                            onClick = { vlsmMode = true },
                            label = { Text("VLSM sur mesure") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AfroGreenContainer, selectedLabelColor = AfroGreenDark)
                        )
                    }

                    if (!vlsmMode) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Nouveau préfixe", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AfroTextInk)
                            Text("/$safeTargetPrefix (${equalSplits.size} blocs)", fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AfroGreenPrimary)
                        }
                        if (parentPrefix < 30) {
                            Slider(
                                value = safeTargetPrefix.toFloat(),
                                onValueChange = { targetPrefix = it.roundToInt().coerceIn(parentPrefix, 30) },
                                valueRange = parentPrefix.toFloat()..30f,
                                colors = SliderDefaults.colors(thumbColor = AfroGreenPrimary, activeTrackColor = AfroGreenPrimary)
                            )
                        }
                    } else {
                        Button(
                            onClick = { showAddReq = true },
                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ajouter un segment VLSM")
                        }

                        if (vlsmResult.overflowSegments.isNotEmpty()) {
                            Surface(color = AfroErrorContainer, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    "Espace insuffisant pour : ${vlsmResult.overflowSegments.joinToString(", ")}",
                                    fontSize = 11.sp,
                                    color = AfroError,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        } else {
                            Text(
                                "Adresses encore libres dans $parentCidr : ${formatCount(vlsmResult.remainingAddresses)}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AfroSuccess
                            )
                        }
                    }
                }
            }
        }

        if (activeItems.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VendorCliTarget.entries.forEach { v ->
                            FilterChip(
                                selected = selectedVendor == v,
                                onClick = { selectedVendor = v },
                                label = { Text(v.label, fontSize = 11.sp) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val script = SubnetVlanEngine.generateSplitVendorScript(activeItems, selectedVendor)
                                clipboard.setText(AnnotatedString(script))
                                Toast.makeText(context, "Script ${selectedVendor.label} copié (${activeItems.size} sous-réseaux)", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copier .${selectedVendor.ext}")
                        }
                        Button(
                            onClick = {
                                val script = SubnetVlanEngine.generateSplitVendorScript(activeItems, selectedVendor)
                                onExportScript(script, "subnets-vlsm.${selectedVendor.ext}")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Exporter .${selectedVendor.ext}")
                        }
                    }
                }
            }
        }

        items(activeItems, key = { "${it.index}_${it.cidr}_${it.name}" }) { item ->
            SplitSubnetCard(
                item = item,
                onRemove = if (vlsmMode) {
                    {
                        vlsmReqs.removeAll { it.name == item.name }
                    }
                } else null
            )
        }
    }

    if (showAddReq) {
        AddVlsmDialog(
            onDismiss = { showAddReq = false },
            onAdd = { name, hosts, vlanId ->
                vlsmReqs.add(VlsmRequirement("r_${System.currentTimeMillis()}", name, hosts, vlanId))
                showAddReq = false
            }
        )
    }
}

@Composable
private fun SplitSubnetCard(
    item: SplitSubnetItem,
    onRemove: (() -> Unit)? = null
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(item.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AfroTextInk)
                        if (item.vlanId != null) {
                            Surface(color = AfroInfoContainer, shape = RoundedCornerShape(6.dp)) {
                                Text("VLAN ${item.vlanId}", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = AfroInfo, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                    }
                    Text(item.cidr, fontFamily = JetBrainsMonoFontFamily, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = AfroGreenPrimary)
                }
                Text("${formatCount(item.usableHosts)} hôtes", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroTextMuted)
                if (onRemove != null) {
                    IconButton(onClick = onRemove) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Supprimer le segment", tint = AfroError, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Text(
                "Plage : ${item.firstHost} – ${item.lastHost}  ·  Broadcast : ${item.broadcast}",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = AfroTextMuted
            )
            if (item.requestedHosts != null) {
                LinearProgressIndicator(
                    progress = { (item.utilizationPct / 100f).coerceIn(0f, 1f) },
                    color = if (item.utilizationPct > 85) AfroGoldSecondary else AfroSuccess,
                    trackColor = AfroBackground,
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                )
                Text(
                    "Besoin : ${item.requestedHosts} / ${item.usableHosts} (${item.utilizationPct}%)",
                    fontSize = 10.sp,
                    color = AfroTextMuted
                )
            }
        }
    }
}

@Composable
private fun VlanPlannerTab(
    onExportScript: (String, String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var entries by remember { mutableStateOf(VlanPlanStore.load(context)) }
    var showAddDialog by remember { mutableStateOf(false) }
    var selectedVendor by remember { mutableStateOf(VendorCliTarget.MIKROTIK) }

    val conflicts = remember(entries) { SubnetVlanEngine.detectVlanConflicts(entries) }

    fun saveEntries(updated: List<VlanPlanEntry>) {
        entries = updated.sortedBy { it.vlanId }
        VlanPlanStore.save(context, entries)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { showAddDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_add_vlan_entry")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ajouter VLAN")
                    }
                    OutlinedButton(
                        onClick = {
                            val script = SubnetVlanEngine.generateVlanVendorScript(entries, selectedVendor)
                            clipboard.setText(AnnotatedString(script))
                            Toast.makeText(context, "Script VLAN ${selectedVendor.label} copié", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copier .${selectedVendor.ext}")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VendorCliTarget.entries.forEach { v ->
                        FilterChip(
                            selected = selectedVendor == v,
                            onClick = { selectedVendor = v },
                            label = { Text(v.label, fontSize = 11.sp) }
                        )
                    }
                }
            }
        }

        if (conflicts.isNotEmpty()) {
            item {
                Surface(color = AfroWarningBg, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = AfroWarningText, modifier = Modifier.size(16.dp))
                            Text("${conflicts.size} alerte(s) détectée(s)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = AfroWarningText)
                        }
                        conflicts.forEach { w ->
                            Text("• $w", fontSize = 11.sp, color = AfroWarningText)
                        }
                    }
                }
            }
        }

        items(entries, key = { it.id }) { e ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = AfroGreenContainer, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                "VLAN ${e.vlanId}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = AfroGreenDark,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(e.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text(e.cidr, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, color = AfroGreenPrimary)
                        }
                        IconButton(onClick = { saveEntries(entries.filterNot { it.id == e.id }) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Supprimer le VLAN", tint = AfroError)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Bridge : ${e.parentInterface}", fontSize = 10.sp, color = AfroTextMuted)
                        if (e.taggedPorts.isNotBlank()) Text("Tagged : ${e.taggedPorts}", fontSize = 10.sp, color = AfroInfo)
                        if (e.untaggedPorts.isNotBlank()) Text("Untagged : ${e.untaggedPorts}", fontSize = 10.sp, color = AfroGoldDark)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (e.enableDhcp) {
                            Surface(color = AfroInfoContainer, shape = RoundedCornerShape(6.dp)) {
                                Text("DHCP", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = AfroInfo, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                        if (e.isolated) {
                            Surface(color = AfroErrorContainer, shape = RoundedCornerShape(6.dp)) {
                                Text("Isolé", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = AfroError, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                    }
                }
            }
        }

        if (entries.isNotEmpty()) {
            item {
                OutlinedButton(
                    onClick = {
                        onExportScript(
                            SubnetVlanEngine.generateVlanVendorScript(entries, selectedVendor),
                            "plan-vlan-${selectedVendor.name.lowercase()}.${selectedVendor.ext}"
                        )
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Exporter plan VLAN ${selectedVendor.label} (.${selectedVendor.ext})")
                }
            }
        }
    }

    if (showAddDialog) {
        val nextId = ((entries.maxOfOrNull { it.vlanId } ?: 0) + 10).coerceAtMost(4094)
        AddVlanDialog(
            suggestedVlanId = nextId,
            onDismiss = { showAddDialog = false },
            onAdd = { entry ->
                saveEntries(entries + entry)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun AddVlsmDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, hosts: Int, vlanId: Int?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var hostsStr by remember { mutableStateOf("30") }
    var vlanStr by remember { mutableStateOf("") }
    val hosts = hostsStr.toIntOrNull() ?: 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nouveau segment VLSM") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nom du segment", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true)
                OutlinedTextField(value = hostsStr, onValueChange = { hostsStr = it.filter { c -> c.isDigit() } }, label = { Text("Hôtes requis", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true)
                OutlinedTextField(value = vlanStr, onValueChange = { vlanStr = it.filter { c -> c.isDigit() } }, label = { Text("VLAN ID (optionnel)", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true)
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(name.ifBlank { "Segment" }, hosts, vlanStr.toIntOrNull()) },
                enabled = hosts > 0,
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary)
            ) { Text("Ajouter") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}

@Composable
private fun AddVlanDialog(
    suggestedVlanId: Int,
    onDismiss: () -> Unit,
    onAdd: (VlanPlanEntry) -> Unit
) {
    var vlanIdStr by remember { mutableStateOf(suggestedVlanId.toString()) }
    var name by remember { mutableStateOf("VLAN-$suggestedVlanId") }
    var cidr by remember { mutableStateOf("10.10.$suggestedVlanId.0/24".takeIf { suggestedVlanId <= 254 } ?: "10.20.1.0/24") }
    var tagged by remember { mutableStateOf("ether1") }
    var untagged by remember { mutableStateOf("") }
    var dhcp by remember { mutableStateOf(true) }
    var isolated by remember { mutableStateOf(false) }

    val valid = (vlanIdStr.toIntOrNull() in 1..4094) && SubnetVlanEngine.parseCidrInput(cidr) != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ajouter un VLAN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = vlanIdStr, onValueChange = { vlanIdStr = it.filter { c -> c.isDigit() } }, label = { Text("ID", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(0.7f))
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nom", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(1.3f))
                }
                OutlinedTextField(value = cidr, onValueChange = { cidr = it }, label = { Text("Sous-réseau CIDR", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = tagged, onValueChange = { tagged = it }, label = { Text("Ports Tagged", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = untagged, onValueChange = { untagged = it }, label = { Text("Untagged", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = dhcp, onCheckedChange = { dhcp = it })
                    Text("Serveur DHCP", fontSize = 12.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Checkbox(checked = isolated, onCheckedChange = { isolated = it })
                    Text("Isoler (Firewall)", fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onAdd(
                        VlanPlanEntry(
                            id = "v_${System.currentTimeMillis()}",
                            vlanId = vlanIdStr.toInt(),
                            name = name.trim().ifBlank { "VLAN-$vlanIdStr" },
                            cidr = cidr.trim(),
                            taggedPorts = tagged.trim(),
                            untaggedPorts = untagged.trim(),
                            enableDhcp = dhcp,
                            isolated = isolated
                        )
                    )
                },
                enabled = valid,
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary)
            ) { Text("Ajouter") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}

@Composable
private fun MetricBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Color = AfroTextInk
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(AfroBackground)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(label, fontSize = 10.sp, color = AfroTextMuted, maxLines = 1)
        Text(value, fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1)
    }
}

@Composable
private fun BitLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Text(label, fontSize = 10.sp, color = AfroTextMuted)
    }
}

private fun formatCount(n: Long): String = String.format(java.util.Locale.FRANCE, "%,d", n)
