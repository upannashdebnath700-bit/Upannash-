package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.OrderStatus
import com.example.data.ServiceOrder
import com.example.data.UiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.OrderSummaryCard

@Composable
fun HistoryScreen(
    ordersState: UiState<List<ServiceOrder>>,
    modifier: Modifier = Modifier
) {
    var statusFilter by remember { mutableStateOf<OrderStatus?>(null) }
    val allOrders = (ordersState as? UiState.Success)?.data ?: emptyList()
    val filtered = remember(allOrders, statusFilter) {
        if (statusFilter == null) allOrders else allOrders.filter { it.parsedStatus == statusFilter }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = stringResource(R.string.order_history),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = statusFilter == null,
                            onClick = { statusFilter = null },
                            label = { Text("সব (${allOrders.size})") }
                        )
                    }
                    items(OrderStatus.entries) { status ->
                        val count = allOrders.count { it.parsedStatus == status }
                        FilterChip(
                            selected = statusFilter == status,
                            onClick = { statusFilter = if (statusFilter == status) null else status },
                            label = { Text("${status.labelBn} ($count)") }
                        )
                    }
                }
            }

            when (ordersState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) { CircularProgressIndicator() }
                    }
                }
                is UiState.Error -> {
                    item {
                        EmptyStateCard(
                            title = "অর্ডার হিস্টোরি লোড হয়নি",
                            subtitle = ordersState.message
                        )
                    }
                }
                is UiState.Success -> {
                    if (filtered.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "কোনো অর্ডার পাওয়া যায়নি",
                                subtitle = "আপনার নতুন অর্ডারগুলো এখানে দেখা যাবে।",
                                icon = Icons.Filled.History
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { order ->
                            OrderSummaryCard(order = order)
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}
