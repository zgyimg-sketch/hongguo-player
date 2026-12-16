package com.hongguo.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.hongguo.player.data.AppConfig
import com.hongguo.player.data.CategoryItem
import com.hongguo.player.data.DramaItem
import com.hongguo.player.data.SourceItem
import com.hongguo.player.network.HongguoApi
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    config: AppConfig,
    api: HongguoApi,
    refreshTrigger: Int,
    onOpenDrama: (DramaItem) -> Unit,
    onGoSettings: () -> Unit,
    onSourceChanged: () -> Unit = {},
) {
    var sources by remember { mutableStateOf<List<SourceItem>>(emptyList()) }
    var activeSourceId by remember { mutableStateOf("hongguo") }
    var showSourceSheet by remember { mutableStateOf(false) }

    var categories by remember { mutableStateOf<List<CategoryItem>>(emptyList()) }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var activeSearch by remember { mutableStateOf<String?>(null) }
    var searchHistory by remember { mutableStateOf(config.getSearchHistory()) }
    var dramas by remember { mutableStateOf<List<DramaItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableIntStateOf(1) }

    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current

    fun loadData(catId: String?, query: String?, targetPage: Int) {
        scope.launch {
            loading = true
            errorMsg = null
            if (!query.isNullOrBlank()) {
                val res = api.search(query, targetPage)
                loading = false
                res.onSuccess { list ->
                    dramas = if (targetPage == 1) list else dramas + list
                }.onFailure {
                    errorMsg = it.message ?: "搜索失败"
                }
            } else if (catId != null) {
                val res = api.fetchCategory(catId, targetPage)
                loading = false
                res.onSuccess { resp ->
                    dramas = if (targetPage == 1) resp.items else dramas + resp.items
                }.onFailure {
                    errorMsg = it.message ?: "加载分类失败"
                }
            } else {
                val res = api.fetchHome(targetPage)
                loading = false
                res.onSuccess { resp ->
                    if (resp.classes.isNotEmpty()) categories = resp.classes
                    dramas = if (targetPage == 1) resp.items else dramas + resp.items
                }.onFailure {
                    errorMsg = it.message ?: "无法连接服务器，请检查设置"
                }
            }
        }
    }

    fun executeSearch(keyword: String) {
        val clean = keyword.trim()
        if (clean.isEmpty()) return
        keyboard?.hide()
        searchQuery = clean
        activeSearch = clean
        config.addSearchHistory(clean)
        searchHistory = config.getSearchHistory()
        page = 1
        loadData(selectedCategoryId, clean, 1)
    }

    LaunchedEffect(refreshTrigger) {
        page = 1
        loadData(selectedCategoryId, activeSearch, 1)
        api.fetchSources().onSuccess { (active, list) ->
            activeSourceId = active
            sources = list
        }
    }

    val activeSourceName = sources.firstOrNull { it.id == activeSourceId }?.name ?: "红果短剧"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = 8.dp)
    ) {
        // HarmonyOS-style top header with source switcher pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "发现短剧",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Surface(
                color = Color(0xFF1C1C24),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.clickable {
                    scope.launch {
                        api.fetchSources().onSuccess { (active, list) ->
                            activeSourceId = active
                            sources = list
                        }
                    }
                    showSourceSheet = true
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapHoriz,
                        contentDescription = null,
                        tint = Color(0xFF5291FF),
                        modifier = Modifier.padding(end = 2.dp)
                    )
                    Text(
                        text = activeSourceName,
                        fontSize = 12.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = Color(0xFF9E9EA8)
                    )
                }
            }
        }
        // Search bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("搜索短剧名称...") },
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty() || activeSearch != null) {
                    IconButton(onClick = {
                        searchQuery = ""
                        activeSearch = null
                        page = 1
                        loadData(selectedCategoryId, null, 1)
                    }) {
                        Icon(Icons.Default.Close, contentDescription = "清除")
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { executeSearch(searchQuery) }),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
        )

        // Search History (small clickable chips directly below search bar)
        if (searchHistory.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "搜索记录",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "清空",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable {
                            config.clearSearchHistory()
                            searchHistory = emptyList()
                        }
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    searchHistory.forEach { term ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.clickable { executeSearch(term) }
                        ) {
                            Text(
                                text = term,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // Categories
        if (categories.isNotEmpty() && activeSearch == null) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(
                        selected = selectedCategoryId == null,
                        onClick = {
                            selectedCategoryId = null
                            page = 1
                            loadData(null, null, 1)
                        },
                        label = { Text("推荐") }
                    )
                }
                items(categories) { cat ->
                    FilterChip(
                        selected = selectedCategoryId == cat.id,
                        onClick = {
                            selectedCategoryId = cat.id
                            page = 1
                            loadData(cat.id, null, 1)
                        },
                        label = { Text(cat.name) }
                    )
                }
            }
        }

        // Drama Grid
        when {
            loading && dramas.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            errorMsg != null && dramas.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Text(errorMsg ?: "加载失败", color = MaterialTheme.colorScheme.error)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(onClick = { loadData(selectedCategoryId, activeSearch, 1) }) {
                                Text("重试")
                            }
                            Button(onClick = onGoSettings) {
                                Text("去设置服务器")
                            }
                        }
                    }
                }
            }
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(dramas, key = { it.id }) { drama ->
                        DramaCard(drama = drama, onClick = { onOpenDrama(drama) })
                    }
                }
            }
        }
    }

    if (showSourceSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSourceSheet = false },
            containerColor = Color(0xFF18181C),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "切换短剧片源",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                if (sources.isEmpty()) {
                    Text(
                        text = "暂无可用片源，请检查服务器连接",
                        color = Color(0xFF9E9EA8),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    sources.forEach { src ->
                        val selected = src.id == activeSourceId
                        Surface(
                            color = if (selected) Color(0xFF1D2B48) else Color(0xFF22222A),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showSourceSheet = false
                                    if (!selected) {
                                        scope.launch {
                                            api.setActiveSource(src.id).onSuccess { newActive ->
                                                activeSourceId = newActive
                                                selectedCategoryId = null
                                                activeSearch = null
                                                searchQuery = ""
                                                categories = emptyList()
                                                page = 1
                                                loadData(null, null, 1)
                                                onSourceChanged()
                                            }
                                        }
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = src.name,
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (src.version.isNotEmpty()) {
                                        Text(
                                            text = "v${src.version}",
                                            color = Color(0xFF9E9EA8),
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                Text(
                                    text = if (selected) "当前使用" else "切换",
                                    color = if (selected) Color(0xFF5291FF) else Color(0xFF9E9EA8),
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
                androidx.compose.foundation.layout.Spacer(
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }
        }
    }
}

@Composable
private fun DramaCard(drama: DramaItem, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF18181C))
        ) {
            AsyncImage(
                model = drama.cover,
                contentDescription = drama.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (drama.remarks.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0xCC000000))
                            )
                        )
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = drama.remarks,
                        color = Color.White,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Text(
            text = drama.title,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}
