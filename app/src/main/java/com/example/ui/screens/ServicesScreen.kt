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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ServiceCategory
import com.example.data.ServiceItem
import com.example.data.UiState
import com.example.data.formatInr
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.categoryIcon
import com.example.ui.components.categoryTint
import com.example.ui.theme.NumericDisplayFamily

@Composable
fun ServicesScreen(
    categoriesState: UiState<List<ServiceCategory>>,
    servicesState: UiState<List<ServiceItem>>,
    selectedCategoryId: String?,
    onSelectCategory: (String?) -> Unit,
    onOrderClick: (ServiceItem) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }

    val categories = (categoriesState as? UiState.Success)?.data ?: emptyList()
    val allServices = ((servicesState as? UiState.Success)?.data ?: emptyList()).filter { it.active }

    val visibleCategories = if (selectedCategoryId == null) categories
    else categories.filter { it.id == selectedCategoryId }

    val grouped = remember(visibleCategories, allServices, searchQuery) {
        val q = searchQuery.trim().lowercase()
        visibleCategories.mapNotNull { cat ->
            val list = allServices.filter { s ->
                s.categoryId == cat.id &&
                    (q.isEmpty() || s.name.lowercase().contains(q) || s.description.lowercase().contains(q))
            }
            if (list.isEmpty()) null else cat to list
        }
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
                    text = stringResource(R.string.all_services),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.search_services)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "মুছে ফেলুন")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("services_search_input")
                )
            }

            if (categories.isNotEmpty()) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = selectedCategoryId == null,
                                onClick = { onSelectCategory(null) },
                                label = { Text("সবগুলো") },
                                modifier = Modifier.testTag("filter_cat_all")
                            )
                        }
                        items(categories, key = { it.id }) { cat ->
                            FilterChip(
                                selected = selectedCategoryId == cat.id,
                                onClick = {
                                    onSelectCategory(if (selectedCategoryId == cat.id) null else cat.id)
                                },
                                label = { Text(cat.name) },
                                modifier = Modifier.testTag("filter_cat_${cat.id}")
                            )
                        }
                    }
                }
            }

            when (servicesState) {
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
                            title = "সার্ভিস লোড করা যায়নি",
                            subtitle = servicesState.message
                        )
                    }
                }
                is UiState.Success -> {
                    if (grouped.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "কোনো সার্ভিস পাওয়া যায়নি",
                                subtitle = "অন্য নাম বা ক্যাটাগরি দিয়ে খুঁজে দেখুন।",
                                icon = Icons.Filled.Storefront
                            )
                        }
                    } else {
                        grouped.forEach { (cat, list) ->
                            item(key = "head_${cat.id}") {
                                val (tint, bg) = categoryTint(cat.iconKey)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(bg),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = categoryIcon(cat.iconKey),
                                                contentDescription = null,
                                                tint = tint,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = cat.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                    }
                                    Text(
                                        text = "${list.size} Services",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            items(list, key = { it.id }) { service ->
                                ServiceRowCard(
                                    service = service,
                                    categoryName = cat.name,
                                    onOrderClick = { onOrderClick(service) }
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun ServiceRowCard(
    service: ServiceItem,
    categoryName: String,
    onOrderClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = service.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = service.description.ifBlank { categoryName },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "₹ ${formatInr(service.price)}",
                    fontFamily = NumericDisplayFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Button(
                onClick = onOrderClick,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                modifier = Modifier.testTag("order_service_${service.id}")
            ) {
                Text(
                    text = stringResource(R.string.order_now),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
