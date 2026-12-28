package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AgencyDefaults
import com.example.data.OrderStatus
import com.example.data.PaymentSettings
import com.example.data.RechargeRequest
import com.example.data.RechargeStatus
import com.example.data.ServiceCategory
import com.example.data.ServiceItem
import com.example.data.ServiceOrder
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.formatInr
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.OrderStatusBadge
import com.example.ui.components.RechargeStatusBadge
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IndigoViolet
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NumericDisplayFamily

private enum class AdminTab(val label: String) {
    Users("Users"),
    Orders("Orders"),
    Services("Services"),
    Recharge("Recharge"),
    Settings("Settings")
}

@Composable
fun AdminScreen(
    adminEmail: String,
    usersState: UiState<List<UserProfile>>,
    ordersState: UiState<List<ServiceOrder>>,
    rechargesState: UiState<List<RechargeRequest>>,
    categoriesState: UiState<List<ServiceCategory>>,
    servicesState: UiState<List<ServiceItem>>,
    paymentSettingsState: UiState<PaymentSettings?>,
    isBusy: Boolean,
    onSeedDefaults: () -> Unit,
    onAdjustUserBalance: (String, String, () -> Unit) -> Unit,
    onUpdateOrderStatus: (String, OrderStatus, String, () -> Unit) -> Unit,
    onProcessRecharge: (RechargeRequest, Boolean, String, () -> Unit) -> Unit,
    onSaveCategory: (String?, String, String, String, () -> Unit) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onSaveService: (String?, String, String, String, String, Boolean, () -> Unit) -> Unit,
    onDeleteService: (String) -> Unit,
    onSavePaymentSettings: (String, String, String) -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableStateOf(AdminTab.Users) }
    var editingBalanceUser by remember { mutableStateOf<UserProfile?>(null) }
    var editingOrder by remember { mutableStateOf<ServiceOrder?>(null) }
    var processingRecharge by remember { mutableStateOf<Pair<RechargeRequest, Boolean>?>(null) }
    var showCategoryDialog by remember { mutableStateOf<Pair<Boolean, ServiceCategory?>>(false to null) }
    var showServiceDialog by remember { mutableStateOf<Pair<Boolean, ServiceItem?>>(false to null) }

    val users = (usersState as? UiState.Success)?.data ?: emptyList()
    val orders = (ordersState as? UiState.Success)?.data ?: emptyList()
    val recharges = (rechargesState as? UiState.Success)?.data ?: emptyList()
    val categories = (categoriesState as? UiState.Success)?.data ?: emptyList()
    val services = (servicesState as? UiState.Success)?.data ?: emptyList()

    val pendingOrdersCount = orders.count { it.parsedStatus == OrderStatus.Pending }
    val pendingRechargesCount = recharges.count { it.parsedStatus == RechargeStatus.Pending }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.linearGradient(listOf(NavyDeep, IndigoViolet)))
                        .padding(20.dp)
                ) {
                    Column {
                        Text(
                            text = "ONLINE AGENCY",
                            fontFamily = NumericDisplayFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 22.sp,
                            color = Color.White
                        )
                        Text(
                            text = "ADMIN CONTROL PANEL",
                            fontFamily = NumericDisplayFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.85f),
                            letterSpacing = 1.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = adminEmail,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatCard("মোট ইউজার", users.size.toString(), Modifier.weight(1f))
                        StatCard("মোট অর্ডার", orders.size.toString(), Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatCard("Pending", pendingOrdersCount.toString(), Modifier.weight(1f))
                        StatCard("Recharge Requests", pendingRechargesCount.toString(), Modifier.weight(1f))
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AdminTab.entries) { tab ->
                        FilterChip(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag("admin_tab_${tab.name.lowercase()}")
                        )
                    }
                }
            }

            when (activeTab) {
                AdminTab.Users -> {
                    if (users.isEmpty()) {
                        item { EmptyStateCard("কোনো ইউজার নেই", "নতুন ইউজার সাইন ইন করলে এখানে দেখা যাবে।") }
                    } else {
                        items(users, key = { it.id }) { user ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(user.name, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            user.email,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (user.phone.isNotBlank()) {
                                            Text(
                                                "মোবাইল: ${user.phone}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            "ব্যালেন্স: ₹ ${formatInr(user.balance)}",
                                            fontFamily = NumericDisplayFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    OutlinedButton(onClick = { editingBalanceUser = user }) {
                                        Icon(Icons.Filled.AccountBalanceWallet, null, Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("ব্যালেন্স")
                                    }
                                }
                            }
                        }
                    }
                }

                AdminTab.Orders -> {
                    if (orders.isEmpty()) {
                        item { EmptyStateCard("কোনো অর্ডার নেই", "কাস্টমার অর্ডার করলে এখানে দেখা যাবে।") }
                    } else {
                        items(orders, key = { it.id }) { order ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(order.serviceName, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                "${order.userName} • ${order.userEmail}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                "ID: ${order.id} • ₹${formatInr(order.price)}",
                                                fontFamily = NumericDisplayFamily,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        OrderStatusBadge(order.parsedStatus)
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            order.info,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            formatTimestamp(order.createdAt),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Button(
                                            onClick = { editingOrder = order },
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                        ) {
                                            Text("স্ট্যাটাস আপডেট")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AdminTab.Services -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showCategoryDialog = true to null },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Add, null, Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("ক্যাটাগরি")
                            }
                            Button(
                                onClick = { showServiceDialog = true to null },
                                enabled = categories.isNotEmpty(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Add, null, Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("সার্ভিস")
                            }
                        }
                    }

                    if (categories.isEmpty()) {
                        item {
                            Button(
                                onClick = onSeedDefaults,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.RocketLaunch, null, Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("ডিফল্ট ক্যাটাগরি ও সার্ভিস লোড করুন")
                            }
                        }
                    } else {
                        item {
                            Text("ক্যাটাগরি (${categories.size})", style = MaterialTheme.typography.titleMedium)
                        }
                        items(categories, key = { "cat_${it.id}" }) { cat ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${cat.name} (#${cat.sortOrder})", style = MaterialTheme.typography.titleSmall)
                                    Row {
                                        IconButton(onClick = { showCategoryDialog = true to cat }) {
                                            Icon(Icons.Filled.Edit, "এডিট", tint = MaterialTheme.colorScheme.primary)
                                        }
                                        IconButton(onClick = { onDeleteCategory(cat.id) }) {
                                            Icon(Icons.Filled.Delete, "মুছুন", tint = CoralDanger)
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            Text(
                                "সার্ভিস (${services.size})",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        items(services, key = { "srv_${it.id}" }) { srv ->
                            val catName = categories.firstOrNull { it.id == srv.categoryId }?.name ?: srv.categoryId
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            srv.name + if (!srv.active) " (বন্ধ)" else "",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            "$catName • ₹${formatInr(srv.price)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Row {
                                        IconButton(onClick = { showServiceDialog = true to srv }) {
                                            Icon(Icons.Filled.Edit, "এডিট", tint = MaterialTheme.colorScheme.primary)
                                        }
                                        IconButton(onClick = { onDeleteService(srv.id) }) {
                                            Icon(Icons.Filled.Delete, "মুছুন", tint = CoralDanger)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AdminTab.Recharge -> {
                    if (recharges.isEmpty()) {
                        item { EmptyStateCard("কোনো রিচার্জ রিকোয়েস্ট নেই", "নতুন রিকোয়েস্ট এলে এখানে যাচাই করতে পারবেন।") }
                    } else {
                        items(recharges, key = { it.id }) { req ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "₹ ${formatInr(req.amount)}",
                                            fontFamily = NumericDisplayFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 18.sp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        RechargeStatusBadge(req.parsedStatus)
                                    }
                                    Text(
                                        "${req.userName} (${req.userEmail})",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        "TXN: ${req.transactionId}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        formatTimestamp(req.createdAt),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (req.parsedStatus == RechargeStatus.Pending) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = { processingRecharge = req to true },
                                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Filled.CheckCircle, null, Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Approve")
                                            }
                                            Button(
                                                onClick = { processingRecharge = req to false },
                                                colors = ButtonDefaults.buttonColors(containerColor = CoralDanger),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Filled.Close, null, Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Reject")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AdminTab.Settings -> {
                    item {
                        AdminPaymentSettingsCard(
                            paymentSettingsState = paymentSettingsState,
                            isBusy = isBusy,
                            onSave = onSavePaymentSettings
                        )
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onLogout,
                    colors = ButtonDefaults.buttonColors(containerColor = CoralDanger),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("admin_logout_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, null, Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Admin Logout", fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    editingBalanceUser?.let { user ->
        AdjustBalanceDialog(
            user = user,
            isBusy = isBusy,
            onDismiss = { editingBalanceUser = null },
            onSave = { newBal -> onAdjustUserBalance(user.id, newBal) { editingBalanceUser = null } }
        )
    }
    editingOrder?.let { order ->
        ManageOrderDialog(
            order = order,
            isBusy = isBusy,
            onDismiss = { editingOrder = null },
            onSave = { status, note -> onUpdateOrderStatus(order.id, status, note) { editingOrder = null } }
        )
    }
    processingRecharge?.let { (req, approve) ->
        ProcessRechargeDialog(
            recharge = req,
            approve = approve,
            isBusy = isBusy,
            onDismiss = { processingRecharge = null },
            onConfirm = { note -> onProcessRecharge(req, approve, note) { processingRecharge = null } }
        )
    }
    if (showCategoryDialog.first) {
        val editing = showCategoryDialog.second
        CategoryEditDialog(
            initial = editing,
            isBusy = isBusy,
            onDismiss = { showCategoryDialog = false to null },
            onSave = { name, iconKey, sort ->
                onSaveCategory(editing?.id, name, iconKey, sort) { showCategoryDialog = false to null }
            }
        )
    }
    if (showServiceDialog.first) {
        val editing = showServiceDialog.second
        ServiceEditDialog(
            initial = editing,
            categories = categories,
            isBusy = isBusy,
            onDismiss = { showServiceDialog = false to null },
            onSave = { catId, name, desc, price, active ->
                onSaveService(editing?.id, catId, name, desc, price, active) { showServiceDialog = false to null }
            }
        )
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                fontFamily = NumericDisplayFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 24.sp,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun AdminPaymentSettingsCard(
    paymentSettingsState: UiState<PaymentSettings?>,
    isBusy: Boolean,
    onSave: (String, String, String) -> Unit
) {
    val current = (paymentSettingsState as? UiState.Success)?.data
    var method by remember { mutableStateOf(AgencyDefaults.DEFAULT_PAYMENT_METHOD) }
    var number by remember { mutableStateOf(AgencyDefaults.DEFAULT_PAYMENT_NUMBER) }
    var instructions by remember { mutableStateOf(AgencyDefaults.DEFAULT_PAYMENT_INSTRUCTIONS) }

    LaunchedEffect(current?.method, current?.number, current?.instructions) {
        if (current != null) {
            method = current.method
            number = current.number
            instructions = current.instructions
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text("পেমেন্ট সেটিংস", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = method,
                onValueChange = { if (it.length <= 50) method = it },
                label = { Text("পেমেন্ট মেথড (UPI / Bank)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = number,
                onValueChange = { if (it.length <= 100) number = it },
                label = { Text("পেমেন্ট নম্বর / UPI ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = instructions,
                onValueChange = { if (it.length <= 500) instructions = it },
                label = { Text("পেমেন্ট নির্দেশনা") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = { onSave(method, number, instructions) },
                enabled = !isBusy,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("admin_save_payment_settings_button")
            ) {
                Text("সেটিংস সেভ করুন", fontWeight = FontWeight.Bold)
            }
        }
    }
}
